package dev.lilrajoo.routines.engine

import dev.lilrajoo.routines.engine.blocks.SunTrigger
import dev.lilrajoo.routines.engine.blocks.TimeTrigger
import dev.lilrajoo.routines.engine.blocks.parseTimeOrNull
import java.time.LocalTime
import java.time.ZonedDateTime

/** A place's location for sun triggers: (latitude, longitude). */
typealias LatLng = Pair<Double, Double>

/**
 * A trigger that fires at a moment an alarm can be set for: a fixed time of day, or sunrise / sunset (plus an
 * offset) at one of your places. Rules and modes arm one alarm per timed trigger, in trigger order.
 */
sealed interface TimedTrigger {
    /** The event dispatched when its alarm goes off. */
    val event: Event

    /** The next moment strictly after [now] it fires, or null when it can't be worked out (place gone, polar day). */
    fun nextFire(now: ZonedDateTime, places: Map<Long, LatLng>): ZonedDateTime?

    data class Fixed(val time: LocalTime) : TimedTrigger {
        override val event: Event get() = Event.TimeTick(time)
        override fun nextFire(now: ZonedDateTime, places: Map<Long, LatLng>): ZonedDateTime = nextOccurrence(time, now)
    }

    data class Sun(val sunrise: Boolean, val offsetMin: Int, val placeId: Long) : TimedTrigger {
        override val event: Event get() = Event.SunTick(sunrise, offsetMin, placeId)
        override fun nextFire(now: ZonedDateTime, places: Map<Long, LatLng>): ZonedDateTime? {
            val (lat, lng) = places[placeId] ?: return null
            // Today, tomorrow, or a little later at high latitudes where a day can have no sunrise or sunset.
            for (days in 0L..3L) {
                val at = SunTimes.event(now.toLocalDate().plusDays(days), lat, lng, now.zone, sunrise)
                    ?.plusMinutes(offsetMin.toLong()) ?: continue
                if (at.isAfter(now)) return at
            }
            return null
        }
    }

    companion object {
        /** The timed trigger for a block, or null when the block isn't one (or its config is unusable). */
        fun from(id: String, config: Map<String, String>): TimedTrigger? = when (id) {
            TimeTrigger.ID -> parseTimeOrNull(config["time"])?.let(::Fixed)
            SunTrigger.ID -> config["placeId"]?.toLongOrNull()?.let { place ->
                Sun(config["event"] != SunTrigger.SUNSET, SunTrigger.offsetMinutes(config["offset"]), place)
            }
            else -> null
        }
    }
}

/** Next moment at [time] strictly after [now]: today if still ahead, otherwise tomorrow. */
fun nextOccurrence(time: LocalTime, now: ZonedDateTime): ZonedDateTime {
    val today = now.with(time)
    return if (now.isBefore(today)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}
