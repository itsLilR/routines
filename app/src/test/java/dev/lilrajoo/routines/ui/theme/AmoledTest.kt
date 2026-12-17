package dev.lilrajoo.routines.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AmoledTest {
    @Test
    fun `pure black page, dark grey cards, accents kept`() {
        val base = darkColorScheme(primary = Color(0xFF7C9BFF), background = Color(0xFF1B1B1F), surface = Color(0xFF1B1B1F))
        val black = amoled(base)
        assertEquals(Color.Black, black.background)
        assertEquals(Color.Black, black.surface)
        assertNotEquals(Color.Black, black.surfaceContainer)
        assertEquals(base.primary, black.primary)
        assertEquals(base.onSurface, black.onSurface)
    }
}
