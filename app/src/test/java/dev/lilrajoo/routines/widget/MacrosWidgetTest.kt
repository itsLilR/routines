package dev.lilrajoo.routines.widget

import dev.lilrajoo.routines.shortcuts.MACRO_SURFACE_MAX
import dev.lilrajoo.routines.shortcuts.shortcutId
import dev.lilrajoo.routines.shortcuts.surfaceMacros
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacrosWidgetTest {
    private fun macros(n: Int) = (1..n).map { Triple(it.toLong(), "Macro $it", 0xFF5C6BC0.toInt()) }

    @Test fun showsAtMostFourInOrder() {
        val chips = macroChipsFor(macros(6))
        assertEquals(MACRO_SURFACE_MAX, chips.size)
        assertEquals(listOf(1L, 2L, 3L, 4L), chips.map { it.id })
    }

    @Test fun fewerThanFourAreAllKept() = assertEquals(2, surfaceMacros(macros(2)).size)

    @Test fun emptyListGivesNoChips() = assertTrue(macroChipsFor(emptyList()).isEmpty())

    @Test fun shortcutIdUsesTheMacroId() = assertEquals("macro-7", shortcutId(7L))
}
