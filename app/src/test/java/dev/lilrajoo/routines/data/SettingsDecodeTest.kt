package dev.lilrajoo.routines.data

import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsDecodeTest {
    private val default = LocalTime.of(9, 0)

    @Test
    fun `quick amounts missing or corrupt fall back to default`() {
        assertEquals(listOf(250, 500), decodeQuickAmounts(null))
        assertEquals(listOf(250, 500), decodeQuickAmounts("{not json"))
        assertEquals(listOf(100, 300), decodeQuickAmounts("[100,300]"))
    }

    @Test
    fun `inside areas missing or corrupt fall back to empty`() {
        assertEquals(emptyMap<Long, Set<Long>>(), decodeInsideAreas(null))
        assertEquals(emptyMap<Long, Set<Long>>(), decodeInsideAreas("garbage"))
        assertEquals(mapOf(1L to setOf(2L, 3L)), decodeInsideAreas("""{"1":[2,3]}"""))
    }

    @Test
    fun `place ids keep only valid entries`() {
        assertEquals(emptySet<Long>(), decodePlaceIds(null))
        assertEquals(setOf(1L, 5L), decodePlaceIds(setOf("1", "x", "5", "")))
    }

    @Test
    fun `minutes out of range or missing fall back to default`() {
        assertEquals(default, minutesToTime(null, default))
        assertEquals(default, minutesToTime(-1, default))
        assertEquals(default, minutesToTime(1440, default))
        assertEquals(LocalTime.of(23, 59), minutesToTime(1439, default))
        assertEquals(LocalTime.of(0, 0), minutesToTime(0, default))
    }
}
