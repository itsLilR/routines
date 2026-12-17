package dev.lilrajoo.routines.water

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class ReminderBodyTest {
    private val start = LocalTime.of(8, 0)
    private val end = LocalTime.of(22, 0)
    private fun body(total: Int, at: String) = reminderBody(total, 2500, LocalTime.parse(at), start, end)

    @Test
    fun `first half of the day stays plain even when behind`() =
        assertEquals("0.2 L of 2.5 L today", body(200, "14:00"))

    @Test
    fun `second half and on pace stays plain`() =
        // 18:00 is 10/14 of the window: pace is about 1.79 L.
        assertEquals("1.6 L of 2.5 L today", body(1600, "18:00"))

    @Test
    fun `second half and well behind says what is left and by when`() =
        assertEquals("1.5 L to go by 22:00 \u00B7 1.0 L of 2.5 L today", body(1000, "18:00"))

    @Test
    fun `under a litre left is shown in ml`() =
        assertEquals("750 ml to go by 22:00 \u00B7 1.8 L of 2.5 L today", body(1750, "21:00"))

    @Test
    fun `goal reached`() = assertEquals("Goal reached \u00B7 2.6 L of 2.5 L today", body(2600, "21:00"))

    @Test
    fun `outside the window stays plain`() = assertEquals("0.5 L of 2.5 L today", body(500, "23:00"))
}
