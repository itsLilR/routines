package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {
    private val quick = listOf(250, 500, 750, 1000)

    private fun layout(w: Int, h: Int, amounts: List<Int> = quick) =
        widgetLayout(DpSize(w.dp, h.dp), amounts)

    @Test fun bucketsFollowSize() {
        assertEquals(Bucket.TINY, layout(57, 57).bucket)
        assertEquals(Bucket.TINY, layout(70, 70).bucket)
        assertEquals(Bucket.TINY, layout(100, 300).bucket)
        assertEquals(Bucket.SMALL, layout(160, 70).bucket)
        assertEquals(Bucket.SMALL, layout(320, 70).bucket)
        assertEquals(Bucket.MEDIUM, layout(160, 160).bucket)
        assertEquals(Bucket.MEDIUM, layout(240, 200).bucket)
        assertEquals(Bucket.LARGE, layout(320, 160).bucket)
        assertEquals(Bucket.LARGE, layout(400, 400).bucket)
    }

    @Test fun tinyShowsNoButtons() {
        assertTrue(layout(70, 70).buttons.isEmpty())
    }

    @Test fun smallShowsOnePlus250() {
        assertEquals(listOf(250), layout(160, 70).buttons)
    }

    @Test fun mediumShowsPlus250AndPlus500() {
        assertEquals(listOf(250, 500), layout(160, 160).buttons)
        assertTrue(layout(160, 160).stacked)
    }

    @Test fun largeShowsUpToFourThatFit() {
        assertEquals(listOf(250, 500, 750, 1000), layout(400, 200).buttons)
        assertTrue(layout(320, 160).buttons.size in 3..4)
        assertFalse(layout(320, 160).stacked)
    }

    @Test fun lastLabelOnlyWhenTallLarge() {
        assertTrue(layout(320, 160).showLast)
        assertFalse(layout(320, 110).showLast)
        assertFalse(layout(160, 160).showLast)
    }

    @Test fun buttonsNeverExceedAvailableSpace() {
        val widths = listOf(40, 57, 70, 100, 109, 110, 130, 160, 200, 249, 250, 280, 320, 400, 500)
        val heights = listOf(40, 57, 70, 109, 110, 130, 160, 250, 400)
        for (w in widths) for (h in heights) {
            val l = layout(w, h)
            if (l.stacked) {
                l.buttons.forEach { assertTrue("$w x $h button too wide", buttonWidth(it) <= l.buttonAreaWidth) }
                val used = BUTTON_HEIGHT * l.buttons.size + BUTTON_GAP * maxOf(0, l.buttons.size - 1)
                assertTrue("$w x $h stack too tall", used <= l.buttonAreaHeight || l.buttons.isEmpty())
            } else {
                assertTrue("$w x $h row too wide", buttonRowWidth(l.buttons) <= l.buttonAreaWidth || l.buttons.isEmpty())
            }
        }
    }

    @Test fun narrowerWidthDropsButtons() {
        val wide = layout(400, 200).buttons.size
        val narrow = layout(260, 200).buttons.size
        assertTrue(narrow < wide)
    }

    @Test fun drinkButtonsAreSortedDistinctPositiveAndDefaulted() {
        assertEquals(listOf(250, 500), drinkButtons(listOf(500, 250, 500, 0, -5), 4))
        assertEquals(listOf(250), drinkButtons(emptyList(), 4))
        assertEquals(listOf(100, 200), drinkButtons(listOf(300, 200, 100), 2))
        assertTrue(drinkButtons(listOf(250), 0).isEmpty())
    }

    @Test fun buttonLabelsMatchAmounts() {
        assertEquals("+250", buttonLabel(250))
        assertEquals("+1000", buttonLabel(1000))
        val l = layout(320, 160, listOf(330, 500))
        assertEquals(listOf("+330", "+500"), l.buttons.map { buttonLabel(it) })
    }

    @Test fun eachButtonHasItsOwnParameters() {
        val l = layout(400, 200)
        val keys = l.buttons.map { LogDrinkAction.paramsFor(it)[LogDrinkAction.ML_KEY] }
        assertEquals(l.buttons, keys)
        assertEquals(keys.size, keys.toSet().size)
    }
}
