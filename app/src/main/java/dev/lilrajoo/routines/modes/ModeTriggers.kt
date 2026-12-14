package dev.lilrajoo.routines.modes

import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Trigger
import dev.lilrajoo.routines.engine.blocks.TIME_FORMAT
import dev.lilrajoo.routines.engine.blocks.TimeTrigger
import java.time.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
private data class ModeBlockJson(val id: String, val config: Map<String, String> = emptyMap())

private val modeJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }
private val modeBlocksSerializer = ListSerializer(ModeBlockJson.serializer())

/** Same `[{id, config}]` shape as rule block lists. */
fun encodeModeBlocks(blocks: List<Pair<String, Map<String, String>>>): String =
    modeJson.encodeToString(modeBlocksSerializer, blocks.map { ModeBlockJson(it.first, it.second) })

fun decodeModeBlocks(raw: String): List<Pair<String, Map<String, String>>> =
    if (raw.isBlank()) emptyList()
    else modeJson.decodeFromString(modeBlocksSerializer, raw).map { it.id to it.config }

/** One captured value with the block that changed it, so a restore never depends on the (editable) mode row. */
@Serializable
data class SavedChange(val id: String, val config: Map<String, String> = emptyMap(), val saved: String)

private val savedSerializer = ListSerializer(SavedChange.serializer())

fun encodeSaved(saved: List<SavedChange>): String = modeJson.encodeToString(savedSerializer, saved)

fun decodeSaved(raw: String): List<SavedChange> =
    if (raw.isBlank()) emptyList() else modeJson.decodeFromString(savedSerializer, raw)

/** Throws if a trigger cannot be built. */
fun ModeEntity.startTriggers(registry: BlockRegistry): List<Trigger> =
    decodeModeBlocks(startTriggersJson).map { registry.create(it.first, it.second) as Trigger }

fun ModeEntity.endTriggers(registry: BlockRegistry): List<Trigger> =
    decodeModeBlocks(endTriggersJson).map { registry.create(it.first, it.second) as Trigger }

/**
 * Mode time alarms: request code MODE_BASE + modeId * 16 + index.
 * Indices 0..7 are start triggers, 8..15 are end triggers (index - 8 within the end list).
 */
const val MODE_BASE = 50_000
const val MODE_SLOTS = 16
const val MODE_TRIGGERS_PER_SIDE = 8

/**
 * Rule codes are 10_000 + ruleId * 8 + index, so they reach MODE_BASE once a rule id passes 4_999; mode codes
 * overflow Int past roughly 134 million ids. [modeRequestCodeInRange] lets the scheduler skip (and log) a mode
 * id whose codes would leave the safe range instead of arming an alarm that collides.
 */
fun modeRequestCode(modeId: Long, index: Int): Int = MODE_BASE + (modeId * MODE_SLOTS + index).toInt()

const val MAX_MODE_ID = (Int.MAX_VALUE - MODE_BASE) / MODE_SLOTS - 1L

fun modeRequestCodeInRange(modeId: Long): Boolean = modeId in 0..MAX_MODE_ID

/** Times of [blocks]' time triggers in order; unparsable ones are dropped. */
fun timeTriggerTimes(blocksJson: String): List<LocalTime> =
    decodeModeBlocks(blocksJson)
        .filter { it.first == TimeTrigger.ID }
        .mapNotNull { it.second["time"]?.let { t -> runCatching { LocalTime.parse(t, TIME_FORMAT) }.getOrNull() } }

/** Alarm slot index -> time for every time trigger of the mode (start at 0..7, end at 8..15). */
fun modeAlarmTimes(mode: ModeEntity): Map<Int, LocalTime> {
    val out = LinkedHashMap<Int, LocalTime>()
    timeTriggerTimes(mode.startTriggersJson).take(MODE_TRIGGERS_PER_SIDE).forEachIndexed { i, t -> out[i] = t }
    timeTriggerTimes(mode.endTriggersJson).take(MODE_TRIGGERS_PER_SIDE)
        .forEachIndexed { i, t -> out[MODE_TRIGGERS_PER_SIDE + i] = t }
    return out
}
