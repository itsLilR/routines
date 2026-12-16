package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.ui.water.timingLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

class WaterSchedulerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 12, 14)
    private val start = LocalTime.of(9, 0)
    private val end = LocalTime.of(22, 0)

    private fun at(h: Int, m: Int, d: LocalDate = day): ZonedDateTime =
        ZonedDateTime.of(d, LocalTime.of(h, m), zone)

    private fun next(now: ZonedDateTime, last: ZonedDateTime?, seed: Int, gap: Long = 45, extra: Long = 30) =
        WaterScheduler.nextReminder(now, last, start, end, Duration.ofMinutes(gap), Duration.ofMinutes(extra), Random(seed))

    private fun assertInRange(lo: ZonedDateTime, hi: ZonedDateTime, actual: ZonedDateTime) {
        assertFalse("$actual before $lo", actual.isBefore(lo))
        assertFalse("$actual after $hi", actual.isAfter(hi))
    }

    @Test
    fun `lands between min gap and min gap plus extra after the last event`() {
        for (seed in 0 until 200) {
            val r = next(at(10, 0), at(10, 0), seed)
            assertInRange(at(10, 45), at(11, 15).plusSeconds(1), r)
        }
    }

    @Test
    fun `with zero extra the time is the same every run`() {
        val times = (0 until 20).map { next(at(10, 0), at(10, 0), it, extra = 0) }.toSet()
        assertEquals(1, times.size)
        assertInRange(at(10, 45), at(10, 45).plusSeconds(1), times.first())
    }

    @Test
    fun `extra makes the time vary`() {
        val times = (0 until 50).map { next(at(10, 0), at(10, 0), it) }.toSet()
        assertTrue(times.size > 10)
    }

    @Test
    fun `an old last event never puts the reminder before now`() {
        for (seed in 0 until 100) {
            val r = next(at(14, 0), at(9, 30), seed)
            assertInRange(at(14, 0), at(14, 30).plusSeconds(1), r)
        }
    }

    @Test
    fun `no events yet counts from now`() {
        for (seed in 0 until 100) {
            val r = next(at(12, 0), null, seed)
            assertInRange(at(12, 0), at(12, 30).plusSeconds(1), r)
        }
    }

    @Test
    fun `after the window moves to the next morning plus extra`() {
        for (seed in 0 until 100) {
            val r = next(at(21, 40), at(21, 40), seed)
            assertInRange(at(9, 0, day.plusDays(1)), at(9, 30, day.plusDays(1)), r)
        }
    }

    @Test
    fun `before the window waits for the window start`() {
        for (seed in 0 until 100) {
            val r = next(at(6, 0), null, seed)
            assertInRange(at(9, 0), at(9, 30), r)
        }
    }

    @Test
    fun `always inside the window and never before now or min gap, across random inputs`() {
        val rnd = Random(7)
        for (seed in 0 until 500) {
            val now = at(rnd.nextInt(24), rnd.nextInt(60)).plusSeconds(rnd.nextLong(60))
            val last = if (rnd.nextBoolean()) null else now.minusMinutes(rnd.nextLong(0, 300))
            val gap = rnd.nextLong(15, 240)
            val extra = rnd.nextLong(0, 120)
            val r = next(now, last, seed, gap, extra)
            assertFalse("$r before $now", r.isBefore(now))
            if (last != null) assertFalse("$r within $gap min of $last", r.isBefore(last.plusMinutes(gap)))
            assertEquals(0, r.nano)
            assertTrue("$r outside window", r.toLocalTime() >= start && r.toLocalTime() < end)
        }
    }

    @Test
    fun `windowStart after windowEnd throws`() {
        assertThrows(IllegalArgumentException::class.java) {
            WaterScheduler.nextReminder(at(10, 0), null, end, start, random = Random(1))
        }
    }

    @Test
    fun `timing labels read naturally`() {
        assertEquals("45 min", timingLabel(45))
        assertEquals("1 h 30 min", timingLabel(90))
        assertEquals("2 h", timingLabel(120))
    }
}
