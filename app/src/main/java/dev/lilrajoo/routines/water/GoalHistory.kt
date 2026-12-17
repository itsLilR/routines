package dev.lilrajoo.routines.water

import java.time.LocalDate

/**
 * Which daily goal applied on which day, so changing the goal never rewrites past days (and the streak).
 * [changes] are (epoch day the goal started, goal ml), oldest first. Pure, so it is unit tested.
 */
data class GoalHistory(val changes: List<Pair<Long, Int>>, val current: Int) {

    /** The goal that applied on [day]; days before any recorded change use the oldest recorded goal. */
    fun goalOn(day: LocalDate): Int {
        val e = day.toEpochDay()
        return changes.lastOrNull { it.first <= e }?.second ?: changes.firstOrNull()?.second ?: current
    }

    /**
     * History after setting the goal to [ml] on [today]. The first change also records the old goal as
     * applying to every earlier day; a second change on the same day replaces the first.
     */
    fun withGoal(ml: Int, today: LocalDate): GoalHistory {
        val day = today.toEpochDay()
        val base = changes.ifEmpty { listOf(0L to current) }.filter { it.first < day }
        val next = if (base.lastOrNull()?.second == ml) base else base + (day to ml)
        return GoalHistory(next, ml)
    }

    fun encode(): String = changes.joinToString(",") { "${it.first}:${it.second}" }

    companion object {
        /** Bad entries are skipped rather than failing, so a corrupt value only loses history. */
        fun decode(raw: String?, current: Int): GoalHistory {
            val changes = raw.orEmpty().split(',').mapNotNull { part ->
                val bits = part.split(':')
                val day = bits.getOrNull(0)?.toLongOrNull()
                val ml = bits.getOrNull(1)?.toIntOrNull()
                if (day == null || ml == null || ml <= 0) null else day to ml
            }.sortedBy { it.first }
            return GoalHistory(changes, current)
        }
    }
}
