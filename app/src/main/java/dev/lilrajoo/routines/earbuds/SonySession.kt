package dev.lilrajoo.routines.earbuds

/** A byte pipe to the headphones; [read] returns null when nothing arrives within the timeout. */
interface SonyTransport {
    fun write(bytes: ByteArray)
    fun read(timeoutMs: Long): ByteArray?
}

sealed interface EarbudResult {
    /** The headphones acknowledged the change. [confirmed] is the mode they reported back, if they did. */
    data class Done(val mode: EarbudMode, val confirmed: EarbudMode?) : EarbudResult
    data class Failed(val reason: String) : EarbudResult
}

/**
 * One short conversation: say hello, learn which flavour of the ambient-sound command the headphones use,
 * set the mode, wait for the acknowledgement. Blocking; run it off the main thread.
 */
class SonySession(
    private val transport: SonyTransport,
    private val replyTimeoutMs: Long = 2_000,
    private val confirmWaitMs: Long = 600,
) {
    private val reader = FrameReader()
    private val pending = ArrayDeque<SonyFrame.Message>()
    private var sequence: Byte = 0

    fun setMode(mode: EarbudMode): EarbudResult {
        if (!hello()) return EarbudResult.Failed("The earbuds didn't answer. Close the Sony app and try again.")
        val variant = findVariant()
        val sentWith = variant ?: SonyAmbient.VARIANTS.first()
        send(SonyAmbient.set(mode, sentWith))
        if (!awaitAck()) return EarbudResult.Failed("The earbuds didn't accept the change.")
        // They usually announce the new state; if they do, report it.
        val confirmed = awaitMessage(confirmWaitMs) { SonyAmbient.modeOf(it.payload) != null }?.let { SonyAmbient.modeOf(it.payload) }
        return EarbudResult.Done(mode, confirmed)
    }

    private fun hello(): Boolean {
        send(byteArrayOf(0x00, 0x00))
        var acked = false
        var replied = false
        val deadline = System.currentTimeMillis() + replyTimeoutMs * 2
        while (!(acked && replied) && System.currentTimeMillis() < deadline) {
            val m = next(replyTimeoutMs) ?: break
            if (m.isAck) acked = true
            else if (m.payload.firstOrNull() == 0x01.toByte()) replied = true
        }
        return acked && replied
    }

    /** Asks with each known flavour; the one that gets an ambient-sound reply is the one to set with. */
    private fun findVariant(): Byte? {
        for (variant in SonyAmbient.VARIANTS) {
            send(SonyAmbient.get(variant))
            val reply = awaitMessage { it.payload.firstOrNull() == SonyAmbient.RET }
            if (reply != null) return variant
        }
        return null
    }

    private fun send(payload: ByteArray) {
        transport.write(SonyFrame.encode(SonyFrame.TYPE_COMMAND, sequence, payload))
    }

    private fun awaitAck(): Boolean = awaitMessage { it.isAck } != null

    /** Reads until [wanted] matches, or the timeout passes; every command the headphones send is acknowledged, and ACKs move the sequence on. */
    private fun awaitMessage(waitMs: Long = replyTimeoutMs, wanted: (SonyFrame.Message) -> Boolean): SonyFrame.Message? {
        val deadline = System.currentTimeMillis() + waitMs
        while (System.currentTimeMillis() < deadline) {
            val m = next(deadline - System.currentTimeMillis()) ?: return null
            if (wanted(m)) return m
        }
        return null
    }

    private fun next(timeoutMs: Long): SonyFrame.Message? {
        if (pending.isNotEmpty()) return pending.removeFirst().also(::handle)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val chunk = transport.read(deadline - System.currentTimeMillis()) ?: return null
            reader.feed(chunk).mapNotNull { SonyFrame.decode(it) }.forEach(pending::addLast)
            if (pending.isNotEmpty()) return pending.removeFirst().also(::handle)
        }
        return null
    }

    private fun handle(m: SonyFrame.Message) {
        if (m.isAck) sequence = m.sequence else transport.write(SonyFrame.ack(m.sequence))
    }
}
