package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.RuleKind

/** A ready-made automation: block ids with their params, filled in as far as makes sense. */
data class RuleTemplate(
    val id: String,
    val name: String,
    val description: String,
    val triggers: List<Pair<String, Map<String, String>>>,
    val actions: List<Pair<String, Map<String, String>>>,
    val conditions: List<Pair<String, Map<String, String>>> = emptyList(),
    val kind: RuleKind = RuleKind.AUTOMATION,
    val color: Int = 0,
    val icon: String = "",
)

/** Starting points. Anything left blank (a place, a network name) is for the user to fill in before saving. */
val RuleTemplates: List<RuleTemplate> = listOf(
    RuleTemplate("arrive_vpn", "Arrive → VPN on", "Turn Tailscale on when you get to a place",
        listOf("trigger.arrive_place" to emptyMap()), listOf("action.tailscale" to mapOf("state" to "on"))),
    RuleTemplate("leave_vpn", "Leave → VPN off", "Turn Tailscale off when you leave a place",
        listOf("trigger.leave_place" to emptyMap()), listOf("action.tailscale" to mapOf("state" to "off"))),
    RuleTemplate("car_music", "Car Bluetooth → play music", "Start playback when a Bluetooth device connects",
        listOf("trigger.bluetooth_connected" to emptyMap()), listOf("action.media" to mapOf("key" to "play_pause"))),
    RuleTemplate("bedtime_dnd", "Bedtime → Do Not Disturb", "Silence notifications every night",
        listOf("trigger.time" to mapOf("time" to "22:30")), listOf("action.dnd" to mapOf("state" to "on"))),
    RuleTemplate("weekday_morning", "Weekday morning → Do Not Disturb off", "Only on weekdays, at 07:00",
        listOf("trigger.time" to mapOf("time" to "07:00")), listOf("action.dnd" to mapOf("state" to "off")),
        conditions = listOf("condition.day" to mapOf("days" to "weekdays"))),
    RuleTemplate("wind_down", "Wind down at night", "Dim the screen, lower media volume and silence notifications",
        listOf("trigger.time" to mapOf("time" to "22:30")),
        listOf(
            "action.brightness" to mapOf("mode" to "level", "percent" to "20"),
            "action.volume" to mapOf("stream" to "media", "percent" to "20"),
            "action.dnd" to mapOf("state" to "on"),
        )),
    RuleTemplate("charge_reminder", "Evening charge reminder", "At 21:00, nudge you if the battery is under 30%",
        listOf("trigger.time" to mapOf("time" to "21:00")),
        listOf("action.notify" to mapOf("title" to "Charge your phone", "text" to "Battery is getting low.")),
        conditions = listOf("condition.battery" to mapOf("level" to "below", "percent" to "30"))),
    RuleTemplate("work_vibrate", "Work hours → vibrate", "Vibrate from 09:00 on weekdays",
        listOf("trigger.time" to mapOf("time" to "09:00")), listOf("action.ringer" to mapOf("mode" to "vibrate")),
        conditions = listOf("condition.day" to mapOf("days" to "weekdays"))),
    RuleTemplate("work_end_ring", "After work → ringer on", "Ring again from 18:00 on weekdays",
        listOf("trigger.time" to mapOf("time" to "18:00")), listOf("action.ringer" to mapOf("mode" to "ring")),
        conditions = listOf("condition.day" to mapOf("days" to "weekdays"))),
    RuleTemplate("weekend_lie_in", "Weekend lie-in ends", "Let notifications through at 09:00 on weekends",
        listOf("trigger.time" to mapOf("time" to "09:00")), listOf("action.dnd" to mapOf("state" to "off")),
        conditions = listOf("condition.day" to mapOf("days" to "weekends"))),
    RuleTemplate("bt_volume", "Bluetooth → comfortable volume", "Set media volume to 50% when a device connects",
        listOf("trigger.bluetooth_connected" to emptyMap()), listOf("action.volume" to mapOf("stream" to "media", "percent" to "50"))),
    RuleTemplate("arrive_webhook", "Arrive → call a web link", "Hit a smart-home or webhook address when you get to a place",
        listOf("trigger.arrive_place" to emptyMap()),
        listOf("action.web_request" to mapOf("method" to "GET"))),
    RuleTemplate("battery_saver_on", "Low battery → save power (1 of 2)", "Below 30%: VPN off, dim the screen, short timeout. Pair with “Recharged”",
        listOf("trigger.battery_below" to mapOf("percent" to "30")),
        listOf(
            "action.tailscale" to mapOf("state" to "off"),
            "action.brightness" to mapOf("mode" to "level", "percent" to "20"),
            "action.timeout" to mapOf("seconds" to "15"),
            "action.notify" to mapOf("title" to "Power saving on", "text" to "Battery is under 30%: VPN off, screen dimmed."),
        )),
    RuleTemplate("battery_saver_off", "Recharged → back to normal (2 of 2)", "Back to 50%: VPN on, brightness auto, normal timeout",
        listOf("trigger.battery_above" to mapOf("percent" to "50")),
        listOf(
            "action.tailscale" to mapOf("state" to "on"),
            "action.brightness" to mapOf("mode" to "auto"),
            "action.timeout" to mapOf("seconds" to "60"),
            "action.notify" to mapOf("title" to "Power saving off", "text" to "Battery is back above 50%."),
        )),
    RuleTemplate("unplug_reminder", "Nearly full → unplug", "Remind you at 90% while charging",
        listOf("trigger.battery_above" to mapOf("percent" to "90")),
        listOf("action.notify" to mapOf("title" to "Almost full", "text" to "Unplug the charger to save the battery.")),
        conditions = listOf("condition.charging" to mapOf("state" to "charging"))),
    RuleTemplate("morning_dnd", "Morning → Do Not Disturb off", "Let notifications through again",
        listOf("trigger.time" to mapOf("time" to "07:00")), listOf("action.dnd" to mapOf("state" to "off"))),
)

