package dev.lilrajoo.routines.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Stored theme choice; [SYSTEM] follows the phone's dark/light setting. */
enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "Follow phone"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

/**
 * The dark [scheme] on true black for OLED screens: the page is black (pixels off) and cards and sheets step up
 * through very dark greys, so they still stand apart. Accent colours are kept.
 */
fun amoled(scheme: androidx.compose.material3.ColorScheme): androidx.compose.material3.ColorScheme = scheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceBright = Color(0xFF2A2A2A),
    surfaceVariant = Color(0xFF1E1E1E),
    inverseOnSurface = Color.Black,
)

/** Whether [mode] resolves to dark, given the phone's current setting. */
fun isDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Compose colours for one accent. */
@Immutable
data class AccentColours(val container: Color, val onContainer: Color, val strong: Color, val hero: Color)

/** The category accents for the current theme. */
@Immutable
class Accents(private val map: Map<Accent, AccentColours>) {
    operator fun get(accent: Accent): AccentColours = map.getValue(accent)
}

fun accentsFor(primary: Color, dark: Boolean): Accents = Accents(
    Accent.entries.associateWith { a ->
        val t = accentTones(a, primary.toArgb(), dark)
        AccentColours(Color(t.container), Color(t.onContainer), Color(t.strong), Color(t.hero))
    },
)

val LocalAccents = staticCompositionLocalOf { accentsFor(Color(0xFFB3410A), dark = false) }

/** Shortcut: `RoutinesAccents[Accent.WATER]`. */
val RoutinesAccents: Accents
    @Composable @ReadOnlyComposable get() = LocalAccents.current

/** Chips 20dp, cards 22dp, tiles 24dp, hero 30dp. */
object Radii {
    val chip = RoundedCornerShape(20.dp)
    val card = RoundedCornerShape(22.dp)
    val tile = RoundedCornerShape(24.dp)
    val hero = RoundedCornerShape(30.dp)
    val icon = RoundedCornerShape(12.dp)
}

private val RoutinesShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

/** Only Follow phone takes the wallpaper (Material You) colours; Light and Dark use the Routines palette. */
fun usesWallpaperColours(mode: ThemeMode): Boolean = mode == ThemeMode.SYSTEM

/**
 * The default [AppTheme] uses Material You on Follow phone and Sunset / Midnight on Light / Dark; any other
 * theme gives its own light and dark palette in every mode.
 */
@Composable
fun RoutinesTheme(mode: ThemeMode, theme: AppTheme = AppTheme.DEFAULT, pureBlack: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isDark(mode, isSystemInDarkTheme())
    val base = schemeFor(theme, dark) ?: when {
        usesWallpaperColours(mode) -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> RoutinesDark
        else -> RoutinesLight
    }
    val scheme = if (dark && pureBlack) amoled(base) else base
    val accents = remember(scheme.primary, dark) { accentsFor(scheme.primary, dark) }
    val typography = remember { routinesTypography() }
    CompositionLocalProvider(LocalAccents provides accents) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = RoutinesShapes, content = content)
    }
}
