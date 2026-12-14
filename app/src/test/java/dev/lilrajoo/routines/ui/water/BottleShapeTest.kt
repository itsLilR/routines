package dev.lilrajoo.routines.ui.water

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BottleShapeTest {
    private val w = 100f
    private val h = 220f
    private val profile = bottleProfile(w, h)

    @Test
    fun profileIsSymmetricAboutCentre() {
        profile.forEach { (x, y) ->
            assertTrue(
                "no mirror for ($x,$y)",
                profile.any { (mx, my) -> abs(mx - (w - x)) < 0.01f && abs(my - y) < 0.01f },
            )
        }
    }

    @Test
    fun widestPointEqualsWidth() {
        assertEquals(w, profile.maxOf { it.first }, 0.01f)
        assertEquals(0f, profile.minOf { it.first }, 0.01f)
    }

    @Test
    fun neckIsNarrowerThanBody() {
        val topY = profile.minOf { it.second }
        val neck = profile.filter { abs(it.second - topY) < 0.01f }
        val neckWidth = neck.maxOf { it.first } - neck.minOf { it.first }
        assertTrue("neck $neckWidth", neckWidth < 0.45f * w)
        assertTrue(profile.all { it.second in 0f..h })
    }
}
