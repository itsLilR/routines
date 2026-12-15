package dev.lilrajoo.routines.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.pow

/** Hues in degrees, saturations 0..1. [neutral] tints the surfaces; 0 is pure grey. */
class ThemeSpec(val primaryHue: Float, val primarySat: Float, val secondaryHue: Float, val tertiaryHue: Float, val neutral: Float)

/** A colour theme the user can pick. [DEFAULT] is Sunset / Midnight (and Material You on Follow phone). */
enum class AppTheme(val key: String, val label: String, val spec: ThemeSpec?) {
    DEFAULT("default", "Routines", null),
    GREEN_APPLE("green_apple", "Green Apple", ThemeSpec(125f, 0.55f, 95f, 170f, 0.10f)),
    LAVENDER("lavender", "Lavender", ThemeSpec(265f, 0.55f, 285f, 330f, 0.12f)),
    NORD("nord", "Nord", ThemeSpec(212f, 0.40f, 195f, 160f, 0.14f)),
    STRAWBERRY("strawberry", "Strawberry", ThemeSpec(345f, 0.70f, 15f, 320f, 0.14f)),
    TIDAL_WAVE("tidal_wave", "Tidal Wave", ThemeSpec(190f, 0.75f, 210f, 165f, 0.12f)),
    MONOCHROME("monochrome", "Monochrome", ThemeSpec(0f, 0f, 0f, 0f, 0f));

    companion object {
        /** Keys older versions stored ("wallpaper", "routines") still load, as [DEFAULT]. */
        private val legacy = setOf("wallpaper", "routines")

        fun isKnownKey(key: String) = key in legacy || entries.any { it.key == key }

        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

private fun tone(hue: Float, sat: Float, l: Float) = Color(hslToRgb(floatArrayOf(hue, sat, l)))

/** WCAG contrast ratio between two opaque colours. */
fun contrast(a: Color, b: Color): Float {
    fun lum(c: Color): Float {
        fun ch(v: Float) = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        return 0.2126f * ch(c.red) + 0.7152f * ch(c.green) + 0.0722f * ch(c.blue)
    }
    val x = lum(a); val y = lum(b)
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Darkens a light-theme accent until white text on it reads (4.5:1); keeps the hue and saturation. */
private fun readableOnWhite(hue: Float, sat: Float, startL: Float): Color {
    var l = startL
    var c = tone(hue, sat, l)
    while (contrast(c, Color.White) < 4.5f && l > 0.1f) { l -= 0.01f; c = tone(hue, sat, l) }
    return c
}

/** A full Material scheme built from [spec]: tonal containers, tinted surfaces, AA-readable text on the accents. */
fun generatedScheme(spec: ThemeSpec, dark: Boolean): ColorScheme {
    val ph = spec.primaryHue; val ps = spec.primarySat
    val sh = spec.secondaryHue; val ss = ps * 0.5f
    val th = spec.tertiaryHue; val ts = ps * 0.7f
    val n = spec.neutral
    fun neutral(l: Float, boost: Float = 1f) = tone(ph, (n * boost).coerceAtMost(1f), l)
    return if (dark) darkColorScheme(
        primary = tone(ph, ps * 0.85f, 0.78f), onPrimary = tone(ph, ps, 0.16f),
        primaryContainer = tone(ph, ps * 0.7f, 0.30f), onPrimaryContainer = tone(ph, ps, 0.90f),
        inversePrimary = readableOnWhite(ph, ps, 0.40f),
        secondary = tone(sh, ss, 0.80f), onSecondary = tone(sh, ss, 0.18f),
        secondaryContainer = tone(sh, ss * 0.9f, 0.30f), onSecondaryContainer = tone(sh, ss, 0.90f),
        tertiary = tone(th, ts, 0.80f), onTertiary = tone(th, ts, 0.18f),
        tertiaryContainer = tone(th, ts * 0.8f, 0.30f), onTertiaryContainer = tone(th, ts, 0.90f),
        background = neutral(0.08f), onBackground = neutral(0.90f),
        surface = neutral(0.08f), onSurface = neutral(0.90f),
        surfaceVariant = neutral(0.22f, 1.5f), onSurfaceVariant = neutral(0.78f, 1.5f),
        surfaceTint = tone(ph, ps * 0.85f, 0.78f),
        inverseSurface = neutral(0.90f), inverseOnSurface = neutral(0.20f),
        outline = neutral(0.60f, 1.4f), outlineVariant = neutral(0.30f, 1.4f),
        surfaceBright = neutral(0.24f), surfaceDim = neutral(0.08f),
        surfaceContainerLowest = neutral(0.05f), surfaceContainerLow = neutral(0.10f),
        surfaceContainer = neutral(0.12f), surfaceContainerHigh = neutral(0.16f),
        surfaceContainerHighest = neutral(0.20f),
    ) else lightColorScheme(
        primary = readableOnWhite(ph, ps, 0.40f), onPrimary = Color.White,
        primaryContainer = tone(ph, ps, 0.90f), onPrimaryContainer = tone(ph, ps, 0.14f),
        inversePrimary = tone(ph, ps * 0.85f, 0.78f),
        secondary = readableOnWhite(sh, ss, 0.40f), onSecondary = Color.White,
        secondaryContainer = tone(sh, ss, 0.90f), onSecondaryContainer = tone(sh, ss, 0.14f),
        tertiary = readableOnWhite(th, ts, 0.40f), onTertiary = Color.White,
        tertiaryContainer = tone(th, ts, 0.90f), onTertiaryContainer = tone(th, ts, 0.14f),
        background = neutral(0.98f), onBackground = neutral(0.12f),
        surface = neutral(0.98f), onSurface = neutral(0.12f),
        surfaceVariant = neutral(0.90f, 1.5f), onSurfaceVariant = neutral(0.30f, 1.5f),
        surfaceTint = readableOnWhite(ph, ps, 0.40f),
        inverseSurface = neutral(0.20f), inverseOnSurface = neutral(0.95f),
        outline = neutral(0.48f, 1.4f), outlineVariant = neutral(0.78f, 1.4f),
        surfaceBright = neutral(0.98f), surfaceDim = neutral(0.86f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = neutral(0.96f),
        surfaceContainer = neutral(0.94f), surfaceContainerHigh = neutral(0.92f),
        surfaceContainerHighest = neutral(0.90f),
    )
}

/** The scheme for a named theme; [AppTheme.DEFAULT] has none of its own (see RoutinesLight / RoutinesDark). */
fun schemeFor(theme: AppTheme, dark: Boolean): ColorScheme? = theme.spec?.let { generatedScheme(it, dark) }

/** Three swatches for the picker: primary, secondary and tertiary containers in light. */
fun swatchesFor(theme: AppTheme): List<Color> {
    val s = if (theme == AppTheme.DEFAULT) RoutinesLight else generatedScheme(theme.spec!!, dark = false)
    return listOf(s.primary, s.secondary, s.tertiary)
}

@Suppress("unused")
private fun Color.argb() = toArgb()