/** The editor draft for [template]; blocks the registry no longer knows are dropped. */
fun RuleTemplate.toDraft(registry: BlockRegistry): RuleDraft {
    fun blocks(list: List<Pair<String, Map<String, String>>>) =
        list.mapNotNull { (id, config) -> registry.spec(id)?.let { BlockDraft(it, config) } }
    return RuleDraft(0, name, true, blocks(triggers), blocks(conditions), blocks(actions), kind = kind, color = color, icon = icon)
}

private fun macro(id: String, name: String, description: String, color: Int, icon: String, vararg actions: Pair<String, Map<String, String>>) =
    RuleTemplate(id, name, description, emptyList(), actions.toList(), kind = RuleKind.MACRO, color = color, icon = icon)

/** One-tap macros. Colours are the first colour of a palette gradient, icons are palette icon keys. */
val MacroTemplates: List<RuleTemplate> = listOf(
    macro("macro_silent_hour", "Silent for an hour", "Silent now, ringer back on after an hour", 0xFF78909C.toInt(), "bedtime",
        "action.ringer" to mapOf("mode" to "silent"), "action.wait" to mapOf("seconds" to "3600"), "action.ringer" to mapOf("mode" to "ring")),
    macro("macro_focus_25", "Focus 25", "Do Not Disturb for 25 minutes, then a sound", 0xFF26A69A.toInt(), "work",
        "action.dnd" to mapOf("state" to "on"), "action.wait" to mapOf("seconds" to "1500"),
        "action.dnd" to mapOf("state" to "off"), "action.play_sound" to mapOf("sound" to "notification")),
    macro("macro_vpn_on", "VPN on", "Switch Tailscale on", 0xFF43A047.toInt(), "star", "action.tailscale" to mapOf("state" to "on")),
    macro("macro_vpn_off", "VPN off", "Switch Tailscale off", 0xFFEF5350.toInt(), "star", "action.tailscale" to mapOf("state" to "off")),
    macro("macro_movie", "Movie mode", "Dim screen, media volume 60%, Do Not Disturb on", 0xFFAB47BC.toInt(), "play",
        "action.brightness" to mapOf("mode" to "level", "percent" to "15"),
        "action.volume" to mapOf("stream" to "media", "percent" to "60"), "action.dnd" to mapOf("state" to "on")),
    macro("macro_leaving", "Leaving the house", "VPN on, ringer on, and a reminder message", 0xFFFFA726.toInt(), "home",
        "action.tailscale" to mapOf("state" to "on"), "action.ringer" to mapOf("mode" to "ring"),
        "action.toast" to mapOf("text" to "Keys, wallet, phone")),
    macro("macro_water_500", "Drank 500 ml", "Log 500 ml of water and show a message", 0xFF29B6F6.toInt(), "favorite",
        "action.log_water" to mapOf("ml" to "500"), "action.toast" to mapOf("text" to "Logged 500 ml")),
    macro("macro_torch", "Flashlight", "Toggle the flashlight", 0xFFFFA726.toInt(), "star", "action.torch" to mapOf("state" to "toggle")),
)
