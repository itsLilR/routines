package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.blocks.SystemBlocksTest
import dev.lilrajoo.routines.engine.blocks.registerDeviceBlocks
import dev.lilrajoo.routines.engine.blocks.registerNotifyBlock
import dev.lilrajoo.routines.engine.blocks.registerExtraActions
import dev.lilrajoo.routines.engine.blocks.registerPlaceBlocks
import dev.lilrajoo.routines.engine.blocks.registerRoutineBlocks
import dev.lilrajoo.routines.engine.blocks.registerStateConditions
import dev.lilrajoo.routines.engine.blocks.PhoneState
import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.engine.blocks.registerSystemBlocks
import dev.lilrajoo.routines.engine.blocks.registerTailscaleBlocks
import dev.lilrajoo.routines.engine.blocks.registerTimeBlocks
import dev.lilrajoo.routines.notifications.AlertNotifier
import dev.lilrajoo.routines.tailscale.TailscaleController
import dev.lilrajoo.routines.ui.modes.ModeTemplates
import dev.lilrajoo.routines.ui.modes.toDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatesTest {
    private val notifier = object : AlertNotifier {
        override fun notify(title: String, text: String) {}
        override fun tailscaleFailed(installed: Boolean) {}
    }

    private val registry = BlockRegistry().also {
        registerNotifyBlock(it, notifier)
        registerPlaceBlocks(it)
        registerTimeBlocks(it)
        registerDeviceBlocks(it)
        registerRoutineBlocks(it, { _ -> }, { error("unused") }, { error("unused") })
        registerExtraActions(it) { _, _, _ -> 200 }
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

    @Test fun onlyPlacesAndAddressesAreLeftForTheUser() {
        // Whatever validation still reports must be a place to pick or a web address to type, never a malformed preset value.
        for (t in RuleTemplates) {
            val d = t.toDraft(registry)
            val problems = validateRule(d, Refs()).filterNot { it.startsWith("Give the automation") }
            assertTrue("${t.id}: $problems", problems.all { it.contains("Pick a place") || it.contains("Address") })
        }
    }

    @Test fun modeTemplatesBuildAllTheirBlocksAndSaveCleanly() {
        assertEquals(ModeTemplates.size, ModeTemplates.map { it.id }.toSet().size)
        for (t in ModeTemplates) {
            val d = t.toDraft(registry)
            assertEquals("${t.id} changes", t.changes.size, d.changes.size)
            assertEquals("${t.id} starts", t.starts.size, d.startTriggers.size)
            assertEquals("${t.id} ends", t.ends.size, d.endTriggers.size)
            assertTrue("${t.id}: ${validateMode(d, Refs())}", validateMode(d, Refs()).isEmpty())
            d.toEntity(registry) // every preset value must be accepted by its block
        }
    }

    @Test fun modeChangesAreAllRestorable() {
        for (t in ModeTemplates) for ((id, _) in t.changes) {
            assertTrue("${t.id}: $id can't be undone when the mode ends", registry.spec(id)!!.restorable)
        }
    }

    @Test fun macroTemplatesAreValidMacrosWithUniqueIds() {
        val all = (RuleTemplates + MacroTemplates).map { it.id }
        assertEquals(all.size, all.toSet().size)
        for (t in MacroTemplates) {
            val d = t.toDraft(registry)
            assertEquals("${t.id} kind", dev.lilrajoo.routines.engine.RuleKind.MACRO, d.kind)
            assertEquals("${t.id} actions", t.actions.size, d.actions.size)
            assertTrue("${t.id}: ${validateRule(d, Refs())}", validateRule(d, Refs()).isEmpty())
            assertTrue("${t.id} needs a colour and icon", d.color != 0 && d.icon.isNotEmpty())
        }
    }

    @Test fun searchMatchesNameAndDescriptionWithAllWords() {
        val items = templatesOf(TemplateKind.AUTOMATION)
        assertEquals(items.size, filterTemplates(items, "  ").size)
        assertTrue(filterTemplates(items, "vpn").isNotEmpty())
        assertTrue("case is ignored", filterTemplates(items, "VPN").size == filterTemplates(items, "vpn").size)
        // Every word must match somewhere in the name or description.
        val both = filterTemplates(items, "charging unplug")
        assertTrue(both.all { "charging" in (it.name + it.description).lowercase() && "unplug" in (it.name + it.description).lowercase() })
        assertEquals(1, both.size)
        assertTrue(filterTemplates(items, "zzzz").isEmpty())
    }

    @Test fun everyKindListsAllItsTemplates() {
        assertEquals(RuleTemplates.size, templatesOf(TemplateKind.AUTOMATION).size)
        assertEquals(ModeTemplates.size, templatesOf(TemplateKind.MODE).size)
        assertEquals(MacroTemplates.size, templatesOf(TemplateKind.MACRO).size)
    }
}
