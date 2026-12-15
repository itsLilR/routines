package dev.lilrajoo.routines.earbuds

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class EarbudBlocksTest {
    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    private fun action(mode: String, switcher: EarbudSwitcher): Action =
        BlockRegistry().also { registerEarbudBlocks(it, switcher) }.create("action.earbuds", mapOf("mode" to mode)) as Action

    @Test fun eachChoiceSetsItsMode() = runTest {
        val seen = mutableListOf<EarbudMode>()
        val switcher = EarbudSwitcher { seen += it; EarbudResult.Done(it, null) }
        for (choice in EARBUD_CHOICES.keys) assertTrue(action(choice, switcher).run(ctx).ok)
        assertEquals(listOf(EarbudMode.NOISE_CANCELLING, EarbudMode.AMBIENT, EarbudMode.OFF), seen)
    }

    @Test fun aFailureIsReportedNotThrown() = runTest {
        val result = action("off") { EarbudResult.Failed("Bluetooth is off.") }.run(ctx)
        assertFalse(result.ok)
        assertTrue(result.message, result.message.contains("Bluetooth is off."))
    }

    @Test fun anUnknownModeIsRejectedWhenBuilt() {
        assertThrows(IllegalArgumentException::class.java) { action("loud") { EarbudResult.Failed("x") } }
    }

    @Test fun onlySonyNamesAreRecognised() {
        for (n in listOf("WF-1000XM6", "WH-1000XM5", "LinkBuds S", "wf-1000xm4")) assertTrue(n, SonyEarbuds.looksLikeSony(n))
        for (n in listOf("OPPO Enco X", "AirPods Pro", "JBL Tune", null)) assertFalse("$n", SonyEarbuds.looksLikeSony(n))
    }
}
