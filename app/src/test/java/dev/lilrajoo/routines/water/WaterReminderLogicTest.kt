package dev.lilrajoo.routines.water

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterReminderLogicTest {
    @Test
    fun `empty place set reminds everywhere`() {
        assertTrue(shouldRemind(emptySet(), emptyMap()))
    }

    @Test
    fun `inside a water place reminds`() {
        assertTrue(shouldRemind(setOf(1L, 2L), mapOf(2L to setOf(10L))))
    }

    @Test
    fun `outside all water places does not remind`() {
        assertFalse(shouldRemind(setOf(1L), mapOf(3L to setOf(10L))))
        assertFalse(shouldRemind(setOf(1L), emptyMap()))
    }

    @Test
    fun `place with empty area set does not remind`() {
        assertFalse(shouldRemind(setOf(1L), mapOf(1L to emptySet())))
    }

    @Test
    fun `fire at 10-20 schedules next within the 11 o'clock block`() {
        val now = ZonedDateTime.of(2026, 12, 13, 10, 20, 0, 0, ZoneId.of("Europe/London"))
        repeat(50) { seed ->
            val next = afterFire(now, LocalTime.of(9, 0), LocalTime.of(22, 0), Random(seed))
            assertEquals(11, next.hour)
            assertEquals(now.toLocalDate(), next.toLocalDate())
        }
    }
}
