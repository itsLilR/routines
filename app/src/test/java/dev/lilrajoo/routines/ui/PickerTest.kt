package dev.lilrajoo.routines.ui

import dev.lilrajoo.routines.ui.blocks.choiceLabel
import dev.lilrajoo.routines.ui.blocks.filterOptions
import org.junit.Assert.assertEquals
import org.junit.Test

class PickerTest {
    @Test
    fun `stored choice values read as words`() {
        assertEquals("Play pause", choiceLabel("play_pause"))
        assertEquals("On", choiceLabel("on"))
    }

    private val apps = listOf("app.alextran.immich" to "Immich", "com.instagram.android" to "Instagram", "com.grabtaxi.passenger" to "Grab")

    @Test
    fun `searches names and packages, ignoring case and spaces around`() {
        assertEquals(apps, filterOptions(apps, "  "))
        assertEquals(listOf(apps[0]), filterOptions(apps, " IMM "))
        assertEquals(listOf(apps[2]), filterOptions(apps, "grabtaxi"))
        assertEquals(emptyList<Pair<String, String>>(), filterOptions(apps, "zzz"))
    }
}
