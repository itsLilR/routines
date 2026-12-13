package dev.lilrajoo.routines.ui.water

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayMaxTest {
    @Test fun belowGoalUsesGoal() = assertEquals(2500, displayMaxMl(1000, 2500))
    @Test fun pastGoalUsesNextLitre() = assertEquals(3000, displayMaxMl(2600, 2500))
    @Test fun atGoalMovesToNextLitre() = assertEquals(3000, displayMaxMl(2500, 2500))
    @Test fun exactLitreMovesUp() = assertEquals(4000, displayMaxMl(3000, 2500))
}
