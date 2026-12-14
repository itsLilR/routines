package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.notifications.AlertNotifier
import dev.lilrajoo.routines.tailscale.TailscaleController
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TailscaleActionTest {

    private class FakeController(
        val installed: Boolean = true,
        val throwOnSet: Boolean = false,
    ) : TailscaleController {
        val calls = mutableListOf<Boolean>()
        override fun isInstalled() = installed
        override fun setConnected(on: Boolean) {
            if (throwOnSet) throw SecurityException("boom")
            calls += on
        }
    }

    private class FakeNotifier : AlertNotifier {
        val failures = mutableListOf<Boolean>()
        val plain = mutableListOf<Pair<String, String>>()
        override fun notify(title: String, text: String) { plain += title to text }
        override fun tailscaleFailed(installed: Boolean) { failures += installed }
    }

    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    private fun action(state: String, c: FakeController, n: FakeNotifier): Action {
        val registry = BlockRegistry().also { registerTailscaleBlocks(it, c, n) }
        return registry.create("action.tailscale", mapOf("state" to state)) as Action
    }

    @Test
    fun `state on calls setConnected true and returns ok`() = runTest {
        val c = FakeController(); val n = FakeNotifier()
        val result = action("on", c, n).run(ctx)
        assertTrue(result.ok)
        assertEquals(listOf(true), c.calls)
        assertTrue(n.failures.isEmpty())
    }

    @Test
    fun `state off calls setConnected false`() = runTest {
        val c = FakeController(); val n = FakeNotifier()
        assertTrue(action("off", c, n).run(ctx).ok)
        assertEquals(listOf(false), c.calls)
    }

    @Test
    fun `not installed fails without calling setConnected and notifies`() = runTest {
        val c = FakeController(installed = false); val n = FakeNotifier()
        val result = action("on", c, n).run(ctx)
        assertFalse(result.ok)
        assertEquals("Tailscale not installed", result.message)
        assertTrue(c.calls.isEmpty())
        assertEquals(listOf(false), n.failures)
    }

    @Test
    fun `controller throwing returns not ok and notifies`() = runTest {
        val c = FakeController(throwOnSet = true); val n = FakeNotifier()
        val result = action("on", c, n).run(ctx)
        assertFalse(result.ok)
        assertEquals(listOf(true), n.failures)
    }

    @Test
    fun `notify action posts title and text through notifier`() = runTest {
        val n = FakeNotifier()
        val registry = BlockRegistry().also { registerNotifyBlock(it, n) }
        val a = registry.create("action.notify", mapOf("title" to "Hi", "text" to "There")) as Action
        assertTrue(a.run(ctx).ok)
        assertEquals(listOf("Hi" to "There"), n.plain)
    }

    @Test
    fun `missing state returns ok false and does not touch controller`() = runTest {
        val c = FakeController(); val n = FakeNotifier()
        val registry = BlockRegistry().also { registerTailscaleBlocks(it, c, n) }
        val result = (registry.create("action.tailscale", emptyMap()) as Action).run(ctx)
        assertFalse(result.ok)
        assertTrue(c.calls.isEmpty())
        assertTrue(n.failures.isEmpty())
    }

    @Test
    fun `invalid state returns ok false and does not touch controller`() = runTest {
        val c = FakeController(); val n = FakeNotifier()
        val result = action("maybe", c, n).run(ctx)
        assertFalse(result.ok)
        assertEquals("Invalid Tailscale state: maybe", result.message)
        assertTrue(c.calls.isEmpty())
        assertTrue(n.failures.isEmpty())
    }

    @Test
    fun `notify action returns not ok when notifier throws SecurityException`() = runTest {
        val n = object : AlertNotifier {
            override fun notify(title: String, text: String) { throw SecurityException("denied") }
            override fun tailscaleFailed(installed: Boolean) {}
        }
        val registry = BlockRegistry().also { registerNotifyBlock(it, n) }
        assertFalse((registry.create("action.notify", emptyMap()) as Action).run(ctx).ok)
    }

    @Test
    fun `toggle flips based on the reported VPN state`() = runTest {
        val n = FakeNotifier()
        for ((connected, expected) in listOf(true to false, false to true, null to true)) {
            val calls = mutableListOf<Boolean>()
            val c = object : TailscaleController {
                override fun isInstalled() = true
                override fun setConnected(on: Boolean) { calls += on }
                override fun isConnected() = connected
            }
            assertTrue(TailscaleAction(mapOf("state" to "toggle"), c, n).run(ctx).ok)
            assertEquals(listOf(expected), calls)
        }
    }
}
