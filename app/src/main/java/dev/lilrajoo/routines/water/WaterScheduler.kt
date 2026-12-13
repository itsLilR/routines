package dev.lilrajoo.routines.water

import java.time.Duration
import java.time.ZonedDateTime
import java.time.LocalTime
import kotlin.random.Random

object WaterScheduler {
    fun nextReminder(
        now: ZonedDateTime,
        lastEvent: ZonedDateTime?,
        windowStart: LocalTime,
        windowEnd: LocalTime,
        minGap: Duration = Duration.ofMinutes(25),
        random: Random,
    ): ZonedDateTime = TODO()
}
