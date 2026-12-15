package dev.lilrajoo.routines.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AccentsTest {
    private fun hue(argb: Int): Float = rgbToHsl(argb)[0]
    private fun lightness(argb: Int): Float = rgbToHsl(argb)[2]
    private fun hueDistance(a: Float, b: Float): Float { val d = abs(a - b) % 360f; return if (d > 180f) 360f - d else d }

    @Test fun `hsl round trips`() {
        for (c in listOf(0xFF2E7D32.toInt(), 0xFFFF5722.toInt(), 0xFF3F51B5.toInt(), 0xFF808080.toInt())) {
            val back = hslToRgb(rgbToHsl(c))
            for (shift in listOf(0, 8, 16)) {
                assertTrue(abs(((c shr shift) and 0xFF) - ((back shr shift) and 0xFF)) <= 1)
            }
        }
    }

    @Test fun `harmonize moves hue toward primary by at most 15 degrees`() {
        val seed = 0xFFE53935.toInt() // red, hue ~1
        val primary = 0xFF3949AB.toInt() // indigo, hue ~232
        val out = harmonize(seed, primary)
        val moved = hueDistance(hue(seed), hue(out))
        assertTrue("moved $moved", moved in 14f..15.5f)
        assertTrue(hueDistance(hue(out), hue(primary)) < hueDistance(hue(seed), hue(primary)))
    }

    @Test fun `harmonize moves half the way when close`() {
        val seed = hslToRgb(floatArrayOf(100f, 0.6f, 0.5f))
        val primary = hslToRgb(floatArrayOf(110f, 0.6f, 0.5f))
        assertEquals(105f, hue(harmonize(seed, primary)), 1f)
    }

    @Test fun `grey primary leaves accent alone`() {
        val seed = 0xFFE53935.toInt()
        assertEquals(hue(seed), hue(harmonize(seed, 0xFF888888.toInt())), 0.5f)
    }

    @Test fun `dark containers are dark and their text is light, light ones the opposite`() {
        val primary = 0xFF8A9AA8.toInt() // the user's greyish wallpaper primary
        Accent.entries.forEach { a ->
            val d = accentTones(a, primary, dark = true)
            val l = accentTones(a, primary, dark = false)
            assertTrue(lightness(d.container) < 0.3f && lightness(d.onContainer) > 0.75f)
            assertTrue(lightness(l.container) > 0.85f && lightness(l.onContainer) < 0.3f)
            // stays colourful on a muted palette
            assertTrue(a.name, rgbToHsl(d.strong)[1] > 0.45f)
        }
    }

    @Test fun `accents keep distinct hues`() {
        val hues = Accent.entries.filter { it != Accent.BATTERY }.map { hue(accentTones(it, 0xFF8A9AA8.toInt(), true).strong) }
        for (i in hues.indices) for (j in i + 1 until hues.size) assertTrue(hueDistance(hues[i], hues[j]) > 20f)
    }

    @Test fun `theme key round trips and defaults to Routines`() {
        assertEquals(AppTheme.DEFAULT, AppTheme.fromKey(null))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromKey("x"))
        assertEquals(AppTheme.DEFAULT, AppTheme.fromKey("wallpaper"))
        AppTheme.entries.forEach { assertEquals(it, AppTheme.fromKey(it.key)) }
    }

    @Test fun `keys from older backups are still accepted`() {
        assertTrue(AppTheme.isKnownKey("wallpaper"))
        assertTrue(AppTheme.isKnownKey("routines"))
        assertTrue(!AppTheme.isKnownKey("neon"))
    }
}
