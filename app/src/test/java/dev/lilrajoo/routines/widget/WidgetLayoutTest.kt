package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutTest {
    private val quick = listOf(250, 500, 750, 1000)

    private fun layout(w: Int, h: Int, amounts: List<Int> = quick, fontScale: Float = 1f) =
        widgetLayout(DpSize(w.dp, h.dp), amounts, fontScale)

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
        assertEquals(Bucket.MEDIUM, layout(160, 160).bucket)
    }

    @Test fun largeShowsUpToFourThatFit() {
        assertEquals(listOf(250, 500, 750, 1000), layout(400, 200).buttons)
        assertTrue(layout(320, 160).buttons.size in 3..4)
    }

    @Test fun lastLabelOnlyWhenTallLarge() {
        assertTrue(layout(320, 160).showLast)
        assertFalse(layout(320, 110).showLast)
        assertFalse(layout(160, 160).showLast)
    }

    @Test fun buttonsNeverExceedAvailableSpace() {
        val widths = listOf(40, 57, 70, 100, 109, 110, 130, 160, 200, 249, 250, 280, 320, 400, 500)
        val heights = listOf(40, 57, 70, 109, 110, 130, 160, 250, 400)
        for (scale in listOf(1.0f, 1.3f, 2.0f)) for (w in widths) for (h in heights) {
            val l = layout(w, h, fontScale = scale)
            val tag = "$w x $h @$scale"
            if (l.bucket == Bucket.MEDIUM) {
                l.buttons.forEach { assertTrue("$tag too wide", buttonWidth(it, scale, l.compact) <= l.buttonAreaWidth) }
            } else if (l.buttons.isNotEmpty()) {
                assertTrue("$tag row too wide", buttonRowWidth(l.buttons, scale, l.compact) <= l.buttonAreaWidth)
            }
        }
    }

    @Test fun rowBudgetCoversEveryGapAndSibling() {
        for (scale in listOf(1.0f, 1.3f, 2.0f)) for (w in listOf(160, 190, 250, 320, 400)) {
            val small = layout(w, 70, fontScale = scale)
            if (small.buttons.isNotEmpty()) {
                // padding both sides + bottle + two 8dp gaps + 52dp text + the buttons
                val total = small.padding * 2 + small.bottleWidth + 16.dp + 52.dp * scale + buttonRowWidth(small.buttons, scale, small.compact)
                assertTrue("small $w @$scale overflows", total <= w.dp)
            }
            val large = layout(w.coerceAtLeast(250), 160, fontScale = scale)
            if (large.buttons.isNotEmpty()) {
                val total = large.padding * 2 + large.bottleWidth + 12.dp + buttonRowWidth(large.buttons, scale)
                assertTrue("large $w @$scale overflows", total <= w.coerceAtLeast(250).dp)
            }
        }
    }

    @Test fun rowWidthHasGapsOnlyBetweenButtons() {
        assertEquals(buttonWidth(250), buttonRowWidth(listOf(250)))
        assertEquals(buttonWidth(250) + buttonWidth(500) + BUTTON_GAP, buttonRowWidth(listOf(250, 500)))
    }

    @Test fun mediumAlwaysKeepsAtLeastOneButton() {
        for (scale in listOf(1.0f, 1.3f, 2.0f)) for (w in 110..249 step 10) for (h in 110..300 step 20) {
            val l = layout(w, h, fontScale = scale)
            if (l.bucket == Bucket.MEDIUM) {
                assertTrue("$w x $h @$scale", l.buttons.isNotEmpty())
                assertTrue("$w x $h @$scale", buttonWidth(l.buttons[0], scale, l.compact) <= l.buttonAreaWidth)
            } else {
                // Fallback keeps a log control: the whole widget taps to +250.
                assertEquals("$w x $h @$scale", Bucket.TINY, l.bucket)
                assertEquals(250, l.tapAmount)
            }
        }
    }

    @Test fun contentHeightAlwaysFitsMediumAndSmall() {
        for (scale in listOf(1.0f, 1.3f, 2.0f)) for (w in 110..400 step 10) for (h in 40..400 step 10) {
            val l = layout(w, h, fontScale = scale)
            if (l.bucket == Bucket.MEDIUM || l.bucket == Bucket.SMALL) {
                assertTrue("$w x $h @$scale ${l.contentHeight}", l.contentHeight <= h.dp - l.padding * 2)
            }
        }
    }

    @Test fun mediumDegradesGoalThenCompactThenTiny() {
        val full = layout(160, 160)
        assertTrue(full.showGoal && !full.compact)
        val tight = layout(160, 130, fontScale = 2f)
        assertEquals(Bucket.MEDIUM, tight.bucket)
        assertFalse(tight.showGoal)
        assertEquals(1, tight.buttons.size)
        val shortest = layout(160, 110, fontScale = 2f)
        assertEquals(Bucket.TINY, shortest.bucket)
        assertEquals(250, shortest.tapAmount)
    }

    @Test fun smallDegradesGoalThenCompact() {
        assertTrue(layout(160, 60).showGoal)
        val noGoal = layout(160, 48)
        assertEquals(Bucket.SMALL, noGoal.bucket)
        assertFalse(noGoal.showGoal)
        assertFalse(noGoal.compact)
        val compact = layout(160, 44)
        assertEquals(Bucket.SMALL, compact.bucket)
        assertTrue(compact.compact)
        assertEquals(listOf(250), compact.buttons)
    }

    @Test fun fontScaleWidensAndHeightensButtons() {
        assertTrue(buttonWidth(250, 2f) > buttonWidth(250, 1f))
        assertTrue(buttonHeight(2f) > buttonHeight(1f))
        assertEquals(30.dp, buttonHeight(1f))
        assertEquals(buttonWidth(250, 2f), buttonWidth(250, 5f))
    }

    @Test fun biggerFontDropsButtonsInsteadOfOverflowing() {
        assertTrue(layout(320, 160, fontScale = 2f).buttons.size < layout(320, 160).buttons.size)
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
