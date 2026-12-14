package dev.lilrajoo.routines.backup

import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.data.RuleEntity
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        ),
        theme = "dark",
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
        assertEquals(setOf("formatVersion", "rules", "modes", "places", "areas", "water", "theme"), names)
    }
}
