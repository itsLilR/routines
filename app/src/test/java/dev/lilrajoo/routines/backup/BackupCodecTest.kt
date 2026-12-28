package dev.lilrajoo.routines.backup

import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.ui.backup.passwordProblem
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
        val decoded = BackupCodec.decode(BackupCodec.encode(sample, null))
        assertTrue(decoded.isSuccess)
        assertEquals(sample, decoded.getOrThrow())
    }

    @Test
    fun `the file does not show places or automations`() {
        val file = BackupCodec.encode(sample, null)
        for (text in listOf("Home", "12.5", "trigger.time", "3000")) assertFalse(text, file.contains(text))
        assertTrue("same data, different file each time", file != BackupCodec.encode(sample, null))
    }

    @Test
    fun `plain backups from older versions still restore and can be converted`() {
        val plain = BackupCodec.toJson(sample)
        assertEquals(sample, BackupCodec.decode(plain).getOrThrow())
        val converted = BackupCodec.reprotect(plain, null) { null }!!
        assertTrue(BackupCrypto.isEncryptedWith(converted, null))
        assertEquals(sample, BackupCodec.decode(converted).getOrThrow())
        assertEquals(null, BackupCodec.reprotect(converted, null) { null })
        assertEquals("other files are left alone", null, BackupCodec.reprotect("{\"foo\":1}", null) { null })
    }

    @Test
    fun `an edited or cut encrypted file is reported as damaged`() {
        val file = BackupCodec.encode(sample, null)
        val data = file.substringAfter("\"data\":\"").substringBefore('"')
        val edited = (if (data[40] == 'A') "B" else "A").let { data.replaceRange(40, 41, it) }
        for (bad in listOf(edited, data.take(80), "", "!!")) {
            assertEquals(BackupCodec.DAMAGED, BackupCodec.decode(file.replace(data, bad)).exceptionOrNull()!!.message)
        }
        assertEquals(BackupCodec.NEWER, BackupCodec.decode(file.replace("\"version\":1", "\"version\":3")).exceptionOrNull()!!.message)
    }

    /** Made once with the built-in key: fails if the key or format ever changes, which would strand real backups. */
    @Test
    fun `a file made by v2_2_0 still opens`() =
        assertEquals("hello", BackupCrypto.decrypt("""{"format":"routines-encrypted-backup","version":1,"data":"ok8c0N4YwcFYHEXsGAsr2zgXQJxoMUeYV1qOEmRsoagR"}""") { null }.getOrThrow())

    @Test
    fun `a password backup opens only with its password`() {
        val file = BackupCodec.encode(sample, BackupCrypto.newKey("correct horse"))
        assertTrue(BackupCodec.decode(file).exceptionOrNull() is PasswordNeededException)
        assertEquals(sample, BackupCodec.decodeWithPassword(file, "correct horse").getOrThrow().file)
        assertEquals(BackupCodec.WRONG_PASSWORD, BackupCodec.decodeWithPassword(file, "Correct horse").exceptionOrNull()!!.message)
    }

    @Test
    fun `the key from a typed password can write files that password opens`() {
        val first = BackupCodec.encode(sample, BackupCrypto.newKey("correct horse"))
        val key = BackupCodec.decodeWithPassword(first, "correct horse").getOrThrow().key!!
        val next = BackupCodec.encode(sample.copy(theme = "light"), key)
        assertEquals("light", BackupCodec.decodeWithPassword(next, "correct horse").getOrThrow().file.theme)
        assertEquals(sample, BackupCodec.decode(first) { salt -> key.secret.takeIf { salt == key.salt } }.getOrThrow())
    }

    @Test
    fun `older protection is replaced by the password, contents unchanged`() {
        val old = BackupCrypto.newKey("old password")
        val new = BackupCrypto.newKey("new password")
        val saved = { salt: String -> listOf(old, new).find { it.salt == salt }?.secret }
        for (raw in listOf(BackupCodec.toJson(sample), BackupCodec.encode(sample, null), BackupCodec.encode(sample, old))) {
            val converted = BackupCodec.reprotect(raw, new, saved)!!
            assertEquals(sample, BackupCodec.decodeWithPassword(converted, "new password").getOrThrow().file)
            assertEquals("already done", null, BackupCodec.reprotect(converted, new, saved))
        }
        val unknown = BackupCodec.encode(sample, BackupCrypto.newKey("someone else"))
        assertEquals("a file we can't open is left alone", null, BackupCodec.reprotect(unknown, new, saved))
    }

    @Test
    fun `a tampered iteration count is refused instead of freezing the app`() {
        val file = BackupCodec.encode(sample, BackupCrypto.newKey("correct horse")).replace("600000", "2000000000")
        assertEquals(BackupCodec.DAMAGED, BackupCodec.decodeWithPassword(file, "correct horse").exceptionOrNull()!!.message)
    }

    @Test
    fun `new passwords are checked`() {
        assertEquals("Use at least 8 characters", passwordProblem("short", "short"))
        assertEquals("The two passwords don't match", passwordProblem("long enough", "long enougH"))
        assertEquals(null, passwordProblem("long enough", "long enough"))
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
            val result = BackupCodec.decode(BackupCodec.encode(f, null))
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
