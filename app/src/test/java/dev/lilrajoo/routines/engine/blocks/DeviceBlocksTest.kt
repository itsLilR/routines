package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceBlocksTest {
    private val registry = BlockRegistry().also { registerDeviceBlocks(it) }

    private fun trigger(id: String, name: String? = null) =
        registry.create(id, if (name == null) emptyMap() else mapOf("name" to name)) as Trigger

    @Test fun blankNameMatchesAnyDevice() {
        val t = trigger(DeviceTriggers.BLUETOOTH_CONNECTED, "")
        assertTrue(t.matches(Event.BluetoothConnected("Car")))
        assertTrue(t.matches(Event.BluetoothConnected(null)))
    }

    @Test fun namedTriggerMatchesIgnoringCaseAndSpaces() {
        val t = trigger(DeviceTriggers.BLUETOOTH_CONNECTED, " my car ")
        assertTrue(t.matches(Event.BluetoothConnected("My Car")))
        assertFalse(t.matches(Event.BluetoothConnected("Headphones")))
    }

    @Test fun namedTriggerNeverMatchesUnknownName() {
        assertFalse(trigger(DeviceTriggers.BLUETOOTH_CONNECTED, "Car").matches(Event.BluetoothConnected(null)))
    }

    @Test fun connectAndDisconnectAreSeparate() {
        val on = trigger(DeviceTriggers.BLUETOOTH_CONNECTED)
        val off = trigger(DeviceTriggers.BLUETOOTH_DISCONNECTED)
        assertFalse(on.matches(Event.BluetoothDisconnected("Car")))
        assertTrue(off.matches(Event.BluetoothDisconnected("Car")))
        assertFalse(off.matches(Event.BluetoothConnected("Car")))
    }

    @Test fun triggersAreInTheDeviceGroup() {
        assertEquals(setOf("Device"), registry.specs(dev.lilrajoo.routines.engine.Kind.TRIGGER).map { it.group }.toSet())
    }
}
