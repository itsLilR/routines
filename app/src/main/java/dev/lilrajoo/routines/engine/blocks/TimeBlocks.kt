package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.Trigger
import java.time.DateTimeException
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Times are stored in block configs as "HH:mm". */
val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Parses "HH:mm"; returns null for anything else. */
fun parseTimeOrNull(text: String?): LocalTime? =
    try {
        text?.let { LocalTime.parse(it, TIME_FORMAT) }
    } catch (e: DateTimeException) {
        null
    }

private fun Map<String, String>.time(key: String): LocalTime =
    requireNotNull(parseTimeOrNull(get(key))) { "$key must be HH:mm" }

class TimeTrigger(override val config: Map<String, String>) : Trigger {
    private val time = config.time("time")
    override val id = ID
    override fun matches(event: Event): Boolean =
        event is Event.TimeTick && event.time.hour == time.hour && event.time.minute == time.minute

    companion object { const val ID = "trigger.time" }
}

/** True from [start] (inclusive) to [end] (exclusive); wraps past midnight; start == end means always. */
class TimeWindowCondition(override val config: Map<String, String>) : Condition {
    private val start = config.time("start")
    private val end = config.time("end")
    override val id = ID

    override suspend fun isMet(ctx: BlockContext): Boolean {
        val t = ctx.now.toLocalTime()
        return when {
            start == end -> true
            start < end -> t >= start && t < end
            else -> t >= start || t < end
        }
    }

    companion object { const val ID = "condition.time_window" }
}

fun registerTimeBlocks(registry: BlockRegistry) {
    registry.register(
        BlockSpec(TimeTrigger.ID, Kind.TRIGGER, "At time", listOf(ParamSpec("time", "Time", ParamType.TIME)), "Time", "At a set time of day", "schedule"),
        ::TimeTrigger,
    )
    registry.register(
        BlockSpec(
            TimeWindowCondition.ID,
            Kind.CONDITION,
            "Between times",
            listOf(ParamSpec("start", "From", ParamType.TIME), ParamSpec("end", "To", ParamType.TIME)),
            group = "Time",
            description = "Only between two times of day",
            icon = "timelapse",
        ),
        ::TimeWindowCondition,
    )
}
