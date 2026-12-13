package dev.lilrajoo.routines.engine

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeTriggerSchedulerTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 12, 13, h, m, s, 0, zone)

    @Test
    fun `before today's time gives today`() {
        assertEquals(at(9, 0), nextOccurrence(LocalTime.of(9, 0), at(8, 59, 59)))
    }

    @Test
    fun `equal to today's time gives tomorrow`() {
        assertEquals(at(9, 0).plusDays(1), nextOccurrence(LocalTime.of(9, 0), at(9, 0)))
    }

    @Test
    fun `after today's time gives tomorrow`() {
        assertEquals(at(9, 0).plusDays(1), nextOccurrence(LocalTime.of(9, 0), at(21, 15)))
    }

    @Test
    fun `just past the minute gives tomorrow`() {
        assertEquals(at(9, 0).plusDays(1), nextOccurrence(LocalTime.of(9, 0), at(9, 0, 1)))
    }
}
