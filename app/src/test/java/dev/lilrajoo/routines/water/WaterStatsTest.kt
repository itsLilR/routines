package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.ui.water.WaterHistory
import dev.lilrajoo.routines.ui.water.dailyBars
import dev.lilrajoo.routines.ui.water.weeklyBars
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

class WaterStatsTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private val today = LocalDate.of(2026, 12, 17) // a Thursday

    private fun drink(d: LocalDate, h: Int, ml: Int) =
        DrinkEntity(timestampMillis = ZonedDateTime.of(d, LocalTime.of(h, 0), zone).toInstant().toEpochMilli(), ml = ml)

    @Test
    fun `daily totals cover seven days oldest first with zeros for empty days`() {
        val drinks = listOf(drink(today, 9, 250), drink(today, 13, 500), drink(today.minusDays(2), 10, 1000), drink(today.minusDays(9), 10, 300))
        val days = WaterStats.dailyTotals(drinks, today, zone)
        assertEquals(7, days.size)
        assertEquals(today.minusDays(6), days.first().date)
        assertEquals(today, days.last().date)
        assertEquals(750, days.last().ml)
        assertEquals(1000, days[4].ml)
        assertEquals(0, days[0].ml)
    }

    @Test
    fun `midnight drink counts for the new day`() {
        val d = DrinkEntity(timestampMillis = ZonedDateTime.of(today, LocalTime.MIDNIGHT, zone).toInstant().toEpochMilli(), ml = 200)
        val days = WaterStats.dailyTotals(listOf(d), today, zone)
        assertEquals(200, days.last().ml)
        assertEquals(0, days[5].ml)
    }

    @Test
    fun `december 2026 splits into monday to sunday weeks clipped to the month`() {
        val weeks = WaterStats.weeklyAverages(emptyList(), YearMonth.of(2026, 12), today, zone)
        // Dec 1 2026 is a Tuesday.
        assertEquals(listOf(1 to 6, 7 to 13, 14 to 20, 21 to 27, 28 to 31), weeks.map { it.start.dayOfMonth to it.end.dayOfMonth })
    }

    @Test
    fun `current week averages only days so far and future weeks have no value`() {
        val mon = LocalDate.of(2026, 12, 14)
        val drinks = (0..3).map { drink(mon.plusDays(it.toLong()), 10, 2000) } // Mon to Thu, 2 L each
        val weeks = WaterStats.weeklyAverages(drinks, YearMonth.of(2026, 12), today, zone)
        assertEquals(2000, weeks[2].avgMl)
        assertNull(weeks[3].avgMl)
        assertNull(weeks[4].avgMl)
        assertEquals(0, weeks[0].avgMl)
    }

    @Test
    fun `a past month averages every day of each week`() {
        val nov = YearMonth.of(2026, 11) // Nov 1 2026 is a Sunday: first week is one day
        val drinks = listOf(drink(LocalDate.of(2026, 11, 1), 9, 1400), drink(LocalDate.of(2026, 11, 2), 9, 700))
        val weeks = WaterStats.weeklyAverages(drinks, nov, today, zone)
        assertEquals(1 to 1, weeks[0].start.dayOfMonth to weeks[0].end.dayOfMonth)
        assertEquals(1400, weeks[0].avgMl)
        assertEquals(100, weeks[1].avgMl) // 700 over 7 days
        assertEquals(30, weeks.last().end.dayOfMonth)
    }

    @Test
    fun `range covers both the last seven days and the shown month`() {
        val (from, to) = WaterStats.rangeMillis(today, YearMonth.of(2026, 10), zone)
        assertEquals(LocalDate.of(2026, 10, 1).atStartOfDay(zone).toInstant().toEpochMilli(), from)
        assertEquals(today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), to)
    }

    @Test
    fun `bars label today and week ranges`() {
        val h = WaterHistory(
            daily = WaterStats.dailyTotals(listOf(drink(today, 9, 1500)), today, zone),
            weekly = WaterStats.weeklyAverages(emptyList(), YearMonth.of(2026, 12), today, zone),
        )
        assertEquals("Today", dailyBars(h).last().label)
        assertEquals("", dailyBars(h).first().valueText)
        assertEquals("1–6", weeklyBars(h).first().label)
        assertNull(weeklyBars(h).last().ml)
    }

    @Test
    fun `drinks on a day are newest first and other days are left out`() {
        val drinks = listOf(drink(today, 9, 250), drink(today, 15, 500), drink(today.minusDays(1), 23, 300))
        assertEquals(listOf(500, 250), WaterStats.drinksOn(drinks, today, zone).map { it.ml })
    }

    @Test
    fun `week days stop at today`() {
        val weeks = WaterStats.weeklyAverages(emptyList(), YearMonth.of(2026, 12), today, zone)
        val days = WaterStats.weekDays(listOf(drink(today, 9, 800)), weeks[2], today, zone)
        assertEquals(4, days.size) // Mon 14 to Thu 17
        assertEquals(800, days.last().ml)
    }
}
