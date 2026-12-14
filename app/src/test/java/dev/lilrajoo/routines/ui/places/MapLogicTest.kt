package dev.lilrajoo.routines.ui.places

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLogicTest {

    @Test
    fun recentresOnFirstPin() {
        assertTrue(shouldRecentre(null, PinKey(0, 1.0, 2.0)))
    }

    @Test
    fun noRecentreWhenPinUnchanged() {
        assertFalse(shouldRecentre(PinKey(0, 1.0, 2.0), PinKey(0, 1.0, 2.0)))
    }

    @Test
    fun recentresWhenSelectionOrPinMoves() {
        assertTrue(shouldRecentre(PinKey(0, 1.0, 2.0), PinKey(1, 1.0, 2.0)))
        assertTrue(shouldRecentre(PinKey(0, 1.0, 2.0), PinKey(0, 1.5, 2.0)))
    }

    @Test
    fun noRecentreWithoutPin() {
        assertFalse(shouldRecentre(PinKey(0, 1.0, 2.0), null))
    }

    @Test
    fun initialCentrePrefersArea() {
        val c = initialCentre(LatLng(1.0, 2.0), LatLng(3.0, 4.0))
        assertEquals(LatLng(1.0, 2.0), c.point)
        assertEquals(AREA_ZOOM, c.zoom, 0.0)
    }

    @Test
    fun initialCentreFallsBackToLastKnown() {
        val c = initialCentre(null, LatLng(3.0, 4.0))
        assertEquals(LatLng(3.0, 4.0), c.point)
        assertEquals(AREA_ZOOM, c.zoom, 0.0)
    }

    @Test
    fun initialCentreFallsBackToWorld() {
        val c = initialCentre(null, null)
        assertEquals(WORLD_ZOOM, c.zoom, 0.0)
    }

    @Test
    fun circlePointsAreAtRadius() {
        val centre = LatLng(51.5, -0.12)
        val pts = circlePoints(centre, 200.0, 36)
        assertEquals(37, pts.size) // closed ring
        assertEquals(pts.first(), pts.last())
        for (p in pts) assertEquals(200.0, distanceM(centre, p), 1.0)
    }

    @Test
    fun clampLatitudeWithinMercator() {
        assertEquals(MAX_LAT, clampLat(89.9), 0.0)
        assertEquals(-MAX_LAT, clampLat(-89.9), 0.0)
        assertEquals(10.0, clampLat(10.0), 0.0)
    }
}
