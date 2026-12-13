package dev.lilrajoo.routines.ui.water

import org.junit.Assert.assertEquals
import org.junit.Test

class WaterProgressTest {
    @Test fun fractionIsTotalOverGoal() = assertEquals(0.48f, fillFraction(1200, 2500), 0f)
    @Test fun fractionClampsAtOne() = assertEquals(1f, fillFraction(3000, 2500), 0f)
    @Test fun fractionWithZeroGoalIsZero() = assertEquals(0f, fillFraction(0, 0), 0f)

    @Test fun litresTwoDecimals() = assertEquals("1.25 L", formatLitres(1250))
    @Test fun litresDropsTrailingZero() = assertEquals("1.2 L", formatLitres(1200))
    @Test fun litresZero() = assertEquals("0 L", formatLitres(0))
    @Test fun litresGoal() = assertEquals("2.5 L", formatLitres(2500))
}

class WaterInputTest {
    @Test fun goalAcceptsRange() {
        assertEquals(500, parseGoal("500"))
        assertEquals(6000, parseGoal(" 6000 "))
    }

    @Test fun goalRejectsOutOfRangeAndGarbage() {
        assertEquals(null, parseGoal("499"))
        assertEquals(null, parseGoal("6001"))
        assertEquals(null, parseGoal("2.5"))
        assertEquals(null, parseGoal(""))
    }

    @Test fun quickAmountIsInsertedSorted() =
        assertEquals(listOf(100, 250, 500), addQuickAmount(listOf(250, 500), "100"))

    @Test fun quickAmountRejectsDuplicateRangeAndFullList() {
        assertEquals(null, addQuickAmount(listOf(250), "250"))
        assertEquals(null, addQuickAmount(listOf(250), "49"))
        assertEquals(null, addQuickAmount(listOf(250), "2001"))
        assertEquals(null, addQuickAmount(listOf(100, 200, 300, 400, 500, 600), "700"))
    }

    @Test fun windowEndMustBeAfterStart() {
        assertEquals(true, isValidWindow(9, 22))
        assertEquals(false, isValidWindow(9, 9))
        assertEquals(false, isValidWindow(22, 9))
    }
}
