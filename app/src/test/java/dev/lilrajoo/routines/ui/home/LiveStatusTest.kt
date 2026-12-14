package dev.lilrajoo.routines.ui.home

import dev.lilrajoo.routines.data.PlaceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveStatusTest {
    private val home = PlaceEntity(id = 1, name = "Home")
    private val office = PlaceEntity(id = 2, name = "Office")

    @Test fun `none inside gives null`() {
        assertNull(placeLabel(emptyMap(), listOf(home, office)))
    }

    @Test fun `inside Home gives Home`() {
        assertEquals("Home", placeLabel(mapOf(1L to setOf(10L)), listOf(home, office)))
    }

    @Test fun `an empty area set does not count as inside`() {
        assertEquals("Office", placeLabel(mapOf(1L to emptySet(), 2L to setOf(3L)), listOf(home, office)))
    }

    @Test fun `inside a deleted place gives null`() {
        assertNull(placeLabel(mapOf(9L to setOf(1L)), listOf(home, office)))
    }

    @Test fun `unknown ssid gives null`() {
        assertNull(cleanSsid("<unknown ssid>"))
        assertNull(cleanSsid(null))
        assertEquals("Home Wifi", cleanSsid("\"Home Wifi\""))
    }

    @Test fun `last ran label`() {
        assertEquals("Never ran", lastRanLabel(null, null) { "" })
        assertEquals("Last ran 07:05 ✓", lastRanLabel(1L, true) { "07:05" })
        assertEquals("Last ran 07:05 ✗", lastRanLabel(1L, false) { "07:05" })
    }
}
