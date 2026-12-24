package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Total drunk on one day. */
data class DayTotal(val date: LocalDate, val ml: Int)

/** Average per day for one Monday-to-Sunday week, clipped to the month. Null when no day has started yet. */
data class WeekAverage(val start: LocalDate, val end: LocalDate, val avgMl: Int?)

/** Days in a row with a drink logged. [todayDone] is false until today's first drink (the streak is not lost yet). */
data class Streak(
    val days: Int,
    val todayDone: Boolean,
    val best: Int = 0,
    /** A missed day a restore can save, if any; see [WaterStats.restorableDay]. */
    val restorable: LocalDate? = null,
    val restoresLeft: Int = 0,
)

/** Pure: no Android imports, so it is unit tested. */
object WaterStats {
    /** Totals per day for the [days] days ending with [today], oldest first; days with no drinks are 0. */
    fun dailyTotals(drinks: List<DrinkEntity>, today: LocalDate, zone: ZoneId, days: Int = 7): List<DayTotal> {
        val byDay = totalsByDay(drinks, zone)
        return (days - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayTotal(d, byDay[d] ?: 0)
        }
    }

    /**
     * Monday-to-Sunday weeks of [month] (the first and last are clipped to the month). Each average counts
     * only days up to [today], so the current week is not dragged down by days that have not happened.
     */
    fun weeklyAverages(drinks: List<DrinkEntity>, month: YearMonth, today: LocalDate, zone: ZoneId): List<WeekAverage> {
        val byDay = totalsByDay(drinks, zone)
        val weeks = mutableListOf<WeekAverage>()
        var start = month.atDay(1)
        val last = month.atEndOfMonth()
        while (!start.isAfter(last)) {
            var end = start
            while (end.dayOfWeek != DayOfWeek.SUNDAY && end.isBefore(last)) end = end.plusDays(1)
            val counted = generateSequence(start) { it.plusDays(1) }
                .takeWhile { !it.isAfter(end) && !it.isAfter(today) }
                .toList()
            val avg = if (counted.isEmpty()) null else counted.sumOf { byDay[it] ?: 0 } / counted.size
            weeks += WeekAverage(start, end, avg)
            start = end.plusDays(1)
        }
        return weeks
    }

    /**
     * Counts back from today: today counts from its first drink, however small; until then the streak runs
     * through yesterday. The daily goal plays no part. [restored] days (missed days saved with a streak
     * restore) count too.
     */
    fun streak(
        drinks: List<DrinkEntity>,
        today: LocalDate,
        zone: ZoneId,
        restored: Set<LocalDate> = emptySet(),
    ): Streak {
        val counted = streakDays(drinks, zone, restored)
        val todayDone = today in counted
        var day = today.minusDays(1)
        var days = if (todayDone) 1 else 0
        while (day in counted) {
            days++
            day = day.minusDays(1)
        }
        return Streak(days, todayDone)
    }

    /**
     * The missed day a streak restore would save: the latest missed day in the last [maxBack] days before today,
     * when the day before it counted (so there is a streak to join back up). Null when there is nothing to save.
     */
    fun restorableDay(
        drinks: List<DrinkEntity>,
        today: LocalDate,
        zone: ZoneId,
        restored: Set<LocalDate> = emptySet(),
        maxBack: Long = 7,
    ): LocalDate? {
        val counted = streakDays(drinks, zone, restored)
        val gap = (1..maxBack).map { today.minusDays(it) }.firstOrNull { it !in counted } ?: return null
        return if (gap.minusDays(1) in counted) gap else null
    }

    /** Longest run of days in a row with a drink logged (restored days count). */
    fun bestStreak(drinks: List<DrinkEntity>, zone: ZoneId, restored: Set<LocalDate> = emptySet()): Int {
        val counted = streakDays(drinks, zone, restored).map { it.toEpochDay() }.sorted()
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in counted) {
            run = if (d == prev + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /** Start (inclusive) and end (exclusive) epoch millis covering both charts' data. */
    fun rangeMillis(today: LocalDate, month: YearMonth, zone: ZoneId): Pair<Long, Long> {
        val from = minOf(today.minusDays(6), month.atDay(1))
        val to = maxOf(today, month.atEndOfMonth()).plusDays(1)
        return from.atStartOfDay(zone).toInstant().toEpochMilli() to to.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** That day's drinks, newest first. */
    fun drinksOn(drinks: List<DrinkEntity>, day: LocalDate, zone: ZoneId): List<DrinkEntity> =
        drinks.filter { Instant.ofEpochMilli(it.timestampMillis).atZone(zone).toLocalDate() == day }
            .sortedByDescending { it.timestampMillis }

    /** Totals for each day of [week] up to [today]. */
    fun weekDays(drinks: List<DrinkEntity>, week: WeekAverage, today: LocalDate, zone: ZoneId): List<DayTotal> {
        val byDay = totalsByDay(drinks, zone)
        return generateSequence(week.start) { it.plusDays(1) }
            .takeWhile { !it.isAfter(week.end) && !it.isAfter(today) }
            .map { DayTotal(it, byDay[it] ?: 0) }
            .toList()
    }

    /** Days that count towards the streak: any water logged, or saved with a restore. */
    private fun streakDays(drinks: List<DrinkEntity>, zone: ZoneId, restored: Set<LocalDate>): Set<LocalDate> =
        totalsByDay(drinks, zone).filterValues { it > 0 }.keys + restored

    private fun totalsByDay(drinks: List<DrinkEntity>, zone: ZoneId): Map<LocalDate, Int> =
        drinks.groupBy { Instant.ofEpochMilli(it.timestampMillis).atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.ml } }
}
