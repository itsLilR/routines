package dev.lilrajoo.routines.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** Where the app's colour scheme comes from. */
enum class ColourSource(val key: String, val label: String) {
    WALLPAPER("wallpaper", "Wallpaper (Material You)"),
    ROUTINES("routines", "Routines palette");

    companion object {
        fun fromKey(key: String?): ColourSource = entries.firstOrNull { it.key == key } ?: WALLPAPER
    }
}

/** The fixed Routines palette: green-teal primary, indigo-purple secondary, blue tertiary, green-tinted surfaces. */
val RoutinesLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF006C5B), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9DF2DB), onPrimaryContainer = Color(0xFF00201A),
    inversePrimary = Color(0xFF72D8BE),
    secondary = Color(0xFF5B4FC4), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4DFFF), onSecondaryContainer = Color(0xFF170065),
    tertiary = Color(0xFF2F62C8), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDAE2FF), onTertiaryContainer = Color(0xFF001946),
    background = Color(0xFFF4FAF6), onBackground = Color(0xFF161D1A),
    surface = Color(0xFFF4FAF6), onSurface = Color(0xFF161D1A),
    surfaceVariant = Color(0xFFDCE5E0), onSurfaceVariant = Color(0xFF3F4945),
    surfaceTint = Color(0xFF006C5B),
    inverseSurface = Color(0xFF2B322F), inverseOnSurface = Color(0xFFECF2EE),
    outline = Color(0xFF6F7975), outlineVariant = Color(0xFFBFC9C4),
    surfaceBright = Color(0xFFF4FAF6), surfaceDim = Color(0xFFD5DBD7),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFEEF5F0),
    surfaceContainer = Color(0xFFE8F0EB), surfaceContainerHigh = Color(0xFFE2EAE5),
    surfaceContainerHighest = Color(0xFFDCE4DF),
)

/** Dark Routines palette: deep green/indigo near-black surfaces, not grey. */
val RoutinesDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF6EE0C2), onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF005144), onPrimaryContainer = Color(0xFF8FF8DC),
    inversePrimary = Color(0xFF006C5B),
    secondary = Color(0xFFC7BFFF), onSecondary = Color(0xFF2C1A94),
    secondaryContainer = Color(0xFF4434AB), onSecondaryContainer = Color(0xFFE4DFFF),
    tertiary = Color(0xFFB0C6FF), onTertiary = Color(0xFF002D6F),
    tertiaryContainer = Color(0xFF1D4AAE), onTertiaryContainer = Color(0xFFDAE2FF),
    background = Color(0xFF0B1412), onBackground = Color(0xFFDDE5E1),
    surface = Color(0xFF0B1412), onSurface = Color(0xFFDDE5E1),
    surfaceVariant = Color(0xFF2A3633), onSurfaceVariant = Color(0xFFBEC9C4),
    surfaceTint = Color(0xFF6EE0C2),
    inverseSurface = Color(0xFFDDE5E1), inverseOnSurface = Color(0xFF2B322F),
    outline = Color(0xFF88938F), outlineVariant = Color(0xFF3F4945),
    surfaceBright = Color(0xFF2E3A39), surfaceDim = Color(0xFF0B1412),
    surfaceContainerLowest = Color(0xFF070E0D), surfaceContainerLow = Color(0xFF111B1C),
    surfaceContainer = Color(0xFF15201F), surfaceContainerHigh = Color(0xFF1D2A2A),
    surfaceContainerHighest = Color(0xFF263434),
)
