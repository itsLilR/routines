package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class WaterWidgetLogicTest {
    @Test fun bottleLevelRoundsToTenths() {
        assertEquals(0, bottleLevel(0f))
        assertEquals(5, bottleLevel(0.48f))
        assertEquals(0, bottleLevel(0.04f))
        assertEquals(10, bottleLevel(1.2f))
        assertEquals(0, bottleLevel(-0.3f))
        assertEquals(10, bottleLevel(1f))
    }

    @Test fun sizeBucketFollowsBreakpoints() {
        assertEquals(Bucket.SMALL, sizeBucket(DpSize(57.dp, 57.dp)))
        assertEquals(Bucket.SMALL, sizeBucket(DpSize(129.dp, 200.dp)))
        assertEquals(Bucket.SMALL, sizeBucket(DpSize(300.dp, 129.dp)))
        assertEquals(Bucket.MEDIUM, sizeBucket(DpSize(130.dp, 130.dp)))
        assertEquals(Bucket.MEDIUM, sizeBucket(DpSize(249.dp, 130.dp)))
        assertEquals(Bucket.LARGE, sizeBucket(DpSize(250.dp, 130.dp)))
        assertEquals(Bucket.LARGE, sizeBucket(DpSize(400.dp, 300.dp)))
    }

    @Test fun lastDrinkLabel() {
        assertEquals("no drinks yet", lastDrinkLabel(null))
        val zone = java.time.ZoneId.of("UTC")
        val millis = java.time.ZonedDateTime.of(2026, 12, 13, 10, 42, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("last 10:42", lastDrinkLabel(millis, zone))
    }
}
