package dev.lilrajoo.routines.ui.modes

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.ui.rules.BlockDraft
import dev.lilrajoo.routines.ui.rules.ModeDraft

/** A ready-made mode: what it changes while on, and when it starts and ends by itself (both optional). */
data class ModeTemplate(
    val id: String,
    val name: String,
    val description: String,
    val color: Int,
    val icon: String,
    val changes: List<Pair<String, Map<String, String>>>,
    val starts: List<Pair<String, Map<String, String>>> = emptyList(),
    val ends: List<Pair<String, Map<String, String>>> = emptyList(),
)

private val INDIGO = 0xFF5C6BC0.toInt()
private val TEAL = 0xFF26A69A.toInt()
private val RED = 0xFFEF5350.toInt()
private val ORANGE = 0xFFFFA726.toInt()
private val GREEN = 0xFF66BB6A.toInt()
private val PURPLE = 0xFFAB47BC.toInt()

val ModeTemplates: List<ModeTemplate> = listOf(
    ModeTemplate("focus", "Focus", "Do Not Disturb on and the ringer on vibrate", TEAL, "work",
        listOf("action.dnd" to mapOf("state" to "on"), "action.ringer" to mapOf("mode" to "vibrate"))),
    ModeTemplate("night", "Night", "Dim, quiet and Do Not Disturb, 22:30 to 07:00", INDIGO, "bedtime",
        listOf(
            "action.dnd" to mapOf("state" to "on"),
            "action.ringer" to mapOf("mode" to "vibrate"),
            "action.brightness" to mapOf("mode" to "level", "percent" to "10"),
        ),
        starts = listOf("trigger.time" to mapOf("time" to "22:30")), ends = listOf("trigger.time" to mapOf("time" to "07:00"))),
    ModeTemplate("cinema", "Cinema", "Dim screen, louder media, Do Not Disturb on", PURPLE, "play",
        listOf(
            "action.brightness" to mapOf("mode" to "level", "percent" to "15"),
            "action.volume" to mapOf("stream" to "media", "percent" to "60"),
            "action.dnd" to mapOf("state" to "on"),
        )),
    ModeTemplate("driving", "Driving", "Loud media and auto brightness while a Bluetooth device is connected", ORANGE, "phone",
        listOf(
            "action.volume" to mapOf("stream" to "media", "percent" to "80"),
            "action.brightness" to mapOf("mode" to "auto"),
        ),
        starts = listOf("trigger.bluetooth_connected" to emptyMap()), ends = listOf("trigger.bluetooth_disconnected" to emptyMap())),
    ModeTemplate("power_saver", "Power saver", "Dim screen and short timeout from 20% until recharged to 50%", GREEN, "settings",
        listOf(
            "action.brightness" to mapOf("mode" to "level", "percent" to "20"),
            "action.timeout" to mapOf("seconds" to "15"),
            "action.rotate" to mapOf("state" to "off"),
        ),
        starts = listOf("trigger.battery_below" to mapOf("percent" to "20")), ends = listOf("trigger.battery_above" to mapOf("percent" to "50"))),
    ModeTemplate("work_day", "Work", "Vibrate and quiet media, 09:00 to 18:00", RED, "calendar",
        listOf("action.ringer" to mapOf("mode" to "vibrate"), "action.volume" to mapOf("stream" to "media", "percent" to "30")),
        starts = listOf("trigger.time" to mapOf("time" to "09:00")), ends = listOf("trigger.time" to mapOf("time" to "18:00"))),
)

/** The editor draft for [template]; blocks the registry no longer knows are dropped. */
fun ModeTemplate.toDraft(registry: BlockRegistry): ModeDraft {
    fun blocks(list: List<Pair<String, Map<String, String>>>) =
        list.mapNotNull { (id, config) -> registry.spec(id)?.let { BlockDraft(it, config) } }
    return ModeDraft(0, name, color, icon, blocks(changes), blocks(starts), blocks(ends))
}
