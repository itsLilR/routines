package dev.lilrajoo.routines.modes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModeCycleTest {
    private val ids = listOf(10L, 20L, 30L)

    @Test fun offStartsTheFirstMode() = assertEquals(10L, nextModeId(ids, null))
    @Test fun eachTapMovesOn() {
        assertEquals(20L, nextModeId(ids, 10L))
        assertEquals(30L, nextModeId(ids, 20L))
    }
    @Test fun afterTheLastModeItSwitchesOff() = assertNull(nextModeId(ids, 30L))
    @Test fun aDeletedActiveModeRestartsTheCycle() = assertEquals(10L, nextModeId(ids, 99L))
    @Test fun noModesMeansOff() {
        assertNull(nextModeId(emptyList(), null))
        assertNull(nextModeId(emptyList(), 5L))
    }
    @Test fun oneModeToggles() {
        assertEquals(7L, nextModeId(listOf(7L), null))
        assertNull(nextModeId(listOf(7L), 7L))
    }
}
