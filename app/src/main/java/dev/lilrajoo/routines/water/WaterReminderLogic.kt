package dev.lilrajoo.routines.water

import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.random.Random

/** An empty [waterPlaceIds] means everywhere; otherwise the device must be inside an area of one of them. */
fun shouldRemind(waterPlaceIds: Set<Long>, inside: Map<Long, Set<Long>>): Boolean =
    waterPlaceIds.isEmpty() || waterPlaceIds.any { !inside[it].isNullOrEmpty() }

/** After a reminder fires at [now] (which becomes the last event), when the next one is due. */
fun afterFire(
    now: ZonedDateTime,
    windowStart: LocalTime,
    windowEnd: LocalTime,
    random: Random = Random.Default,
): ZonedDateTime = WaterScheduler.nextReminder(
    now = now,
    lastEvent = now,
    windowStart = windowStart,
    windowEnd = windowEnd,
    random = random,
)
