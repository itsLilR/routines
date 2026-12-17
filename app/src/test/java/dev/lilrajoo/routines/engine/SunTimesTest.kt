package dev.lilrajoo.routines.engine

import dev.lilrajoo.routines.engine.blocks.SunTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

class SunTimesTest {
    private val sg = ZoneId.of("Asia/Singapore")
    private val london = ZoneId.of("Europe/London")

    private fun near(expected: String, actual: ZonedDateTime?, minutes: Long = 3) {
        val e = LocalTime.parse(expected)
        val a = requireNotNull(actual).toLocalTime()
        assertTrue("expected about $expected, got $a", abs(Duration.between(e, a).toMinutes()) <= minutes)
    }

    @Test
    fun `singapore midsummer`() {
        val d = LocalDate.of(2026, 6, 21)
        near("07:00", SunTimes.event(d, 1.29, 103.85, sg, sunrise = true))
        near("19:12", SunTimes.event(d, 1.29, 103.85, sg, sunrise = false))
    }

    @Test
    fun `london midsummer and midwinter`() {
        near("04:43", SunTimes.event(LocalDate.of(2026, 6, 21), 51.5074, -0.1278, london, sunrise = true))
        near("21:21", SunTimes.event(LocalDate.of(2026, 6, 21), 51.5074, -0.1278, london, sunrise = false))
        near("08:04", SunTimes.event(LocalDate.of(2026, 12, 21), 51.5074, -0.1278, london, sunrise = true))
        near("15:53", SunTimes.event(LocalDate.of(2026, 12, 21), 51.5074, -0.1278, london, sunrise = false))
    }

    @Test
    fun `polar night has no sunrise`() =
        assertNull(SunTimes.event(LocalDate.of(2026, 12, 21), 69.65, 18.96, ZoneId.of("Europe/Oslo"), sunrise = true))

    @Test
    fun `sun trigger fires next at today's sunset with its offset, else tomorrow's`() {
        val places = mapOf(2L to (1.29 to 103.85))
        val t = TimedTrigger.from(SunTrigger.ID, mapOf("event" to "sunset", "offset" to "30 min before", "placeId" to "2"))
        assertEquals(TimedTrigger.Sun(sunrise = false, offsetMin = -30, placeId = 2), t)
        val morning = ZonedDateTime.of(2026, 6, 21, 9, 0, 0, 0, sg)
        near("18:42", t!!.nextFire(morning, places))
        val night = ZonedDateTime.of(2026, 6, 21, 22, 0, 0, 0, sg)
        assertEquals(LocalDate.of(2026, 6, 22), t.nextFire(night, places)!!.toLocalDate())
        assertNull(t.nextFire(morning, emptyMap())) // place deleted
    }

    @Test
    fun `fixed time trigger and event matching`() {
        assertEquals(TimedTrigger.Fixed(LocalTime.of(7, 30)), TimedTrigger.from("trigger.time", mapOf("time" to "07:30")))
        assertNull(TimedTrigger.from("trigger.arrive_place", mapOf("placeId" to "1")))
        val trigger = SunTrigger(mapOf("event" to "sunrise", "offset" to "on time", "placeId" to "2"))
        assertTrue(trigger.matches(Event.SunTick(sunrise = true, offsetMin = 0, placeId = 2)))
        assertFalse(trigger.matches(Event.SunTick(sunrise = false, offsetMin = 0, placeId = 2)))
        assertFalse(trigger.matches(Event.SunTick(sunrise = true, offsetMin = 15, placeId = 2)))
        assertFalse(trigger.matches(Event.TimeTick(LocalTime.of(7, 0))))
    }
}
