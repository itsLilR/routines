package dev.lilrajoo.routines.engine

import java.time.LocalTime
import java.time.ZonedDateTime

sealed interface Event {
    data class PlaceArrived(val placeId: Long) : Event
    data class PlaceLeft(val placeId: Long) : Event
    data class TimeTick(val time: LocalTime) : Event
    /** Sunrise ([sunrise] true) or sunset, [offsetMin] minutes after it (negative is before), at place [placeId]. */
    data class SunTick(val sunrise: Boolean, val offsetMin: Int, val placeId: Long) : Event
    /** [name] is null when the device name can't be read (no Nearby devices permission). */
    data class BluetoothConnected(val name: String?) : Event
    data class BluetoothDisconnected(val name: String?) : Event
    /** The battery went from [previous] to [current] percent since the last check. */
    data class BatteryLevel(val previous: Int, val current: Int) : Event
}

interface Trigger {
    val id: String
    val config: Map<String, String>
    fun matches(event: Event): Boolean
}

interface Condition {
    val id: String
    val config: Map<String, String>
    suspend fun isMet(ctx: BlockContext): Boolean
}

interface Action {
    val id: String
    val config: Map<String, String>
    suspend fun run(ctx: BlockContext): ActionResult
}

data class ActionResult(val ok: Boolean, val message: String)

interface BlockContext {
    val now: ZonedDateTime
    suspend fun isInsidePlace(placeId: Long): Boolean
    val android: android.content.Context?
}

enum class RuleKind { AUTOMATION, MACRO }

data class Rule(
    val id: Long,
    val name: String,
    val enabled: Boolean,
    val kind: RuleKind,
    val category: String,
    val triggers: List<Trigger>,
    val conditions: List<Condition>,
    val actions: List<Action>,
)
