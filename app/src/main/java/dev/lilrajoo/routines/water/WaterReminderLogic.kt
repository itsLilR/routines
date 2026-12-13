package dev.lilrajoo.routines.water

import java.time.LocalTime
import java.time.ZonedDateTime

/** An empty [waterPlaceIds] means everywhere; otherwise the device must be inside an area of one of them. */
fun shouldRemind(waterPlaceIds: Set<Long>, inside: Map<Long, Set<Long>>): Boolean =
    waterPlaceIds.isEmpty() || waterPlaceIds.any { !inside[it].isNullOrEmpty() }

/** Drops selected water places that no longer exist, so a deleted place cannot silence every reminder. */
fun prunePlaceIds(selected: Set<Long>, existing: Set<Long>): Set<Long> = selected.intersect(existing)

/** Milliseconds from [now] until the next [windowEnd], used to time out the ongoing notification. */
fun ongoingTimeoutMillis(now: ZonedDateTime, windowEnd: LocalTime): Long {
    var end = now.with(windowEnd)
    if (!end.isAfter(now)) end = now.toLocalDate().plusDays(1).atTime(windowEnd).atZone(now.zone)
    return java.time.Duration.between(now, end).toMillis()
}
