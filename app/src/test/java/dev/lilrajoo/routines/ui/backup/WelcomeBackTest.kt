package dev.lilrajoo.routines.ui.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WelcomeBackTest {
    @Test fun `only the seeded Sleep counts as fresh`() {
        assertTrue(isFreshData(0, 0, emptyList()))
        assertTrue(isFreshData(0, 0, listOf("Sleep")))
        assertFalse(isFreshData(1, 0, listOf("Sleep")))
        assertFalse(isFreshData(0, 1, emptyList()))
        assertFalse(isFreshData(0, 0, listOf("Sleep", "Work")))
        assertFalse(isFreshData(0, 0, listOf("Focus")))
    }
}
