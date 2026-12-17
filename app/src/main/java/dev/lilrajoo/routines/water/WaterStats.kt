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

/** Days in a row the goal was met. [todayDone] is false while today is still open (the streak is not lost yet). */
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
     * Counts back from today: today counts once its goal is met; until then the streak runs through yesterday.
     * Every day is judged against the same [goalMl].
     */
    fun streak(drinks: List<DrinkEntity>, goalMl: Int, today: LocalDate, zone: ZoneId): Streak =
        streak(drinks, GoalHistory(emptyList(), goalMl), today, zone)

    /**
     * As above, but each day is judged against the goal that applied that day, and [restored] days (missed days
     * saved with a streak restore) count as met.
     */
    fun streak(
        drinks: List<DrinkEntity>,
        goals: GoalHistory,
        today: LocalDate,
        zone: ZoneId,
        restored: Set<LocalDate> = emptySet(),
    ): Streak {
        val met = metDays(drinks, goals, zone, restored)
        val todayDone = today in met
        var day = today.minusDays(1)
        var days = if (todayDone) 1 else 0
        while (day in met) {
            days++
            day = day.minusDays(1)
        }
        return Streak(days, todayDone)
    }

    /**
     * The missed day a streak restore would save: the latest missed day in the last [maxBack] days before today,
     * when the day before it was met (so there is a streak to join back up). Null when there is nothing to save.
     */
    fun restorableDay(
        drinks: List<DrinkEntity>,
        goals: GoalHistory,
        today: LocalDate,
        zone: ZoneId,
        restored: Set<LocalDate> = emptySet(),
        maxBack: Long = 7,
    ): LocalDate? {
        val met = metDays(drinks, goals, zone, restored)
        val gap = (1..maxBack).map { today.minusDays(it) }.firstOrNull { it !in met } ?: return null
        return if (gap.minusDays(1) in met) gap else null
    }

    /** Longest run of days in a row that met the goal that applied on each day (restored days count). */
    fun bestStreak(drinks: List<DrinkEntity>, goals: GoalHistory, zone: ZoneId, restored: Set<LocalDate> = emptySet()): Int {
        val met = metDays(drinks, goals, zone, restored).map { it.toEpochDay() }.sorted()
        var best = 0
        var run = 0
        var prev = Long.MIN_VALUE
        for (d in met) {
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

    private fun metDays(drinks: List<DrinkEntity>, goals: GoalHistory, zone: ZoneId, restored: Set<LocalDate>): Set<LocalDate> =
        totalsByDay(drinks, zone).filter { (day, ml) -> goals.goalOn(day).let { it > 0 && ml >= it } }.keys + restored

    private fun totalsByDay(drinks: List<DrinkEntity>, zone: ZoneId): Map<LocalDate, Int> =
        drinks.groupBy { Instant.ofEpochMilli(it.timestampMillis).atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.ml } }
}
