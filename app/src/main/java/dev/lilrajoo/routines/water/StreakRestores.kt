package dev.lilrajoo.routines.water

import java.time.LocalDate
import java.time.YearMonth

/**
 * Missed days saved with a streak restore: (the day saved, the day the restore was used). A few restores are
 * allowed each calendar month, counted by when they were used. Pure, so it is unit tested.
 */
data class StreakRestores(val uses: List<Pair<LocalDate, LocalDate>>) {

    val days: Set<LocalDate> get() = uses.map { it.first }.toSet()

    fun leftThisMonth(today: LocalDate): Int =
        (PER_MONTH - uses.count { YearMonth.from(it.second) == YearMonth.from(today) }).coerceAtLeast(0)

    /** With [day] saved on [today], or unchanged when none are left or it is already saved. */
    fun use(day: LocalDate, today: LocalDate): StreakRestores =
        if (leftThisMonth(today) <= 0 || day in days) this else StreakRestores(uses + (day to today))

    fun encode(): String = uses.joinToString(",") { "${it.first.toEpochDay()}:${it.second.toEpochDay()}" }

    companion object {
        const val PER_MONTH = 3

        fun decode(raw: String?): StreakRestores = StreakRestores(
            raw.orEmpty().split(',').mapNotNull { part ->
                val bits = part.split(':')
                val day = bits.getOrNull(0)?.toLongOrNull()
                val used = bits.getOrNull(1)?.toLongOrNull()
                if (day == null || used == null) null else LocalDate.ofEpochDay(day) to LocalDate.ofEpochDay(used)
            },
        )
    }
}
