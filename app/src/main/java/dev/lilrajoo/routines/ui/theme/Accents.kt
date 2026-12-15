package dev.lilrajoo.routines.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Fixed category accents. Each keeps its own hue whatever the wallpaper, nudged a little toward
 * the theme's primary so it sits well with Material You (like MaterialColors.harmonize).
 */
enum class Accent(val hue: Float, val saturation: Float) {
    WATER(170f, 0.70f),
    PLACE(24f, 0.85f),
    NETWORK(218f, 0.75f),
    MODE(268f, 0.65f),
    BATTERY(128f, 0.55f),
    SOUND(330f, 0.70f),
}

/** ARGB colours for one accent: a tinted container, text/icons on it, a strong tone and a hero tone for white text. */
data class AccentTones(val container: Int, val onContainer: Int, val strong: Int, val hero: Int)

/** [h, s, l] with h in degrees and s, l in 0..1. */
fun rgbToHsl(argb: Int): FloatArray {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    if (d == 0f) return floatArrayOf(0f, 0f, l)
    val s = d / (1f - abs(2f * l - 1f))
    val h = when (mx) {
        r -> 60f * (((g - b) / d) % 6f)
        g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    return floatArrayOf((h + 360f) % 360f, s.coerceIn(0f, 1f), l)
}

/** Opaque ARGB from [h, s, l]. */
fun hslToRgb(hsl: FloatArray): Int {
    val (h, s, l) = Triple((hsl[0] % 360f + 360f) % 360f, hsl[1].coerceIn(0f, 1f), hsl[2].coerceIn(0f, 1f))
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

/** Rotates [hue] toward [toward] by half the difference, at most 15°. */
private fun harmonizeHue(hue: Float, toward: Float): Float {
    var diff = (toward - hue) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    val step = min(abs(diff) / 2f, 15f) * if (diff < 0) -1f else 1f
    return (hue + step + 360f) % 360f
}

/** [seed] with its hue nudged toward [primary]'s; a grey primary has no hue and leaves it alone. */
fun harmonize(seed: Int, primary: Int): Int {
    val s = rgbToHsl(seed)
    val p = rgbToHsl(primary)
    if (p[1] < 0.05f) return seed
    return hslToRgb(floatArrayOf(harmonizeHue(s[0], p[0]), s[1], s[2]))
}

/** Tones for [accent] in light or dark, harmonised toward [primary]. Saturation is kept high so a muted wallpaper still gets lively accents. */
fun accentTones(accent: Accent, primary: Int, dark: Boolean): AccentTones {
    val p = rgbToHsl(primary)
    val h = if (p[1] < 0.05f) accent.hue else harmonizeHue(accent.hue, p[0])
    val s = accent.saturation
    fun c(sat: Float, l: Float) = hslToRgb(floatArrayOf(h, sat, l))
    return if (dark) {
        AccentTones(container = c(s * 0.55f, 0.19f), onContainer = c(s, 0.84f), strong = c(s, 0.66f), hero = c(s * 0.85f, 0.40f))
    } else {
        AccentTones(container = c(min(s, 0.75f), 0.90f), onContainer = c(s, 0.22f), strong = c(s, 0.42f), hero = c(s, 0.45f))
    }
}
