package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.ui.water.streakLabel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class StreakTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val today = LocalDate.of(2026, 12, 17)

    private fun drank(daysAgo: Long, ml: Int) =
        DrinkEntity(timestampMillis = ZonedDateTime.of(today.minusDays(daysAgo), LocalTime.NOON, zone).toInstant().toEpochMilli(), ml = ml)

    private fun streak(vararg d: DrinkEntity) = WaterStats.streak(d.toList(), 2000, today, zone)

    @Test
    fun `no drinks means no streak`() = assertEquals(Streak(0, false), streak())

    @Test
    fun `today met counts today and the days before`() =
        assertEquals(Streak(3, true), streak(drank(0, 2000), drank(1, 2500), drank(2, 1000), drank(2, 1000), drank(4, 3000)))

    @Test
    fun `today still open keeps yesterday's streak alive`() =
        assertEquals(Streak(2, false), streak(drank(0, 500), drank(1, 2000), drank(2, 2000)))

    @Test
    fun `a missed yesterday breaks it`() = assertEquals(Streak(0, false), streak(drank(2, 2000), drank(3, 2000)))

    @Test
    fun `labels`() {
        assertEquals("Hit your goal to start a streak", streakLabel(Streak(0, false)))
        assertEquals("5 day streak", streakLabel(Streak(5, true)))
        assertEquals("2 day streak · drink to keep it", streakLabel(Streak(2, false)))
    }
}
