package dev.lilrajoo.routines.water

import dev.lilrajoo.routines.ui.water.dayLabel
import dev.lilrajoo.routines.ui.water.drinkProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DrinkDialogLogicTest {
    private val now = ZonedDateTime.of(2026, 12, 17, 15, 0, 0, 0, ZoneId.of("Asia/Singapore"))

    @Test
    fun `day labels`() {
        val today = LocalDate.of(2026, 12, 17)
        assertEquals("Today", dayLabel(today, today))
        assertEquals("Yesterday", dayLabel(today.minusDays(1), today))
        assertEquals("Mon 14 Dec", dayLabel(LocalDate.of(2026, 12, 14), today))
    }

    @Test
    fun `amount and time checks`() {
        assertNull(drinkProblem(250, now.minusHours(1), now))
        assertEquals("Enter an amount from 1 to 5000 ml.", drinkProblem(null, now, now))
        assertEquals("Enter an amount from 1 to 5000 ml.", drinkProblem(0, now, now))
        assertEquals("That time hasn't happened yet.", drinkProblem(250, now.plusMinutes(1), now))
    }
}
