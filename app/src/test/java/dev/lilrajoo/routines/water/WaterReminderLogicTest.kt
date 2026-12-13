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
    fun `prunePlaceIds drops ids of deleted places`() {
        assertEquals(setOf(2L), prunePlaceIds(setOf(1L, 2L), existing = setOf(2L, 3L)))
        assertEquals(emptySet<Long>(), prunePlaceIds(setOf(1L), existing = emptySet()))
        assertEquals(setOf(1L), prunePlaceIds(setOf(1L), existing = setOf(1L)))
    }

    @Test
    fun `deleting the only water place falls back to reminding everywhere`() {
        val pruned = prunePlaceIds(setOf(7L), existing = setOf(1L, 2L))
        assertTrue(shouldRemind(pruned, emptyMap()))
    }

    @Test
    fun `ongoing timeout runs to the window end today`() {
        val zone = ZoneId.of("Europe/London")
        val now = ZonedDateTime.of(2026, 12, 13, 21, 30, 0, 0, zone)
        assertEquals(30 * 60_000L, ongoingTimeoutMillis(now, LocalTime.of(22, 0)))
    }

    @Test
    fun `ongoing timeout after the window end runs to tomorrow's end`() {
        val zone = ZoneId.of("Europe/London")
        val now = ZonedDateTime.of(2026, 12, 13, 23, 0, 0, 0, zone)
        assertEquals(23 * 3_600_000L, ongoingTimeoutMillis(now, LocalTime.of(22, 0)))
    }
}
