package dev.lilrajoo.routines.places

import dev.lilrajoo.routines.engine.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceStateTrackerTest {
    private val tracker = PlaceStateTracker()

    @Test
    fun `first area entry emits Arrived`() {
        val (state, event) = tracker.onAreaEnter(1, 10, emptyMap())
        assertEquals(mapOf(1L to setOf(10L)), state)
        assertEquals(Event.PlaceArrived(1), event)
    }

    @Test
    fun `second area entry of same place emits nothing`() {
        val (state, event) = tracker.onAreaEnter(1, 11, mapOf(1L to setOf(10L)))
        assertEquals(mapOf(1L to setOf(10L, 11L)), state)
        assertNull(event)
    }

    @Test
    fun `exit of one area while inside another emits nothing`() {
        val (state, event) = tracker.onAreaExit(1, 10, mapOf(1L to setOf(10L, 11L)))
        assertEquals(mapOf(1L to setOf(11L)), state)
        assertNull(event)
    }

    @Test
    fun `exit of last area emits Left`() {
        val (state, event) = tracker.onAreaExit(1, 10, mapOf(1L to setOf(10L), 2L to setOf(20L)))
        assertEquals(mapOf(2L to setOf(20L)), state)
        assertEquals(Event.PlaceLeft(1), event)
    }

    @Test
    fun `duplicate enter for same area emits nothing`() {
        val before = mapOf(1L to setOf(10L))
        val (state, event) = tracker.onAreaEnter(1, 10, before)
        assertEquals(before, state)
        assertNull(event)
    }

    @Test
    fun `exit of an area we were not inside emits nothing`() {
        val (state, event) = tracker.onAreaExit(1, 10, emptyMap())
        assertEquals(emptyMap<Long, Set<Long>>(), state)
        assertNull(event)
    }

    @Test
    fun `prune drops deleted area`() {
        val inside = mapOf(1L to setOf(10L, 11L))
        val existing = mapOf(1L to setOf(10L))
        assertEquals(mapOf(1L to setOf(10L)), pruneInside(inside, existing))
    }

    @Test
    fun `prune drops deleted place`() {
        val inside = mapOf(1L to setOf(10L), 2L to setOf(20L))
        val existing = mapOf(2L to setOf(20L))
        assertEquals(mapOf(2L to setOf(20L)), pruneInside(inside, existing))
    }

    @Test
    fun `prune keeps existing pairs`() {
        val inside = mapOf(1L to setOf(10L), 2L to setOf(20L, 21L))
        val existing = mapOf(1L to setOf(10L, 12L), 2L to setOf(20L, 21L))
        assertEquals(inside, pruneInside(inside, existing))
    }

    @Test
    fun `sequential transforms enter two areas of one place emit one Arrived`() {
        val events = mutableListOf<Event>()
        var state = emptyMap<Long, Set<Long>>()
        for (areaId in listOf(10L, 11L)) {
            val (next, event) = tracker.onAreaEnter(1, areaId, state)
            state = next
            event?.let { events += it }
        }
        assertEquals(mapOf(1L to setOf(10L, 11L)), state)
        assertEquals(listOf<Event>(Event.PlaceArrived(1)), events)
    }

    @Test
    fun `only geofence-not-available clears the inside state`() {
        assertTrue(shouldClearInsideOnError(1000))
        assertFalse(shouldClearInsideOnError(1001))
        assertFalse(shouldClearInsideOnError(1004))
    }
}
