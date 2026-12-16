package dev.lilrajoo.routines.water

import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Decides when the next "drink water" reminder fires. Pure; no Android imports. */
object WaterScheduler {
    const val DEFAULT_MIN_GAP_MIN = 45
    const val DEFAULT_EXTRA_MIN = 30

    /**
     * At least [minGap] after [lastEvent] (a drink or a reminder) and never before [now], plus a random
     * 0..[maxExtra] on top so the time is hard to predict. Outside [windowStart, windowEnd) the time moves
     * to the next window start, with the random extra added again.
     */
    fun nextReminder(
        now: ZonedDateTime,
        lastEvent: ZonedDateTime?,
        windowStart: LocalTime,
        windowEnd: LocalTime,
        minGap: Duration = Duration.ofMinutes(DEFAULT_MIN_GAP_MIN.toLong()),
        maxExtra: Duration = Duration.ofMinutes(DEFAULT_EXTRA_MIN.toLong()),
        random: Random,
    ): ZonedDateTime {
        require(windowStart < windowEnd) { "windowStart must be before windowEnd" }
        val zone = now.zone
        val last = lastEvent?.withZoneSameInstant(zone)
        var base = now
        if (last != null) base = maxOf(base, last.plus(minGap))
        var candidate = base.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1).plusSeconds(extra(maxExtra, random))

        val date = candidate.toLocalDate()
        val time = candidate.toLocalTime()
        if (time >= windowStart && time < windowEnd) return candidate

        val startDate = if (time < windowStart) date else date.plusDays(1)
        candidate = ZonedDateTime.of(startDate, windowStart, zone).plusSeconds(extra(maxExtra, random))
        val lastAllowed = ZonedDateTime.of(startDate, windowEnd, zone).minusSeconds(1)
        return if (candidate.isAfter(lastAllowed)) lastAllowed else candidate
    }

    private fun extra(maxExtra: Duration, random: Random): Long {
        val s = maxExtra.seconds
        return if (s <= 0) 0 else random.nextLong(s + 1)
    }
}
