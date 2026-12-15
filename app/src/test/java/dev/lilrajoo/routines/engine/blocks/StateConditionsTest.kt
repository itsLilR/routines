package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.system.Ringer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class StateConditionsTest {
    private class Phone(
        var pct: Int? = 50, var charging: Boolean = false, var wifi: Boolean = false, var name: String? = null,
        var vpn: Boolean = false, var ringer: Ringer? = Ringer.RING,
    ) : PhoneState {
        override fun batteryPct() = pct
        override fun charging() = charging
        override fun wifiConnected() = wifi
        override fun wifiName() = name
        override fun vpnOn() = vpn
        override fun ringer() = ringer
    }

    private fun ctx(y: Int, m: Int, d: Int) = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(y, m, d, 12, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = false
        override val android: android.content.Context? = null
    }

    // 2026-12-14 is a Monday, 2026-12-19 a Saturday.
    private val monday = ctx(2026, 12, 14)
    private val saturday = ctx(2026, 12, 19)

    private fun cond(phone: Phone, id: String, vararg config: Pair<String, String>): Condition =
        BlockRegistry().also { registerStateConditions(it, phone) }.create(id, mapOf(*config)) as Condition

    @Test fun batteryBelowAndAbove() = runTest {
        val phone = Phone(pct = 20)
        assertTrue(cond(phone, "condition.battery", "level" to "below", "percent" to "30").isMet(monday))
        assertFalse(cond(phone, "condition.battery", "level" to "above", "percent" to "30").isMet(monday))
        assertFalse(cond(phone, "condition.battery", "level" to "below", "percent" to "20").isMet(monday))
    }

    @Test fun unknownBatteryNeverMatches() = runTest {
        val c = cond(Phone(pct = null), "condition.battery", "level" to "below", "percent" to "90")
        assertFalse(c.isMet(monday))
    }

    @Test fun charging() = runTest {
        assertTrue(cond(Phone(charging = true), "condition.charging", "state" to "charging").isMet(monday))
        assertTrue(cond(Phone(charging = false), "condition.charging", "state" to "not charging").isMet(monday))
        assertFalse(cond(Phone(charging = true), "condition.charging", "state" to "not charging").isMet(monday))
    }

    @Test fun wifiAnyAndNamed() = runTest {
        val phone = Phone(wifi = true, name = "Home-5G")
        assertTrue(cond(phone, "condition.wifi", "state" to "connected").isMet(monday))
        assertTrue(cond(phone, "condition.wifi", "state" to "connected", "name" to " home-5g ").isMet(monday))
        assertFalse(cond(phone, "condition.wifi", "state" to "connected", "name" to "Office").isMet(monday))
        assertFalse(cond(phone, "condition.wifi", "state" to "not connected").isMet(monday))
    }

    @Test fun wifiOffAndHiddenName() = runTest {
        assertTrue(cond(Phone(wifi = false), "condition.wifi", "state" to "not connected").isMet(monday))
        // Connected but Android hides the name: "any" matches, a named network can't be confirmed.
        val hidden = Phone(wifi = true, name = null)
        assertTrue(cond(hidden, "condition.wifi", "state" to "connected").isMet(monday))
        assertFalse(cond(hidden, "condition.wifi", "state" to "connected", "name" to "Home").isMet(monday))
    }

    @Test fun vpnAndRinger() = runTest {
        assertTrue(cond(Phone(vpn = true), "condition.vpn", "state" to "on").isMet(monday))
        assertFalse(cond(Phone(vpn = true), "condition.vpn", "state" to "off").isMet(monday))
        assertTrue(cond(Phone(ringer = Ringer.SILENT), "condition.ringer", "mode" to "silent").isMet(monday))
        assertFalse(cond(Phone(ringer = null), "condition.ringer", "mode" to "ring").isMet(monday))
    }

    @Test fun days() = runTest {
        val p = Phone()
        assertTrue(cond(p, "condition.day", "days" to "weekdays").isMet(monday))
        assertFalse(cond(p, "condition.day", "days" to "weekends").isMet(monday))
        assertTrue(cond(p, "condition.day", "days" to "weekends").isMet(saturday))
        assertTrue(cond(p, "condition.day", "days" to "monday").isMet(monday))
        assertFalse(cond(p, "condition.day", "days" to "friday").isMet(monday))
    }

    @Test fun missingParamsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { cond(Phone(), "condition.battery", "level" to "below") }
        assertThrows(IllegalArgumentException::class.java) { cond(Phone(), "condition.day") }
    }
}
