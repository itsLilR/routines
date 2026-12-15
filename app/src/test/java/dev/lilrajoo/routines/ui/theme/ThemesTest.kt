package dev.lilrajoo.routines.ui.theme

import androidx.compose.material3.ColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {
    private val named = AppTheme.entries.filter { it.spec != null }

    private fun ColorScheme.pairs() = mapOf(
        "primary" to (onPrimary to primary),
        "primaryContainer" to (onPrimaryContainer to primaryContainer),
        "secondary" to (onSecondary to secondary),
        "secondaryContainer" to (onSecondaryContainer to secondaryContainer),
        "tertiary" to (onTertiary to tertiary),
        "tertiaryContainer" to (onTertiaryContainer to tertiaryContainer),
        "surface" to (onSurface to surface),
        "surfaceVariant" to (onSurfaceVariant to surfaceVariant),
        "container" to (onSurface to surfaceContainerHighest),
    )

    @Test fun textIsReadableOnEveryRoleInEveryThemeAndMode() {
        for (t in named) for (dark in listOf(false, true)) {
            generatedScheme(t.spec!!, dark).pairs().forEach { (role, p) ->
                val ratio = contrast(p.first, p.second)
                assertTrue("${t.label} ${if (dark) "dark" else "light"} $role is $ratio", ratio >= 4.5f)
            }
        }
    }

    @Test fun darkIsDarkAndLightIsLight() {
        for (t in named) {
            assertTrue(t.label, generatedScheme(t.spec!!, true).background.red < 0.2f)
            assertTrue(t.label, generatedScheme(t.spec!!, false).background.red > 0.9f)
        }
    }

    @Test fun everyThemeHasItsOwnPrimary() {
        val primaries = named.map { generatedScheme(it.spec!!, false).primary }
        assertEquals(primaries.size, primaries.toSet().size)
    }

    @Test fun monochromeHasNoTint() {
        val s = generatedScheme(AppTheme.MONOCHROME.spec!!, false)
        assertEquals(s.primary.red, s.primary.blue, 0.01f)
        assertEquals(s.surface.red, s.surface.green, 0.01f)
    }

    @Test fun defaultThemeUsesTheBuiltInSchemes() {
        assertNull(schemeFor(AppTheme.DEFAULT, true))
        assertNotNull(schemeFor(AppTheme.NORD, true))
        assertNotEquals(schemeFor(AppTheme.NORD, true), schemeFor(AppTheme.NORD, false))
    }

    @Test fun builtInSchemesAreReadableToo() {
        for (s in listOf(RoutinesLight, RoutinesDark)) s.pairs().forEach { (role, p) ->
            assertTrue("$role ${contrast(p.first, p.second)}", contrast(p.first, p.second) >= 4.5f)
        }
    }
}
