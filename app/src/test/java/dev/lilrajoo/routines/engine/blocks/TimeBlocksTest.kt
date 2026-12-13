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
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeBlocksTest {

    private fun ctxAt(time: String) = object : BlockContext {
        override val now: ZonedDateTime =
            ZonedDateTime.of(2026, 12, 13, 0, 0, 0, 0, ZoneId.of("UTC")).with(LocalTime.parse(time))
        override suspend fun isInsidePlace(placeId: Long): Boolean = false
        override val android: android.content.Context? = null
    }

    private fun registry() = BlockRegistry().also { registerTimeBlocks(it) }

    private fun window(start: String, end: String) =
        registry().create("condition.time_window", mapOf("start" to start, "end" to end)) as Condition

    @Test
    fun `time window 22-00 to 06-00 contains 23-30 and 05-00, not 12-00`() = runTest {
        val w = window("22:00", "06:00")
        assertTrue(w.isMet(ctxAt("23:30")))
        assertTrue(w.isMet(ctxAt("05:00")))
        assertFalse(w.isMet(ctxAt("12:00")))
    }

    @Test
    fun `window includes start and excludes end`() = runTest {
        val w = window("09:00", "17:00")
        assertTrue(w.isMet(ctxAt("09:00")))
        assertTrue(w.isMet(ctxAt("16:59")))
        assertFalse(w.isMet(ctxAt("17:00")))
        assertFalse(w.isMet(ctxAt("08:59")))
    }

    @Test
    fun `overnight window includes start and excludes end`() = runTest {
        val w = window("22:00", "06:00")
        assertTrue(w.isMet(ctxAt("22:00")))
        assertFalse(w.isMet(ctxAt("06:00")))
    }

    @Test
    fun `equal start and end means always`() = runTest {
        val w = window("08:00", "08:00")
        assertTrue(w.isMet(ctxAt("08:00")))
        assertTrue(w.isMet(ctxAt("03:00")))
    }

    @Test
    fun `time trigger matches only its minute`() {
        val t = registry().create("trigger.time", mapOf("time" to "07:30")) as Trigger
        assertTrue(t.matches(Event.TimeTick(LocalTime.of(7, 30))))
        assertTrue(t.matches(Event.TimeTick(LocalTime.of(7, 30, 45))))
        assertFalse(t.matches(Event.TimeTick(LocalTime.of(7, 31))))
        assertFalse(t.matches(Event.TimeTick(LocalTime.of(8, 30))))
        assertFalse(t.matches(Event.PlaceArrived(1)))
    }

    @Test
    fun `invalid time config is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            registry().create("trigger.time", mapOf("time" to "soon"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            registry().create("trigger.time", emptyMap())
        }
    }
}
