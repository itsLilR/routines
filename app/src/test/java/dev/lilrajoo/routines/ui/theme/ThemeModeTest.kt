package dev.lilrajoo.routines.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {
    @Test fun unknownOrMissingFollowsPhone() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("bogus"))
    }

    @Test fun keysRoundTrip() = ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromKey(it.key)) }

    @Test fun resolvesDark() {
        assertEquals(true, isDark(ThemeMode.SYSTEM, systemDark = true))
        assertEquals(false, isDark(ThemeMode.SYSTEM, systemDark = false))
        assertEquals(false, isDark(ThemeMode.LIGHT, systemDark = true))
        assertEquals(true, isDark(ThemeMode.DARK, systemDark = false))
    }
}
