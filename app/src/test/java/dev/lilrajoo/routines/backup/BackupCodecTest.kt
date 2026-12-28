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
        pureBlack = true,
    )

    @Test
    fun `round trip keeps everything`() {
        val decoded = BackupCodec.decode(BackupCodec.encode(sample))
        assertTrue(decoded.isSuccess)
        assertEquals(sample, decoded.getOrThrow())
    }

    @Test
    fun `the file does not show places or automations`() {
        val file = BackupCodec.encode(sample)
        for (text in listOf("Home", "12.5", "trigger.time", "3000")) assertFalse(text, file.contains(text))
        assertTrue("same data, different file each time", file != BackupCodec.encode(sample))
    }

    @Test
    fun `plain backups from older versions still restore and can be converted`() {
        val plain = BackupCodec.toJson(sample)
        assertEquals(sample, BackupCodec.decode(plain).getOrThrow())
        val converted = BackupCodec.encryptPlain(plain)!!
        assertTrue(BackupCrypto.isEncrypted(converted))
        assertEquals(sample, BackupCodec.decode(converted).getOrThrow())
        assertEquals(null, BackupCodec.encryptPlain(converted))
        assertEquals("other files are left alone", null, BackupCodec.encryptPlain("{\"foo\":1}"))
    }

    @Test
    fun `an edited or cut encrypted file is reported as damaged`() {
        val file = BackupCodec.encode(sample)
        val data = file.substringAfter("\"data\":\"").substringBefore('"')
        val edited = (if (data[40] == 'A') "B" else "A").let { data.replaceRange(40, 41, it) }
        for (bad in listOf(edited, data.take(80), "", "!!")) {
            assertEquals(BackupCodec.DAMAGED, BackupCodec.decode(file.replace(data, bad)).exceptionOrNull()!!.message)
        }
        assertEquals(BackupCodec.NEWER, BackupCodec.decode(file.replace("\"version\":1", "\"version\":2")).exceptionOrNull()!!.message)
    }

    /** Made once with the built-in key: fails if the key or format ever changes, which would strand real backups. */
    @Test
    fun `a file made by v2_2_0 still opens`() =
        assertEquals("hello", BackupCrypto.decrypt("""{"format":"routines-encrypted-backup","version":1,"data":"ok8c0N4YwcFYHEXsGAsr2zgXQJxoMUeYV1qOEmRsoagR"}""").getOrThrow())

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
        assertEquals(setOf("formatVersion", "rules", "modes", "places", "areas", "water", "theme", "palette", "pureBlack"), names)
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
        val old = BackupCodec.toJson(sample).lines().filterNot { it.contains("\"palette\"") }.joinToString("\n")
        val decoded = BackupCodec.decode(old)
        assertTrue(decoded.exceptionOrNull()?.message, decoded.isSuccess)
        assertEquals("default", decoded.getOrThrow().palette)
    }

    @Test
    fun `file from before reminder timing and streak state loads with defaults`() {
        val full = kotlinx.serialization.json.Json.parseToJsonElement(BackupCodec.toJson(sample)).jsonObject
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
