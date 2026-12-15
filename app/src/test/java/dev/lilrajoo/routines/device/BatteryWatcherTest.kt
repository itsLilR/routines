package dev.lilrajoo.routines.device

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Trigger
import dev.lilrajoo.routines.engine.blocks.DeviceTriggers
import dev.lilrajoo.routines.engine.blocks.registerDeviceBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryWatcherTest {
    private val registry = BlockRegistry().also { registerDeviceBlocks(it) }
    private fun trigger(id: String, percent: Int) = registry.create(id, mapOf("percent" to "$percent")) as Trigger

    @Test fun noEventWithoutAPreviousReadingOrChange() {
        assertNull(batteryEvent(null, 50))
        assertNull(batteryEvent(50, null))
        assertNull(batteryEvent(50, 50))
        assertEquals(Event.BatteryLevel(52, 47), batteryEvent(52, 47))
    }

    @Test fun belowFiresOnlyWhenCrossingDownward() {
        val t = trigger(DeviceTriggers.BATTERY_BELOW, 30)
        assertTrue(t.matches(Event.BatteryLevel(31, 29)))
        assertTrue(t.matches(Event.BatteryLevel(30, 29)))
        assertTrue("a big drop between checks still counts", t.matches(Event.BatteryLevel(45, 12)))
        assertFalse("already below", t.matches(Event.BatteryLevel(29, 25)))
        assertFalse("exactly 30 is not below", t.matches(Event.BatteryLevel(35, 30)))
        assertFalse("charging up through it", t.matches(Event.BatteryLevel(25, 35)))
    }

    @Test fun aboveFiresOnlyWhenCrossingUpward() {
        val t = trigger(DeviceTriggers.BATTERY_ABOVE, 50)
        assertTrue(t.matches(Event.BatteryLevel(49, 50)))
        assertTrue(t.matches(Event.BatteryLevel(20, 80)))
        assertFalse("already above", t.matches(Event.BatteryLevel(55, 70)))
        assertFalse("falling through it", t.matches(Event.BatteryLevel(60, 40)))
    }

    @Test fun otherEventsNeverMatch() {
        assertFalse(trigger(DeviceTriggers.BATTERY_BELOW, 30).matches(Event.BluetoothConnected("x")))
    }

    @Test fun detectsBatteryTriggersInStoredJson() {
        assertTrue(usesBatteryTrigger("""[{"id":"trigger.battery_below","config":{"percent":"30"}}]"""))
        assertTrue(usesBatteryTrigger("""[{"id":"trigger.battery_above","config":{}}]"""))
        assertFalse(usesBatteryTrigger("""[{"id":"trigger.time","config":{"time":"07:00"}}]"""))
        assertFalse(usesBatteryTrigger("[]"))
    }
}
