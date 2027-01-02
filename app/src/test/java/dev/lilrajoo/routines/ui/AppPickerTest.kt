package dev.lilrajoo.routines.ui

import dev.lilrajoo.routines.ui.blocks.filterApps
import org.junit.Assert.assertEquals
import org.junit.Test

class AppPickerTest {
    private val apps = listOf("app.alextran.immich" to "Immich", "com.instagram.android" to "Instagram", "com.grabtaxi.passenger" to "Grab")

    @Test
    fun `searches names and packages, ignoring case and spaces around`() {
        assertEquals(apps, filterApps(apps, "  "))
        assertEquals(listOf(apps[0]), filterApps(apps, " IMM "))
        assertEquals(listOf(apps[2]), filterApps(apps, "grabtaxi"))
        assertEquals(emptyList<Pair<String, String>>(), filterApps(apps, "zzz"))
    }
}
