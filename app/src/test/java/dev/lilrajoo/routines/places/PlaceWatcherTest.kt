package dev.lilrajoo.routines.places

import dev.lilrajoo.routines.data.AreaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceWatcherTest {
    private val home = AreaEntity(id = 10, placeId = 1, lat = 1.3000, lng = 103.8000, radiusM = 150f)
    private val work = AreaEntity(id = 20, placeId = 2, lat = 1.3500, lng = 103.8500, radiusM = 150f)
    private val areas = listOf(home, work)

    /** About [m] metres north of home. */
    private fun fix(m: Double, accuracy: Float = 20f) = Fix(1.3000 + m / 111_195.0, 103.8000, accuracy)

    @Test
    fun `distance is right to within a metre`() =
        assertEquals(1111.95, metresBetween(1.30, 103.8, 1.31, 103.8), 1.0)

    @Test
    fun `inside, outside and too close to say`() {
        assertEquals(true, isInside(fix(100.0), home.lat, home.lng, 150f))
        assertEquals(false, isInside(fix(400.0), home.lat, home.lng, 150f))
        assertEquals(null, isInside(fix(180.0), home.lat, home.lng, 150f))
        assertEquals(null, isInside(fix(50.0, accuracy = 900f), home.lat, home.lng, 150f))
        assertEquals(null, isInside(fix(800.0, accuracy = 900f), home.lat, home.lng, 150f))
    }

    @Test
    fun `at home but not recorded is a missed arrival`() =
        assertEquals(listOf(AreaCorrection(1, 10, true)), areaCorrections(fix(20.0), areas, emptyMap()))

    @Test
    fun `leaving one place comes before arriving at the next`() = assertEquals(
        listOf(AreaCorrection(2, 20, false), AreaCorrection(1, 10, true)),
        areaCorrections(fix(20.0), areas, mapOf(2L to setOf(20L))),
    )

    @Test
    fun `nothing to correct when the record is right or the fix is too rough`() {
        assertTrue(areaCorrections(fix(20.0), areas, mapOf(1L to setOf(10L))).isEmpty())
        assertTrue(areaCorrections(fix(20.0, accuracy = 20_000f), areas, emptyMap()).isEmpty())
    }

    @Test
    fun `only place blocks need the check`() {
        assertTrue(usesPlaceBlock("""[{"id":"trigger.arrive_place","config":{"placeId":"1"}}]"""))
        assertFalse(usesPlaceBlock("""[{"id":"trigger.time","config":{}}]"""))
    }
}
