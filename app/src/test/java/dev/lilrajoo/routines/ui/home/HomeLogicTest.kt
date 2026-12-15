package dev.lilrajoo.routines.ui.home

import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.ui.theme.Accent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek

class HomeLogicTest {
    @Test fun `greeting by hour`() {
        assertEquals("Good night", greeting(0))
        assertEquals("Good night", greeting(4))
        assertEquals("Good morning", greeting(5))
        assertEquals("Good morning", greeting(11))
        assertEquals("Good afternoon", greeting(12))
        assertEquals("Good afternoon", greeting(17))
        assertEquals("Good evening", greeting(18))
        assertEquals("Good evening", greeting(23))
    }

    @Test fun `subtitle with and without a place`() {
        assertEquals("Tuesday · at Home", homeSubtitle(DayOfWeek.TUESDAY, "Home"))
        assertEquals("Sunday", homeSubtitle(DayOfWeek.SUNDAY, null))
    }

    private val base = LiveStatus(
        batteryPct = 82, charging = true, wifiName = "Home-5G", placeName = "Home", locationOn = true,
        vpnOn = true, ringer = Ringer.VIBRATE, waterMl = 1200, waterGoalMl = 2500,
    )

    @Test fun `chips in order with accents`() {
        val chips = statusChips(base)
        assertEquals(listOf("Battery", "Wi-Fi", "Place", "VPN", "Location", "Ringer"), chips.map { it.label })
        assertEquals(listOf("82% · charging", "Home-5G", "Home", "Connected", "On", "Vibrate"), chips.map { it.value })
        assertEquals(
            listOf(Accent.BATTERY, Accent.NETWORK, Accent.PLACE, Accent.MODE, Accent.PLACE, Accent.SOUND),
            chips.map { it.accent },
        )
        assertNull(chips[1].hint)
    }

    @Test fun `wifi connected but name hidden says Connected with a hint`() {
        val chip = statusChips(base.copy(wifiName = null, wifiConnected = true)).first { it.label == "Wi-Fi" }
        assertEquals("Connected", chip.value)
        assertEquals(WIFI_NAME_HINT, chip.hint)
    }

    @Test fun `wifi off and unknown`() {
        assertEquals("Not connected", statusChips(base.copy(wifiName = null)).first { it.label == "Wi-Fi" }.value)
        assertEquals("Unavailable", statusChips(base.copy(networkKnown = false)).first { it.label == "Wi-Fi" }.value)
        assertEquals("Unavailable", statusChips(base.copy(networkKnown = false)).first { it.label == "VPN" }.value)
    }

    @Test fun `place battery ringer fallbacks`() {
        val chips = statusChips(base.copy(placeName = null, batteryPct = null, ringer = null, charging = false))
        assertEquals("Not at a place", chips.first { it.label == "Place" }.value)
        assertEquals("Unknown", chips.first { it.label == "Battery" }.value)
        assertEquals("Unknown", chips.first { it.label == "Ringer" }.value)
    }

    @Test fun `water ring fraction and label`() {
        assertEquals(0.48f, waterFraction(1200, 2500), 0.001f)
        assertEquals(1f, waterFraction(3000, 2500), 0f)
        assertEquals(0f, waterFraction(100, 0), 0f)
        assertEquals("1.2L", litres(1200))
        assertEquals("2.5", litres(2500, unit = false))
        assertEquals("0.3L", litres(250))
    }

    @Test fun `trigger accent from first trigger`() {
        assertEquals(Accent.PLACE, triggerAccent("[{\"id\":\"trigger.arrive_place\",\"config\":{}}]"))
        assertEquals(Accent.PLACE, triggerAccent("[{\"id\":\"trigger.leave_place\"}]"))
        assertEquals(Accent.MODE, triggerAccent("[{\"id\":\"trigger.time\",\"config\":{\"at\":\"07:00\"}},{\"id\":\"trigger.arrive_place\"}]"))
        assertEquals(Accent.NETWORK, triggerAccent("[]"))
        assertEquals(Accent.NETWORK, triggerAccent("garbage"))
    }
}
