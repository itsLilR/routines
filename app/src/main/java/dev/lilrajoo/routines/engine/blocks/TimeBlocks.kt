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

/** At sunrise or sunset (with an offset) where one of your places is; armed by the time-trigger scheduler. */
class SunTrigger(override val config: Map<String, String>) : Trigger {
    private val sunrise = config["event"] != SUNSET
    private val offset = offsetMinutes(config["offset"])
    private val placeId = requireNotNull(config["placeId"]?.toLongOrNull()) { "placeId is required" }
    override val id = ID
    override fun matches(event: Event): Boolean =
        event is Event.SunTick && event.sunrise == sunrise && event.offsetMin == offset && event.placeId == placeId

    companion object {
        const val ID = "trigger.sun"
        const val SUNRISE = "sunrise"
        const val SUNSET = "sunset"
        /** Offset choices as shown, with their minutes. */
        val OFFSETS = linkedMapOf(
            "on time" to 0,
            "15 min before" to -15, "30 min before" to -30, "1 hour before" to -60,
            "15 min after" to 15, "30 min after" to 30, "1 hour after" to 60,
        )

        fun offsetMinutes(choice: String?): Int = OFFSETS[choice] ?: 0
    }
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
            SunTrigger.ID,
            Kind.TRIGGER,
            "Sunrise / sunset",
            listOf(
                ParamSpec("event", "At", ParamType.CHOICE, listOf(SunTrigger.SUNRISE, SunTrigger.SUNSET)),
                ParamSpec("offset", "When", ParamType.CHOICE, SunTrigger.OFFSETS.keys.toList()),
                ParamSpec("placeId", "Where", ParamType.PLACE),
            ),
            group = "Time",
            description = "At sunrise or sunset at one of your places (worked out offline)",
            icon = "schedule",
        ),
        ::SunTrigger,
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
