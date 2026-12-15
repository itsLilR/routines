package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.system.Ringer
import java.time.DayOfWeek

/** What the phone is doing right now, read when an automation runs. Checking is reliable even where a trigger would not be. */
interface PhoneState {
    fun batteryPct(): Int?
    fun charging(): Boolean
    fun wifiConnected(): Boolean
    /** The Wi-Fi network name, or null when not on Wi-Fi or Android hides it. */
    fun wifiName(): String?
    fun vpnOn(): Boolean
    fun ringer(): Ringer?
}

private abstract class StateCondition(override val id: String, override val config: Map<String, String>) : Condition {
    protected fun choice(key: String) = requireNotNull(config[key]?.takeIf { it.isNotBlank() }) { "$key is required" }
}

private class BatteryCondition(config: Map<String, String>, private val phone: PhoneState) : StateCondition("condition.battery", config) {
    private val below = choice("level") == "below"
    private val percent = requireNotNull(config["percent"]?.toIntOrNull()) { "percent is required" }
    override suspend fun isMet(ctx: BlockContext): Boolean {
        val pct = phone.batteryPct() ?: return false
        return if (below) pct < percent else pct > percent
    }
}

private class ChargingCondition(config: Map<String, String>, private val phone: PhoneState) : StateCondition("condition.charging", config) {
    private val want = choice("state") == "charging"
    override suspend fun isMet(ctx: BlockContext) = phone.charging() == want
}

private class WifiCondition(config: Map<String, String>, private val phone: PhoneState) : StateCondition("condition.wifi", config) {
    private val connected = choice("state") == "connected"
    private val name = config["name"].orEmpty()
    override suspend fun isMet(ctx: BlockContext): Boolean {
        if (!connected) return !phone.wifiConnected()
        return phone.wifiConnected() && nameMatches(name, phone.wifiName())
    }
}

private class VpnCondition(config: Map<String, String>, private val phone: PhoneState) : StateCondition("condition.vpn", config) {
    private val want = choice("state") == "on"
    override suspend fun isMet(ctx: BlockContext) = phone.vpnOn() == want
}

private class RingerCondition(config: Map<String, String>, private val phone: PhoneState) : StateCondition("condition.ringer", config) {
    private val want = choice("mode")
    override suspend fun isMet(ctx: BlockContext) = phone.ringer()?.name?.lowercase() == want
}

private val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)

private class DayCondition(config: Map<String, String>) : StateCondition("condition.day", config) {
    private val which = choice("days")
    override suspend fun isMet(ctx: BlockContext): Boolean {
        val day = ctx.now.dayOfWeek
        return when (which) {
            "weekdays" -> day in WEEKDAYS
            "weekends" -> day !in WEEKDAYS
            else -> day.name.lowercase() == which
        }
    }
}

val DAY_CHOICES = listOf("weekdays", "weekends") + DayOfWeek.entries.map { it.name.lowercase() }

fun registerStateConditions(registry: BlockRegistry, phone: PhoneState) {
    fun reg(id: String, label: String, description: String, icon: String, params: List<ParamSpec>, factory: (Map<String, String>) -> Any) =
        registry.register(BlockSpec(id, Kind.CONDITION, label, params, "Phone state", description, icon), factory)

    reg("condition.battery", "Battery level", "Only when the battery is below or above a level", "battery_5_bar",
        listOf(
            ParamSpec("level", "Battery is", ParamType.CHOICE, listOf("below", "above")),
            ParamSpec("percent", "Percent", ParamType.NUMBER, min = 1, max = 100),
        )) { BatteryCondition(it, phone) }
    reg("condition.charging", "Charging", "Only while charging, or only while not", "battery_charging_full",
        listOf(ParamSpec("state", "Phone is", ParamType.CHOICE, listOf("charging", "not charging")))) { ChargingCondition(it, phone) }
    reg("condition.wifi", "Wi-Fi", "Only on Wi-Fi (optionally a named network), or only off it", "wifi",
        listOf(
            ParamSpec("state", "Phone is", ParamType.CHOICE, listOf("connected", "not connected")),
            ParamSpec("name", "Network name (blank = any)", ParamType.TEXT, optional = true, onlyWhen = "state" to "connected"),
        )) { WifiCondition(it, phone) }
    reg("condition.vpn", "VPN", "Only while a VPN is on, or only while it is off", "vpn_key",
        listOf(ParamSpec("state", "VPN is", ParamType.CHOICE, listOf("on", "off")))) { VpnCondition(it, phone) }
    reg("condition.ringer", "Ringer mode", "Only when the ringer is ring, vibrate or silent", "volume_up",
        listOf(ParamSpec("mode", "Ringer is", ParamType.CHOICE, listOf("ring", "vibrate", "silent")))) { RingerCondition(it, phone) }
    reg("condition.day", "Day of week", "Only on weekdays, weekends or one day", "calendar_today",
        listOf(ParamSpec("days", "Days", ParamType.CHOICE, DAY_CHOICES))) { DayCondition(it) }
}
