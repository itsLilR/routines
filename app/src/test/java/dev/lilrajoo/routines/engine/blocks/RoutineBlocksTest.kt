package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutineBlocksTest {
    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    private class FakeModes : ModeSwitcher {
        val calls = mutableListOf<String>()
        override suspend fun start(modeId: Long) { calls += "start $modeId" }
        override suspend fun stop() { calls += "stop" }
    }

    private fun registry(
        water: MutableList<Int> = mutableListOf(),
        modes: ModeSwitcher = FakeModes(),
        macros: () -> MacroRunner = { MacroRunner { _, _ -> true } },
    ) = BlockRegistry().also {
        registerRoutineBlocks(it, { ml -> water += ml }, { modes }, macros)
        registerAppBlocks(it)
    }

    private fun BlockRegistry.action(id: String, vararg cfg: Pair<String, String>) = create(id, mapOf(*cfg)) as Action

    @Test
    fun `wait delays by its seconds`() = runTest {
        val a = registry().action("action.wait", "seconds" to "90")
        val r = a.run(ctx)
        assertTrue(r.ok)
        assertEquals(90_000L, currentTime)
    }

    @Test
    fun `wait rejects out of range seconds`() {
        for (v in listOf("0", "3601", "x")) {
            assertTrue(runCatching { registry().action("action.wait", "seconds" to v) }.isFailure)
        }
    }

    @Test
    fun `open link rejects non http schemes at creation`() {
        assertTrue(runCatching { registry().action("action.open_link", "url" to "ftp://x") }.isFailure)
        assertTrue(runCatching { registry().action("action.open_link", "url" to "https://example.com") }.isSuccess)
    }

    @Test
    fun `log water calls the repository with the amount`() = runTest {
        val water = mutableListOf<Int>()
        val r = registry(water).action("action.log_water", "ml" to "250").run(ctx)
        assertTrue(r.ok)
        assertEquals(listOf(250), water)
        assertTrue(runCatching { registry().action("action.log_water", "ml" to "10") }.isFailure)
    }

    @Test
    fun `mode action starts and ends`() = runTest {
        val modes = FakeModes()
        val reg = registry(modes = modes)
        assertTrue(reg.action("action.mode", "state" to "start", "mode" to "7").run(ctx).ok)
        assertTrue(reg.action("action.mode", "state" to "end").run(ctx).ok)
        assertEquals(listOf("start 7", "stop"), modes.calls)
    }

    @Test
    fun `macro chain deeper than the limit fails with a message`() = runTest {
        lateinit var reg: BlockRegistry
        var runs = 0
        // Macro n calls macro n+1, forever; distinct ids so only the depth limit can stop it.
        val runner = MacroRunner { id, c ->
            runs++
            reg.action("action.run_macro", "macro" to (id + 1).toString()).run(c).ok
        }
        reg = registry(macros = { runner })
        val r = reg.action("action.run_macro", "macro" to "1").run(ctx)
        assertFalse(r.ok)
        assertEquals(MAX_MACRO_DEPTH, runs)
    }

    @Test
    fun `macro calling itself is refused`() = runTest {
        lateinit var reg: BlockRegistry
        val runner = MacroRunner { id, c -> reg.action("action.run_macro", "macro" to id.toString()).run(c).ok }
        reg = registry(macros = { runner })
        val messages = mutableListOf<String>()
        val inner = MacroRunner { id, c ->
            val r = reg.action("action.run_macro", "macro" to id.toString()).run(c)
            messages += r.message
            r.ok
        }
        reg = registry(macros = { inner })
        assertFalse(reg.action("action.run_macro", "macro" to "3").run(ctx).ok)
        assertEquals(listOf("Macro calls itself"), messages)
    }

    @Test
    fun `app actions without an android context fail cleanly`() = runTest {
        val r = registry().action("action.open_app", "app" to "com.x").run(ctx)
        assertFalse(r.ok)
    }
}
