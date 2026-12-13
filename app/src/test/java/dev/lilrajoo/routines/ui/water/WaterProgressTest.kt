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
