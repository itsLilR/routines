package dev.lilrajoo.routines.earbuds

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SonyEarbudsTest {
    private fun hex(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    // ---- framing ----

    @Test fun helloFrameHasTheKnownLayout() {
        // type 0x0c, seq 0, length 2, payload 00 00, checksum 0x0e
        assertArrayEquals(hex(0x3E, 0x0C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x00, 0x0E, 0x3C), SonyFrame.encode(SonyFrame.TYPE_COMMAND, 0, hex(0, 0)))
    }

    @Test fun ackFlipsTheSequence() {
        val ack0 = SonyFrame.decode(SonyFrame.ack(0))!!
        val ack1 = SonyFrame.decode(SonyFrame.ack(1))!!
        assertTrue(ack0.isAck); assertEquals(1, ack0.sequence.toInt()); assertEquals(0, ack1.sequence.toInt())
        assertEquals(0, ack0.payload.size)
    }

    @Test fun roundTripsPayloadsThatNeedEscaping() {
        val payload = hex(0x3E, 0x3C, 0x3D, 0x00, 0xFF, 0x3D)
        val frame = SonyFrame.encode(SonyFrame.TYPE_COMMAND, 1, payload)
        // Inside the frame only the header and trailer may be 0x3E / 0x3C.
        assertEquals(1, frame.count { it == SonyFrame.HEADER })
        assertEquals(1, frame.count { it == SonyFrame.TRAILER })
        val m = SonyFrame.decode(frame)!!
        assertArrayEquals(payload, m.payload)
        assertEquals(1, m.sequence.toInt())
    }

    @Test fun damagedFramesAreRejected() {
        val frame = SonyFrame.encode(SonyFrame.TYPE_COMMAND, 0, hex(1, 2, 3))
        val flipped = frame.copyOf().also { it[7] = (it[7] + 1).toByte() }
        assertNull(SonyFrame.decode(flipped))
        assertNull(SonyFrame.decode(frame.copyOfRange(0, frame.size - 1)))
        assertNull(SonyFrame.decode(hex(1, 2, 3)))
    }

    @Test fun readerReassemblesFramesSplitAcrossChunks() {
        val a = SonyFrame.encode(SonyFrame.TYPE_COMMAND, 0, hex(0x67, 0x17, 1, 1, 0, 0, 20))
        val b = SonyFrame.ack(1)
        val all = a + b
        val reader = FrameReader()
        val frames = all.toList().chunked(3).flatMap { reader.feed(it.toByteArray()) }
        assertEquals(2, frames.size)
        assertArrayEquals(a, frames[0]); assertArrayEquals(b, frames[1])
    }

    // ---- ambient sound payloads ----

    @Test fun setPayloadsForEachMode() {
        assertArrayEquals(hex(0x68, 0x15, 1, 1, 0, 0, 20), SonyAmbient.set(EarbudMode.NOISE_CANCELLING, 0x15))
        assertArrayEquals(hex(0x68, 0x17, 1, 1, 1, 0, 20), SonyAmbient.set(EarbudMode.AMBIENT, 0x17))
        assertArrayEquals(hex(0x68, 0x15, 1, 0, 0, 0, 20), SonyAmbient.set(EarbudMode.OFF, 0x15))
        assertEquals(0, SonyAmbient.set(EarbudMode.AMBIENT, 0x15, ambientLevel = -5)[6].toInt())
        assertEquals(20, SonyAmbient.set(EarbudMode.AMBIENT, 0x15, ambientLevel = 99)[6].toInt())
    }

    @Test fun reportedModeIsReadBack() {
        assertEquals(EarbudMode.OFF, SonyAmbient.modeOf(hex(0x67, 0x17, 1, 0, 0, 0, 5)))
        assertEquals(EarbudMode.AMBIENT, SonyAmbient.modeOf(hex(0x69, 0x17, 1, 1, 1, 0, 5)))
        assertEquals(EarbudMode.NOISE_CANCELLING, SonyAmbient.modeOf(hex(0x67, 0x15, 1, 1, 0, 0, 5)))
        assertNull(SonyAmbient.modeOf(hex(0x23, 0x00, 0, 0, 0, 0)))
    }

    // ---- a whole conversation against a pretend pair of earbuds ----

    /** Answers like the earbuds: acks every command, replies to hello and to get, acks and announces a set. */
    private class FakeEarbuds(private val variant: Byte?, private val answersHello: Boolean = true) : SonyTransport {
        val received = mutableListOf<ByteArray>()
        private val outbox = ArrayDeque<ByteArray>()
        private var deviceSeq: Byte = 0
        private var mode = EarbudMode.OFF

        private fun say(payload: ByteArray) {
            outbox += SonyFrame.encode(SonyFrame.TYPE_COMMAND, deviceSeq, payload)
            deviceSeq = (1 - deviceSeq).toByte()
        }

        override fun write(bytes: ByteArray) {
            val m = SonyFrame.decode(bytes) ?: return
            if (m.isAck) return // our acks to its messages
            received += m.payload
            if (!answersHello && m.payload[0] == 0x00.toByte()) return
            outbox += SonyFrame.ack(m.sequence)
            when (m.payload[0]) {
                0x00.toByte() -> say(byteArrayOf(0x01, 0x00, 0x03, 0x00, 0x00, 0x00, 0x00, 0x00))
                SonyAmbient.GET -> if (m.payload[1] == variant) say(byteArrayOf(SonyAmbient.RET, m.payload[1], 1, 0, 0, 0, 10))
                SonyAmbient.SET -> {
                    mode = SonyAmbient.modeOf(byteArrayOf(SonyAmbient.RET, m.payload[1], m.payload[2], m.payload[3], m.payload[4], m.payload[5], m.payload[6]))!!
                    say(byteArrayOf(SonyAmbient.NOTIFY, m.payload[1], 1, m.payload[3], m.payload[4], 0, 10))
                }
            }
        }

        override fun read(timeoutMs: Long): ByteArray? = outbox.removeFirstOrNull()
    }

    @Test fun setsTransparencyWithTheVariantTheEarbudsAnswerTo() {
        val earbuds = FakeEarbuds(variant = 0x17)
        val result = SonySession(earbuds, replyTimeoutMs = 50, confirmWaitMs = 50).setMode(EarbudMode.AMBIENT)
        assertEquals(EarbudResult.Done(EarbudMode.AMBIENT, EarbudMode.AMBIENT), result)
        val set = earbuds.received.last()
        assertArrayEquals(SonyAmbient.set(EarbudMode.AMBIENT, 0x17), set)
        // It asked with 0x15 first, got nothing, then 0x17.
        assertEquals(listOf<Byte>(0x15, 0x17), earbuds.received.filter { it[0] == SonyAmbient.GET }.map { it[1] })
    }

    @Test fun firstVariantWorksStraightAway() {
        val earbuds = FakeEarbuds(variant = 0x15)
        val result = SonySession(earbuds, replyTimeoutMs = 50, confirmWaitMs = 50).setMode(EarbudMode.NOISE_CANCELLING)
        assertEquals(EarbudResult.Done(EarbudMode.NOISE_CANCELLING, EarbudMode.NOISE_CANCELLING), result)
        assertEquals(1, earbuds.received.count { it[0] == SonyAmbient.GET })
    }

    @Test fun stillSendsWhenNeitherVariantAnswersTheQuestion() {
        val earbuds = FakeEarbuds(variant = null)
        val result = SonySession(earbuds, replyTimeoutMs = 30, confirmWaitMs = 30).setMode(EarbudMode.OFF)
        assertTrue(result is EarbudResult.Done)
        assertArrayEquals(SonyAmbient.set(EarbudMode.OFF, 0x15), earbuds.received.last())
    }

    @Test fun failsCleanlyWhenTheEarbudsStaySilent() {
        val result = SonySession(FakeEarbuds(variant = 0x15, answersHello = false), replyTimeoutMs = 30).setMode(EarbudMode.OFF)
        val failed = result as EarbudResult.Failed
        assertNotNull(failed.reason)
        assertTrue(failed.reason, failed.reason.contains("Sony app"))
    }
}
