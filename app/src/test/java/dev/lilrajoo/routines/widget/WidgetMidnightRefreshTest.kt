package dev.lilrajoo.routines.widget

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetMidnightRefreshTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(d: Int, h: Int, m: Int, s: Int) = ZonedDateTime.of(2026, 12, d, h, m, s, 0, zone)

    @Test fun lateEveningGoesToNextDayAtOneAfterMidnight() {
        assertEquals(at(14, 0, 1, 0).toInstant().toEpochMilli(), nextMidnightRefreshMillis(at(13, 23, 30, 0)))
    }

    @Test fun justAfterMidnightGoesToTheFollowingDay() {
        assertEquals(at(14, 0, 1, 0).toInstant().toEpochMilli(), nextMidnightRefreshMillis(at(13, 0, 0, 30)))
    }
}
