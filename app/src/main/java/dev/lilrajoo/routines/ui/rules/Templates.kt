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
    RuleTemplate("morning_dnd", "Morning → Do Not Disturb off", "Let notifications through again",
        listOf("trigger.time" to mapOf("time" to "07:00")), listOf("action.dnd" to mapOf("state" to "off"))),
)

/** The editor draft for [template]; blocks the registry no longer knows are dropped. */
fun RuleTemplate.toDraft(registry: BlockRegistry): RuleDraft {
    fun blocks(list: List<Pair<String, Map<String, String>>>) =
        list.mapNotNull { (id, config) -> registry.spec(id)?.let { BlockDraft(it, config) } }
    return RuleDraft(0, name, true, blocks(triggers), blocks(conditions), blocks(actions), kind = RuleKind.AUTOMATION)
}
