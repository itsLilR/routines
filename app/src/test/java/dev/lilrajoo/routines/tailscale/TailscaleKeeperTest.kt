package dev.lilrajoo.routines.tailscale

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Rule
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.engine.Trigger
import dev.lilrajoo.routines.engine.blocks.ArrivePlaceTrigger
import dev.lilrajoo.routines.engine.blocks.LeavePlaceTrigger
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TailscaleKeeperTest {
    /** A VPN that ignores the first [deaf] switches, like a missed broadcast. */
    private class Vpn(var on: Boolean, var deaf: Int = 0) : TailscaleController {
        val calls = mutableListOf<Boolean>()
        override fun isInstalled() = true
        override fun isConnected() = on
        override fun setConnected(on: Boolean) {
            calls += on
            if (deaf > 0) deaf-- else this.on = on
        }
    }

    private class Store(var value: TailscaleRequest? = null) : TailscaleRequestStore {
        override suspend fun tailscaleRequest() = value
        override suspend fun replaceTailscaleRequest(expected: TailscaleRequest?, next: TailscaleRequest): Boolean {
            if (value != expected) return false
            value = next
            return true
        }
    }

    private val logs = mutableListOf<Pair<Boolean, String>>()
    private var notified = 0
    private var here: Boolean? = null
    private var now = 1_000_000L
    private var onPause: () -> Unit = {}

    private fun keeper(vpn: Vpn, store: Store) = TailscaleKeeper(
        vpn, store, { here }, { ok, m -> logs += ok to m }, { notified++ }, { now }, { onPause() },
    )

    @Test
    fun `a switch that worked is confirmed without sending it again`() = runTest {
        val vpn = Vpn(on = true); val store = Store(TailscaleRequest(true, 0))
        assertTrue(keeper(vpn, store).check())
        assertTrue(store.value!!.confirmed)
        assertTrue(vpn.calls.isEmpty() && logs.isEmpty())
    }

    @Test
    fun `a missed switch is sent again and logged`() = runTest {
        val vpn = Vpn(on = false); val store = Store(TailscaleRequest(true, 0))
        assertTrue(keeper(vpn, store).check())
        assertTrue(vpn.on && store.value!!.confirmed)
        assertEquals(listOf(true to "Tailscale was still off, turned it on"), logs)
    }

    @Test
    fun `a switch asked for just now gets time to work first`() = runTest {
        val vpn = Vpn(on = false); val store = Store(TailscaleRequest(true, now - 1_000))
        onPause = { vpn.on = true }
        assertTrue(keeper(vpn, store).check())
        assertTrue(vpn.calls.isEmpty() && logs.isEmpty())
    }

    @Test
    fun `gives up after three tries and tells you once`() = runTest {
        val vpn = Vpn(on = false, deaf = 99); val store = Store(TailscaleRequest(true, 0))
        val k = keeper(vpn, store)
        assertFalse(k.check()); assertFalse(k.check()); assertTrue(k.check())
        assertEquals(1, notified)
        assertTrue(k.check())
        assertEquals(3, vpn.calls.size)
        here = true // still at home: keep trying, without another alert
        assertTrue(k.check())
        assertEquals(4, vpn.calls.size)
        assertEquals(1, notified)
    }

    @Test
    fun `at home Tailscale that dropped is put back`() = runTest {
        here = true
        val vpn = Vpn(on = false); val store = Store(TailscaleRequest(true, 0, confirmed = true, tries = 2))
        assertTrue(keeper(vpn, store).check())
        assertTrue(vpn.on)
        assertEquals(1, store.value!!.tries)
    }

    @Test
    fun `first check after updating the app also corrects it`() = runTest {
        here = true
        val vpn = Vpn(on = false)
        keeper(vpn, Store()).check()
        assertTrue(vpn.on)
    }

    @Test
    fun `a macro that turned it off at home is respected`() = runTest {
        here = true
        val vpn = Vpn(on = false)
        assertTrue(keeper(vpn, Store(TailscaleRequest(false, 0, confirmed = true))).check())
        assertTrue(vpn.calls.isEmpty())
    }

    @Test
    fun `away from home a manual change is left alone`() = runTest {
        val vpn = Vpn(on = true)
        keeper(vpn, Store(TailscaleRequest(false, 0, confirmed = true))).check()
        assertTrue(vpn.on && vpn.calls.isEmpty())
    }

    @Test
    fun `a newer request made during a check is not overwritten`() = runTest {
        val vpn = Vpn(on = false, deaf = 99); val store = Store(TailscaleRequest(true, 0))
        val newer = TailscaleRequest(false, 5)
        onPause = { store.value = newer }
        assertFalse(keeper(vpn, store).check())
        assertEquals(newer, store.value)
    }

    @Test
    fun `request round trips and junk is ignored`() {
        val r = TailscaleRequest(true, 42, confirmed = false, tries = 2)
        assertEquals(r, TailscaleRequest.decode(r.encode()))
        for (bad in listOf(null, "", "true:1", "maybe:1:true:0", "true:x:true:0")) assertNull(TailscaleRequest.decode(bad))
    }

    private fun rule(trigger: Trigger, state: String, enabled: Boolean = true, holds: Boolean = true) = Rule(
        1, "r", enabled, RuleKind.AUTOMATION, "", listOf(trigger),
        listOf(object : Condition {
            override val id = "c"; override val config = emptyMap<String, String>()
            override suspend fun isMet(ctx: BlockContext) = holds
        }),
        listOf(object : Action {
            override val id = "action.tailscale"; override val config = mapOf("state" to state)
            override suspend fun run(ctx: BlockContext) = ActionResult(true, "")
        }),
    )

    @Test
    fun `wanted state comes from arrive automations of the place you are in`() = runTest {
        val ctx = object : BlockContext {
            override val now: ZonedDateTime = ZonedDateTime.now()
            override suspend fun isInsidePlace(placeId: Long) = placeId == 1L
            override val android: android.content.Context? = null
        }
        val home = ArrivePlaceTrigger(mapOf("placeId" to "1")); val work = ArrivePlaceTrigger(mapOf("placeId" to "2"))
        assertEquals(true, wantedAtPlace(listOf(rule(home, "on"), rule(work, "off")), ctx))
        assertNull(wantedAtPlace(listOf(rule(home, "on"), rule(home, "off")), ctx))
        assertNull(wantedAtPlace(listOf(rule(home, "on", enabled = false)), ctx))
        assertNull(wantedAtPlace(listOf(rule(home, "on", holds = false)), ctx))
        assertNull(wantedAtPlace(listOf(rule(home, "toggle")), ctx))
        assertNull(wantedAtPlace(listOf(rule(LeavePlaceTrigger(mapOf("placeId" to "2")), "off")), ctx))
    }
}
