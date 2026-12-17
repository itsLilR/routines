package dev.lilrajoo.routines.backup

import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.data.RuleEntity
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class BackupCodecTest {
    private val sample = BackupFile(
        rules = listOf(
            RuleEntity(
                id = 7, name = "Home wifi", enabled = true, kind = "AUTOMATION", category = "Home",
                triggersJson = "[{\"id\":\"trigger.time\",\"config\":{\"at\":\"07:00\"}}]",
                conditionsJson = "[]", actionsJson = "[]", color = 123, icon = "bolt",
                lastRunMillis = 5L, lastRunOk = false,
            ),
        ),
        modes = listOf(ModeEntity(3, "Sleep", 9, "bedtime", "[]", "[]", "[]", 0)),
        places = listOf(PlaceEntity(2, "Home")),
        areas = listOf(AreaEntity(4, 2, 12.5, -3.25, 150f)),
        water = WaterBackup(
            goalMl = 3000, quickAmountsMl = listOf(200, 400), windowStartMin = 480, windowEndMin = 1260,
            placeIds = listOf(2L), liveCard = true,
            reminderMinGapMin = 60, reminderExtraMin = 10, goalHistory = "0:2000,20000:3000", streakRestores = "20001:20002",
        ),
        theme = "dark",
        palette = "routines",
    )

    @Test
    fun `round trip keeps everything`() {
        val decoded = BackupCodec.decode(BackupCodec.encode(sample))
        assertTrue(decoded.isSuccess)
        assertEquals(sample, decoded.getOrThrow())
    }

    @Test
    fun `newer format is refused`() {
        val result = BackupCodec.decode("{\"formatVersion\":2,\"rules\":[]}")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("newer version"))
    }

    @Test
    fun `garbage is not a backup`() {
        for (text in listOf("hello", "", "{\"foo\":1}", "[1,2]")) {
            val result = BackupCodec.decode(text)
            assertTrue(text, result.isFailure)
            assertEquals("Not a Routines backup", result.exceptionOrNull()!!.message)
        }
    }

    @Test
    fun `water history and log are not part of the file`() {
        val names = BackupFile.serializer().descriptor.elementNames.toSet()
        assertFalse("drinks" in names || "water history" in names)
        assertFalse(names.any { it.contains("drink", true) || it.contains("log", true) || it.contains("active", true) })
        assertEquals(setOf("formatVersion", "rules", "modes", "places", "areas", "water", "theme", "palette"), names)
    }

    @Test
    fun `format version below one is not a backup`() {
        for (v in listOf(0, -1)) {
            val result = BackupCodec.decode("{\"formatVersion\":$v,\"rules\":[]}")
            assertEquals("Not a Routines backup", result.exceptionOrNull()!!.message)
        }
    }

    @Test
    fun `invalid water or theme is refused`() {
        assertTrue(BackupCodec.validate(sample) == null)
        val bad = listOf(
            sample.copy(water = sample.water.copy(windowStartMin = 1300)),
            sample.copy(water = sample.water.copy(windowStartMin = 2000)),
            sample.copy(water = sample.water.copy(goalMl = 0)),
            sample.copy(water = sample.water.copy(quickAmountsMl = emptyList())),
            sample.copy(theme = "purple"),
            sample.copy(palette = "neon"),
        )
        for (f in bad) {
            assertTrue(BackupCodec.validate(f) != null)
            val result = BackupCodec.decode(BackupCodec.encode(f))
            assertTrue(result.exceptionOrNull()!!.message!!.startsWith("Backup is invalid"))
        }
    }

    @Test
    fun `old backup without palette loads with the default theme`() {
        val old = BackupCodec.encode(sample).lines().filterNot { it.contains("\"palette\"") }.joinToString("\n")
            .replace("\"theme\": \"dark\",", "\"theme\": \"dark\"")
        val decoded = BackupCodec.decode(old)
        assertTrue(decoded.exceptionOrNull()?.message, decoded.isSuccess)
        assertEquals("default", decoded.getOrThrow().palette)
    }

    @Test
    fun `file from before reminder timing and streak state loads with defaults`() {
        val full = kotlinx.serialization.json.Json.parseToJsonElement(BackupCodec.encode(sample)).jsonObject
        val water = kotlinx.serialization.json.JsonObject(full.getValue("water").jsonObject.filterKeys { it !in setOf("reminderMinGapMin", "reminderExtraMin", "goalHistory", "streakRestores") })
        val old = kotlinx.serialization.json.JsonObject(full + ("water" to water)).toString()
        assertFalse(old.contains("reminderMinGapMin"))
        val w = BackupCodec.decode(old).getOrThrow().water
        assertEquals(45, w.reminderMinGapMin)
        assertEquals(30, w.reminderExtraMin)
        assertEquals("", w.goalHistory)
        assertEquals("", w.streakRestores)
    }

    @Test
    fun `reminder timing out of range is refused`() {
        assertEquals("reminder timing is out of range", BackupCodec.validate(sample.copy(water = sample.water.copy(reminderMinGapMin = 5))))
        assertEquals("reminder timing is out of range", BackupCodec.validate(sample.copy(water = sample.water.copy(reminderExtraMin = 500))))
    }
}
