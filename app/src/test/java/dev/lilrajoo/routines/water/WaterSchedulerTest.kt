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
    fun `drink at 09-50 gives reminder in 10-35 to 10-59`() {
        for (seed in 0 until 200) {
            val r = next(at(9, 50), at(9, 50), seed)
            assertInRange(at(10, 35), at(10, 59).withSecond(59), r)
        }
    }

    @Test
    fun `drink at 09-10 gives reminder in 10-00 to 10-59`() {
        for (seed in 0 until 200) {
            val r = next(at(9, 10), at(9, 10), seed)
            assertInRange(at(10, 0), at(10, 59).withSecond(59), r)
        }
    }

    @Test
    fun `ignored reminder at 10-20 gives next in 11-05 to 11-59`() {
        for (seed in 0 until 200) {
            val r = next(at(10, 20), at(10, 20), seed)
            assertInRange(at(11, 5), at(11, 59).withSecond(59), r)
        }
    }

    @Test
    fun `no events today at 08-00 gives first reminder in 09-00 to 09-59`() {
        for (seed in 0 until 200) {
            val r = next(at(8, 0), null, seed)
            assertInRange(at(9, 0), at(9, 59).withSecond(59), r)
        }
    }

    @Test
    fun `drink at 21-40 gives reminder next day 09-00 to 09-59`() {
        val tomorrow = day.plusDays(1)
        for (seed in 0 until 200) {
            val r = next(at(21, 40), at(21, 40), seed)
            assertInRange(at(9, 0, tomorrow), at(9, 59, tomorrow).withSecond(59), r)
        }
    }

    @Test
    fun `drink at 09-50 recomputed at 11-30 gives reminder in 11-30 to 11-59`() {
        for (seed in 0 until 200) {
            val r = next(at(11, 30), at(9, 50), seed)
            assertInRange(at(11, 30), at(11, 59).withSecond(59), r)
        }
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
