package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.ui.water.restoreLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class StreakRestoresTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val today = LocalDate.of(2026, 12, 17)
    private val goals = GoalHistory(emptyList(), 2000)

    private fun drank(daysAgo: Long, ml: Int = 2000) =
        DrinkEntity(timestampMillis = ZonedDateTime.of(today.minusDays(daysAgo), LocalTime.NOON, zone).toInstant().toEpochMilli(), ml = ml)

    @Test
    fun `a missed yesterday after a streak can be restored, and then counts`() {
        val drinks = listOf(drank(2), drank(3), drank(4))
        val missed = today.minusDays(1)
        assertEquals(missed, WaterStats.restorableDay(drinks, goals, today, zone))
        assertEquals(0, WaterStats.streak(drinks, goals, today, zone).days)
        assertEquals(4, WaterStats.streak(drinks, goals, today, zone, setOf(missed)).days)
        assertNull(WaterStats.restorableDay(drinks, goals, today, zone, setOf(missed)))
    }

    @Test
    fun `an older single gap can join two runs`() {
        val drinks = listOf(drank(1), drank(2), drank(4), drank(5))
        assertEquals(today.minusDays(3), WaterStats.restorableDay(drinks, goals, today, zone))
        assertEquals(5, WaterStats.streak(drinks, goals, today, zone, setOf(today.minusDays(3))).days)
    }

    @Test
    fun `two missed days in a row cannot be restored`() =
        assertNull(WaterStats.restorableDay(listOf(drank(3), drank(4)), goals, today, zone))

    @Test
    fun `nothing to restore without an earlier streak`() =
        assertNull(WaterStats.restorableDay(emptyList(), goals, today, zone))

    @Test
    fun `three per month, counted by when used`() {
        var r = StreakRestores(emptyList())
        assertEquals(3, r.leftThisMonth(today))
        r = r.use(today.minusDays(1), today).use(today.minusDays(5), today).use(today.minusDays(9), today)
        assertEquals(0, r.leftThisMonth(today))
        assertEquals(r, r.use(today.minusDays(12), today)) // none left
        assertEquals(3, r.leftThisMonth(LocalDate.of(2027, 1, 1)))
        assertEquals(r, StreakRestores.decode(r.encode()))
        assertEquals(r, r.use(today.minusDays(1), LocalDate.of(2027, 1, 1))) // already saved
    }

    @Test
    fun `restore label`() {
        assertNull(restoreLabel(Streak(3, true)))
        assertEquals("Streak lost · you can restore it", dev.lilrajoo.routines.ui.water.streakLabel(Streak(0, false, restorable = today)))
        assertEquals("Missed Wed 16 Dec · 2 of 3 restores left this month", restoreLabel(Streak(0, false, restorable = today.minusDays(1), restoresLeft = 2)))
        assertEquals("Missed Wed 16 Dec · no restores left this month", restoreLabel(Streak(0, false, restorable = today.minusDays(1), restoresLeft = 0)))
    }
}
