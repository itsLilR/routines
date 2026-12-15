package dev.lilrajoo.routines.water

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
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

    private fun next(now: ZonedDateTime, last: ZonedDateTime?, seed: Int) =
        WaterScheduler.nextReminder(now, last, start, end, random = Random(seed))

    private fun assertInRange(lo: ZonedDateTime, hi: ZonedDateTime, actual: ZonedDateTime) {
        assertFalse("$actual before $lo", actual.isBefore(lo))
        assertFalse("$actual after $hi", actual.isAfter(hi))
    }

    @Test
    fun `drink at 09-50 gives reminder 45 to 90 minutes later`() {
        for (seed in 0 until 200) assertInRange(at(10, 35), at(11, 20), next(at(9, 50), at(9, 50), seed))
    }

    @Test
    fun `ignored reminder at 10-20 gives the next 45 to 90 minutes later`() {
        for (seed in 0 until 200) assertInRange(at(11, 5), at(11, 50), next(at(10, 20), at(10, 20), seed))
    }

    @Test
    fun `no events yet at 08-00 waits for the window then up to 45 minutes`() {
        for (seed in 0 until 200) assertInRange(at(9, 0), at(9, 45), next(at(8, 0), null, seed))
    }

    @Test
    fun `no events yet inside the window starts from now`() {
        for (seed in 0 until 200) assertInRange(at(13, 0), at(13, 45), next(at(13, 0), null, seed))
    }

    @Test
    fun `drink at 21-40 goes to tomorrow morning`() {
        val tomorrow = day.plusDays(1)
        for (seed in 0 until 200) assertInRange(at(9, 0, tomorrow), at(9, 45, tomorrow), next(at(21, 40), at(21, 40), seed))
    }

    @Test
    fun `an old drink is measured from now not from the drink`() {
        for (seed in 0 until 200) assertInRange(at(11, 30), at(12, 15), next(at(11, 30), at(9, 50), seed))
    }

    @Test
    fun `never closer than 45 minutes to the last event`() {
        for (seed in 0 until 500) {
            val last = at(14, 0)
            val r = next(at(14, 5), last, seed)
            assertFalse("$r too soon", r.isBefore(last.plusMinutes(45)))
        }
    }

    @Test
    fun `the extra really is random`() {
        val times = (0 until 50).map { next(at(10, 0), at(10, 0), it) }.toSet()
        assertTrue(times.size > 20)
    }

    @Test
    fun `result is never before now and is whole seconds`() {
        val rnd = Random(42)
        for (seed in 0 until 1000) {
            val minuteOfDay = rnd.nextInt(0, 24 * 60)
            val now = at(minuteOfDay / 60, minuteOfDay % 60).plusSeconds(rnd.nextLong(60)).plusNanos(rnd.nextLong(1_000_000_000))
            val last = if (rnd.nextBoolean()) null else now.minusMinutes(rnd.nextLong(0, 180))
            val r = next(now, last, seed)
            assertFalse("$r before $now", r.isBefore(now))
            if (last != null) assertFalse("$r within 45 min of $last", r.isBefore(last.plusMinutes(45)))
            assertEquals(0, r.nano)
            assertTrue(r.toLocalTime() >= start && r.toLocalTime() < end)
        }
    }

    @Test
    fun `windowStart after windowEnd throws`() {
        assertThrows(IllegalArgumentException::class.java) {
            WaterScheduler.nextReminder(at(10, 0), null, end, start, random = Random(1))
        }
    }
}
