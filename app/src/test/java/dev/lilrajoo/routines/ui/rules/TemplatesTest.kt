package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.blocks.SystemBlocksTest
import dev.lilrajoo.routines.engine.blocks.registerDeviceBlocks
import dev.lilrajoo.routines.engine.blocks.registerPlaceBlocks
import dev.lilrajoo.routines.engine.blocks.registerStateConditions
import dev.lilrajoo.routines.engine.blocks.PhoneState
import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.engine.blocks.registerSystemBlocks
import dev.lilrajoo.routines.engine.blocks.registerTailscaleBlocks
import dev.lilrajoo.routines.engine.blocks.registerTimeBlocks
import dev.lilrajoo.routines.notifications.AlertNotifier
import dev.lilrajoo.routines.tailscale.TailscaleController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatesTest {
    private val registry = BlockRegistry().also {
        registerPlaceBlocks(it)
        registerTimeBlocks(it)
        registerDeviceBlocks(it)
        registerStateConditions(it, object : PhoneState {
            override fun batteryPct() = 50
            override fun charging() = false
            override fun wifiConnected() = false
            override fun wifiName() = null
            override fun vpnOn() = false
            override fun ringer(): Ringer? = null
        })
        registerSystemBlocks(it, SystemBlocksTest.FakeSystemControl())
        registerTailscaleBlocks(it, object : TailscaleController {
            override fun isInstalled() = true
            override fun setConnected(on: Boolean) {}
        }, object : AlertNotifier {
            override fun notify(title: String, text: String) {}
            override fun tailscaleFailed(installed: Boolean) {}
        })
    }

    @Test fun idsAreUnique() {
        assertEquals(RuleTemplates.size, RuleTemplates.map { it.id }.toSet().size)
    }

    @Test fun everyTemplateBuildsAllItsBlocks() {
        for (t in RuleTemplates) {
            val d = t.toDraft(registry)
            assertEquals("${t.id} triggers", t.triggers.size, d.triggers.size)
            assertEquals("${t.id} actions", t.actions.size, d.actions.size)
            assertEquals("${t.id} conditions", t.conditions.size, d.conditions.size)
        }
    }

    @Test fun onlyPlacesAndNamesAreLeftForTheUser() {
        // Whatever validation still reports must be a place to pick, never a malformed preset value.
        for (t in RuleTemplates) {
            val d = t.toDraft(registry)
            val problems = validateRule(d, Refs()).filterNot { it.startsWith("Give the automation") }
            assertTrue("${t.id}: $problems", problems.all { it.contains("Pick a place") })
        }
    }
}
