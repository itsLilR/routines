package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class GoalHistoryTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val today = LocalDate.of(2026, 12, 17)

    private fun drank(daysAgo: Long, ml: Int) =
        DrinkEntity(timestampMillis = ZonedDateTime.of(today.minusDays(daysAgo), LocalTime.NOON, zone).toInstant().toEpochMilli(), ml = ml)

    @Test
    fun `no history uses the current goal`() =
        assertEquals(2500, GoalHistory(emptyList(), 2500).goalOn(today.minusDays(30)))

    @Test
    fun `raising the goal keeps the old goal for earlier days`() {
        val h = GoalHistory(emptyList(), 2000).withGoal(3000, today)
        assertEquals(2000, h.goalOn(today.minusDays(1)))
        assertEquals(3000, h.goalOn(today))
        assertEquals(3000, h.goalOn(today.plusDays(5)))
    }

    @Test
    fun `two changes on one day keep only the last`() {
        val h = GoalHistory(emptyList(), 2000).withGoal(3000, today).withGoal(2500, today)
        assertEquals(listOf(0L to 2000, today.toEpochDay() to 2500), h.changes)
    }

    @Test
    fun `setting the same goal adds nothing`() {
        val h = GoalHistory(emptyList(), 2000).withGoal(2000, today)
        assertEquals(listOf(0L to 2000), h.changes)
    }

    @Test
    fun `encode and decode round trip and skip junk`() {
        val h = GoalHistory(emptyList(), 2000).withGoal(3000, today)
        assertEquals(h, GoalHistory.decode(h.encode(), 3000))
        assertEquals(listOf(5L to 100), GoalHistory.decode("x,5:100,7:-1,8", 1).changes)
    }

    @Test
    fun `raising the goal today does not break past days of the streak`() {
        val goals = GoalHistory(emptyList(), 2000).withGoal(3000, today)
        val drinks = listOf(drank(0, 500), drank(1, 2000), drank(2, 2000))
        assertEquals(Streak(2, false), WaterStats.streak(drinks, goals, today, zone))
        // Judged against today's goal, the old way, the streak would be gone.
        assertEquals(Streak(0, false), WaterStats.streak(drinks, 3000, today, zone))
    }
}
