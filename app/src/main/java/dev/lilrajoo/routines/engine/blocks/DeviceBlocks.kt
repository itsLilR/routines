package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.Trigger

/** A blank [filter] matches anything; otherwise [actual] must equal it, ignoring case and outer spaces. */
fun nameMatches(filter: String?, actual: String?): Boolean {
    val f = filter?.trim().orEmpty()
    if (f.isEmpty()) return true
    return actual?.trim()?.equals(f, ignoreCase = true) == true
}

private class DeviceTrigger(
    override val id: String,
    override val config: Map<String, String>,
    private val test: (Event, String?) -> Boolean,
) : Trigger {
    override fun matches(event: Event) = test(event, config["name"])
}

private class BatteryTrigger(override val id: String, override val config: Map<String, String>, private val falling: Boolean) : Trigger {
    private val percent = requireNotNull(config["percent"]?.toIntOrNull()) { "percent is required" }
    override fun matches(event: Event) = event is Event.BatteryLevel &&
        if (falling) event.previous >= percent && event.current < percent else event.previous < percent && event.current >= percent
}

object DeviceTriggers {
    const val BATTERY_BELOW = "trigger.battery_below"
    const val BATTERY_ABOVE = "trigger.battery_above"
    const val BLUETOOTH_CONNECTED = "trigger.bluetooth_connected"
    const val BLUETOOTH_DISCONNECTED = "trigger.bluetooth_disconnected"
}

fun registerDeviceBlocks(registry: BlockRegistry) {
    fun named(id: String, label: String, description: String, icon: String, paramLabel: String, test: (Event, String?) -> Boolean) =
        registry.register(
            BlockSpec(id, Kind.TRIGGER, label, listOf(ParamSpec("name", paramLabel, ParamType.TEXT, optional = true)), "Device", description, icon),
        ) { DeviceTrigger(id, it, test) }

    val percent = listOf(ParamSpec("percent", "Percent", ParamType.NUMBER, min = 1, max = 99))
    registry.register(
        BlockSpec(DeviceTriggers.BATTERY_BELOW, Kind.TRIGGER, "Battery drops below", percent, "Device", "When the battery falls under a level (checked about every 15 minutes)", "battery_alert"),
    ) { BatteryTrigger(DeviceTriggers.BATTERY_BELOW, it, falling = true) }
    registry.register(
        BlockSpec(DeviceTriggers.BATTERY_ABOVE, Kind.TRIGGER, "Battery rises to", percent, "Device", "When charging brings the battery up to a level (checked about every 15 minutes)", "battery_charging_full"),
    ) { BatteryTrigger(DeviceTriggers.BATTERY_ABOVE, it, falling = false) }
    named(DeviceTriggers.BLUETOOTH_CONNECTED, "Bluetooth connected", "When a Bluetooth device connects", "bluetooth", "Device name (blank = any)") { e, n ->
        e is Event.BluetoothConnected && nameMatches(n, e.name)
    }
    named(DeviceTriggers.BLUETOOTH_DISCONNECTED, "Bluetooth disconnected", "When a Bluetooth device disconnects", "bluetooth_disabled", "Device name (blank = any)") { e, n ->
        e is Event.BluetoothDisconnected && nameMatches(n, e.name)
    }
}
