package dev.lilrajoo.routines.water

import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Decides when the next "drink water" reminder fires. Pure; no Android imports. */
object WaterScheduler {
    /** Shortest wait after a drink or a reminder. */
    val MIN_GAP: Duration = Duration.ofMinutes(45)

    /** A random extra of up to this much is added on top of [MIN_GAP]. */
    val MAX_EXTRA: Duration = Duration.ofMinutes(45)

    /**
     * [minGap] after [lastEvent] (a drink or a reminder) and never before [now], plus a random extra of up to
     * [maxExtra]. If that lands outside [windowStart, windowEnd), the reminder moves to the next [windowStart]
     * plus a random extra, so nothing fires at night.
     */
    fun nextReminder(
        now: ZonedDateTime,
        lastEvent: ZonedDateTime?,
        windowStart: LocalTime,
        windowEnd: LocalTime,
        minGap: Duration = MIN_GAP,
        maxExtra: Duration = MAX_EXTRA,
        random: Random,
    ): ZonedDateTime {
        require(windowStart < windowEnd) { "windowStart must be before windowEnd" }
        val zone = now.zone
        var base = maxOf(now, lastEvent?.withZoneSameInstant(zone)?.plus(minGap) ?: now)
        if (base.nano > 0) base = base.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1)

        val windowSeconds = Duration.between(windowStart, windowEnd).seconds
        val extraSeconds = minOf(maxExtra.seconds, windowSeconds - 1).coerceAtLeast(0)
        fun extra() = if (extraSeconds > 0) random.nextLong(extraSeconds + 1) else 0L

        val candidate = base.plusSeconds(extra())
        val time = candidate.toLocalTime()
        if (time >= windowStart && time < windowEnd) return candidate

        val day = if (time < windowStart && candidate.toLocalDate() == base.toLocalDate()) candidate.toLocalDate() else candidate.toLocalDate().plusDays(1)
        return ZonedDateTime.of(day, windowStart, zone).plusSeconds(extra())
    }
}
