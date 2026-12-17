package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WaterWidgetLogicTest {
    @Test fun bottleLevelRoundsToTenths() {
        assertEquals(0, bottleLevel(0f))
        assertEquals(5, bottleLevel(0.48f))
        assertEquals(0, bottleLevel(0.04f))
        assertEquals(10, bottleLevel(1.2f))
        assertEquals(0, bottleLevel(-0.3f))
        assertEquals(10, bottleLevel(1f))
    }

    @Test fun lastDrinkLabel() {
        assertEquals("no drinks yet", lastDrinkLabel(null))
        val zone = java.time.ZoneId.of("UTC")
        val millis = java.time.ZonedDateTime.of(2026, 12, 13, 10, 42, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("last 10:42", lastDrinkLabel(millis, zone))
    }

    @Test
    fun `streak caption joins the goal line`() {
        assertEquals(null, streakCaption(0))
        assertEquals("\uD83D\uDD25 5", streakCaption(5))
        assertEquals("of 2.5 L \u00B7 \uD83D\uDD25 5", captionLine("of 2.5 L", streakCaption(5)))
        assertEquals("of 2.5 L", captionLine("of 2.5 L", streakCaption(0)))
    }
}
