package dev.lilrajoo.routines.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test fun staggerGrowsThenCaps() {
        assertEquals(0, staggerDelayMs(0))
        assertEquals(80, staggerDelayMs(2))
        assertEquals(320, staggerDelayMs(50))
        assertEquals(0, staggerDelayMs(-3))
    }

    @Test fun reduceMotionOnlyAtZero() {
        assertTrue(reduceMotion(0f))
        assertFalse(reduceMotion(1f))
        assertFalse(reduceMotion(0.5f))
    }
}
