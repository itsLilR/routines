package dev.lilrajoo.routines.earbuds

import java.io.ByteArrayOutputStream

/**
 * Wire format Sony headphones speak over Bluetooth RFCOMM (the same one Sony's own app uses).
 * Written from the public description of the format by the Gadgetbridge project's documentation of it.
 *
 *   0x3E | escape( type, seq, length (4 bytes big endian), payload..., checksum ) | 0x3C
 *
 * The checksum is the low byte of the sum of type, seq, length and payload. The bytes 0x3E, 0x3C and 0x3D are
 * escaped inside the frame as 0x3D followed by the byte with bit 4 cleared.
 */
object SonyFrame {
    const val HEADER: Byte = 0x3E
    const val TRAILER: Byte = 0x3C
    private const val ESCAPE: Byte = 0x3D

    const val TYPE_ACK: Byte = 0x01
    const val TYPE_COMMAND: Byte = 0x0C

    class Message(val type: Byte, val sequence: Byte, val payload: ByteArray) {
        val isAck get() = type == TYPE_ACK
        override fun toString() = "Message(type=%02x, seq=%d, payload=%s)".format(type, sequence, payload.joinToString("") { "%02x".format(it) })
    }

    fun encode(type: Byte, sequence: Byte, payload: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        body.write(type.toInt())
        body.write(sequence.toInt())
        val n = payload.size
        body.write(n ushr 24); body.write(n ushr 16); body.write(n ushr 8); body.write(n)
        body.write(payload)
        val bytes = body.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(HEADER.toInt())
        escapeInto(out, bytes)
        escapeInto(out, byteArrayOf(checksum(bytes)))
        out.write(TRAILER.toInt())
        return out.toByteArray()
    }

    /** The acknowledgement for a message that arrived with [receivedSequence]. */
    fun ack(receivedSequence: Byte): ByteArray = encode(TYPE_ACK, (1 - receivedSequence).toByte(), ByteArray(0))

    /** Decodes one whole frame (header to trailer inclusive); null if it is damaged. */
    fun decode(frame: ByteArray): Message? {
        if (frame.size < 9 || frame.first() != HEADER || frame.last() != TRAILER) return null
        val raw = unescape(frame.copyOfRange(1, frame.size - 1)) ?: return null
        if (raw.size < 7) return null
        val body = raw.copyOfRange(0, raw.size - 1)
        if (checksum(body) != raw.last()) return null
        val length = ((body[2].toInt() and 0xFF) shl 24) or ((body[3].toInt() and 0xFF) shl 16) or
            ((body[4].toInt() and 0xFF) shl 8) or (body[5].toInt() and 0xFF)
        if (length != body.size - 6) return null
        return Message(body[0], body[1], body.copyOfRange(6, body.size))
    }

    private fun checksum(bytes: ByteArray): Byte = bytes.fold(0) { sum, b -> sum + (b.toInt() and 0xFF) }.toByte()

    private fun escapeInto(out: ByteArrayOutputStream, bytes: ByteArray) {
        for (b in bytes) {
            if (b == HEADER || b == TRAILER || b == ESCAPE) {
                out.write(ESCAPE.toInt())
                out.write(b.toInt() and 0xEF)
            } else {
                out.write(b.toInt())
            }
        }
    }

    private fun unescape(bytes: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < bytes.size) {
            if (bytes[i] == ESCAPE) {
                i++
                if (i >= bytes.size) return null
                out.write(bytes[i].toInt() or 0x10)
            } else {
                out.write(bytes[i].toInt())
            }
            i++
        }
        return out.toByteArray()
    }
}

/** Collects the bytes a socket hands over in arbitrary chunks and returns whole frames as they complete. */
class FrameReader {
    private val buffer = ByteArrayOutputStream()
    private var inFrame = false

    fun feed(chunk: ByteArray): List<ByteArray> {
        val frames = mutableListOf<ByteArray>()
        for (b in chunk) {
            if (b == SonyFrame.HEADER) {
                buffer.reset()
                buffer.write(b.toInt())
                inFrame = true
            } else if (inFrame) {
                buffer.write(b.toInt())
                if (b == SonyFrame.TRAILER) {
                    frames += buffer.toByteArray()
                    buffer.reset()
                    inFrame = false
                }
            }
        }
        return frames
    }
}
