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

/** How far behind the even pace through the window counts as "behind" (about one glass). */
const val BEHIND_MARGIN_ML = 250

/**
 * The reminder's text. Normally "1.2 L of 2.5 L today". In the second half of the reminder window, when the
 * total is more than a glass behind an even pace towards the goal, it says what is left and by when instead,
 * e.g. "750 ml to go by 21:00 · 1.8 L of 2.5 L today". Once the goal is met it says so.
 */
fun reminderBody(totalMl: Int, goalMl: Int, now: LocalTime, windowStart: LocalTime, windowEnd: LocalTime): String {
    val today = "${litresText(totalMl)} of ${litresText(goalMl)} today"
    if (goalMl <= 0) return today
    if (totalMl >= goalMl) return "Goal reached \u00B7 $today"
    val span = java.time.Duration.between(windowStart, windowEnd).toMinutes()
    val gone = java.time.Duration.between(windowStart, now).toMinutes()
    if (span <= 0 || gone * 2 < span || gone >= span) return today
    val expected = goalMl.toLong() * gone / span
    if (expected - totalMl <= BEHIND_MARGIN_ML) return today
    val by = windowEnd.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
    return "${amountText(goalMl - totalMl)} to go by $by \u00B7 $today"
}

/** "1.2 L". */
fun litresText(ml: Int): String = String.format(java.util.Locale.US, "%.1f L", ml / 1000.0)

/** "750 ml" under a litre, otherwise "1.3 L". */
fun amountText(ml: Int): String = if (ml < 1000) "$ml ml" else litresText(ml)
