package dev.lilrajoo.routines.water

import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Decides when the next "drink water" reminder fires. Pure; no Android imports. */
object WaterScheduler {
    private const val MAX_BLOCKS = 48

    /**
     * One reminder per clock-hour block, at a random second inside the block, at least [minGap]
     * after [lastEvent] (a drink or a reminder) and never before [now]. A block outside
     * [windowStart, windowEnd) is skipped; past [windowEnd] the search jumps to [windowStart] the next day.
     */
    fun nextReminder(
        now: ZonedDateTime,
        lastEvent: ZonedDateTime?,
        windowStart: LocalTime,
        windowEnd: LocalTime,
        minGap: Duration = Duration.ofMinutes(25),
        random: Random,
    ): ZonedDateTime {
        require(windowStart < windowEnd) { "windowStart must be before windowEnd" }
        val zone = now.zone
        val last = lastEvent?.withZoneSameInstant(zone)
        val currentHour = now.truncatedTo(ChronoUnit.HOURS)

        var block = if (last == null || last.isBefore(currentHour)) {
            currentHour
        } else {
            last.truncatedTo(ChronoUnit.HOURS).plusHours(1)
        }

        repeat(MAX_BLOCKS) {
            val blockEnd = block.plusHours(1)
            val time = block.toLocalTime()
            if (time >= windowStart && time < windowEnd) {
                var earliest = maxOf(block, now)
                if (last != null) earliest = maxOf(earliest, last.plus(minGap))
                if (earliest.nano > 0) earliest = earliest.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1)
                if (earliest.isBefore(blockEnd)) {
                    val seconds = Duration.between(earliest, blockEnd).seconds
                    return earliest.plusSeconds(random.nextLong(seconds))
                }
            }
            block = nextBlock(block, windowStart, windowEnd)
        }
        error("No reminder slot found within $MAX_BLOCKS blocks")
    }

    private fun nextBlock(block: ZonedDateTime, windowStart: LocalTime, windowEnd: LocalTime): ZonedDateTime {
        val next = block.plusHours(1)
        val crossedMidnight = next.toLocalDate() != block.toLocalDate()
        return if (!crossedMidnight && next.toLocalTime() >= windowEnd) {
            ZonedDateTime.of(next.toLocalDate().plusDays(1), windowStart, next.zone)
        } else {
            next
        }
    }
}
