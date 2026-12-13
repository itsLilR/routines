package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Trigger
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceBlocksTest {

    private fun ctx(insideId: Long?) = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long): Boolean = placeId == insideId
        override val android: android.content.Context? = null
    }

    private fun registry() = BlockRegistry().also { registerPlaceBlocks(it) }

    @Test
    fun `arrive trigger matches only its placeId`() {
        val trigger = registry().create("trigger.arrive_place", mapOf("placeId" to "7")) as Trigger
        assertTrue(trigger.matches(Event.PlaceArrived(7)))
        assertFalse(trigger.matches(Event.PlaceArrived(8)))
        assertFalse(trigger.matches(Event.PlaceLeft(7)))
        assertFalse(trigger.matches(Event.TimeTick(LocalTime.NOON)))
    }

    @Test
    fun `leave trigger matches only its placeId`() {
        val trigger = registry().create("trigger.leave_place", mapOf("placeId" to "7")) as Trigger
        assertTrue(trigger.matches(Event.PlaceLeft(7)))
        assertFalse(trigger.matches(Event.PlaceLeft(8)))
        assertFalse(trigger.matches(Event.PlaceArrived(7)))
    }

    @Test
    fun `in place condition asks the context`() = runTest {
        val condition = registry().create("condition.in_place", mapOf("placeId" to "7")) as Condition
        assertTrue(condition.isMet(ctx(insideId = 7)))
        assertFalse(condition.isMet(ctx(insideId = 8)))
    }
}
