package dev.lilrajoo.routines.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun onlyFollowPhoneUsesWallpaperColours() {
        assertTrue(usesWallpaperColours(ThemeMode.SYSTEM))
        assertFalse(usesWallpaperColours(ThemeMode.LIGHT))
        assertFalse(usesWallpaperColours(ThemeMode.DARK))
    }
}
