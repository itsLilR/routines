package dev.lilrajoo.routines.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesWidgetTest {
    private fun modes(n: Int) = (1..n).map { Triple(it.toLong(), "Mode $it", 0xFF5C6BC0.toInt()) }

    @Test fun marksOnlyTheActiveMode() {
        val chips = chipsFor(modes(3), 2L)
        assertEquals(listOf(false, true, false), chips.map { it.on })
    }

    @Test fun noActiveModeMeansAllOff() = assertTrue(chipsFor(modes(3), null).none { it.on })

    @Test fun showsAtMostFourInOrder() {
        val chips = chipsFor(modes(6), null)
        assertEquals(MODES_WIDGET_MAX, chips.size)
        assertEquals(listOf(1L, 2L, 3L, 4L), chips.map { it.id })
    }

    @Test fun anActiveModeBeyondTheFirstFourIsJustNotShown() {
        assertFalse(chipsFor(modes(6), 6L).any { it.on })
    }

    @Test fun emptyListGivesNoChips() = assertTrue(chipsFor(emptyList(), 1L).isEmpty())
}
