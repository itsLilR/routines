package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.RuleKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleDraftTest {
    private val arrive = BlockSpec("trigger.arrive_place", Kind.TRIGGER, "Arrive at place", listOf(ParamSpec("placeId", "Place", ParamType.PLACE)))
    private val at = BlockSpec("trigger.time", Kind.TRIGGER, "At time", listOf(ParamSpec("time", "Time", ParamType.TIME)))
    private val tailscale = BlockSpec("action.tailscale", Kind.ACTION, "Tailscale", listOf(ParamSpec("state", "State", ParamType.CHOICE, listOf("on", "off"))))
    private val notify = BlockSpec("action.notify", Kind.ACTION, "Notify", listOf(ParamSpec("title", "Title", ParamType.TEXT)))
    private val runMacro = BlockSpec("action.run_macro", Kind.ACTION, "Run a macro", listOf(ParamSpec("macro", "Macro", ParamType.MACRO)))
    private val mode = BlockSpec(
        "action.mode", Kind.ACTION, "Start or end a mode",
        listOf(
            ParamSpec("state", "Action", ParamType.CHOICE, listOf("start", "end")),
            ParamSpec("mode", "Mode", ParamType.MODE, onlyWhen = "state" to "start"),
        ),
    )

    private val refs = Refs(places = setOf(3L), macros = setOf(5L), modes = setOf(1L))

    private fun valid() = RuleDraft(
        id = 0,
        name = "Home VPN",
        enabled = true,
        triggers = listOf(BlockDraft(arrive, mapOf("placeId" to "3"))),
        conditions = emptyList(),
        actions = listOf(BlockDraft(tailscale, mapOf("state" to "on"))),
    )

    private val brightness = BlockSpec(
        "action.brightness", Kind.ACTION, "Brightness",
        listOf(
            ParamSpec("mode", "Brightness", ParamType.CHOICE, listOf("auto", "level")),
            ParamSpec("percent", "Level %", ParamType.NUMBER, min = 0, max = 100, onlyWhen = "mode" to "level"),
        ),
    )

    private fun withBrightness(config: Map<String, String>) =
        valid().copy(actions = listOf(BlockDraft(brightness, config)))

    @Test
    fun `brightness percent only required and range checked in level mode`() {
        assertEquals(emptyList<String>(), validateRule(withBrightness(mapOf("mode" to "auto")), refs))
        assertEquals(emptyList<String>(), validateRule(withBrightness(mapOf("mode" to "level", "percent" to "40")), refs))
        assertEquals(1, validateRule(withBrightness(mapOf("mode" to "level", "percent" to "150")), refs).size)
        assertEquals(1, validateRule(withBrightness(mapOf("mode" to "level", "percent" to "abc")), refs).size)
        assertEquals(1, validateRule(withBrightness(mapOf("mode" to "level")), refs).size)
    }

    @Test
    fun `complete rule has no problems`() {
        assertEquals(emptyList<String>(), validateRule(valid(), refs))
    }

    @Test
    fun `automation needs a name a trigger and an action`() {
        val problems = validateRule(RuleDraft(0, "  ", true, emptyList(), emptyList(), emptyList()), refs)
        assertEquals(3, problems.size)
    }

    @Test
    fun `automation with several triggers checks each`() {
        val d = valid().copy(triggers = valid().triggers + BlockDraft(at, mapOf("time" to "bad")))
        assertEquals(listOf("At time: Time is required"), validateRule(d, refs))
    }

    @Test
    fun `macro needs name and action and ignores triggers`() {
        val macro = RuleDraft(0, "", true, emptyList(), emptyList(), emptyList(), kind = RuleKind.MACRO)
        assertEquals(2, validateRule(macro, refs).size)
        val withBadTrigger = valid().copy(kind = RuleKind.MACRO, triggers = listOf(BlockDraft(at, mapOf("time" to "x"))))
        assertEquals(emptyList<String>(), validateRule(withBadTrigger, refs))
        assertEquals(emptyList<String>(), validateRule(withBadTrigger.copy(triggers = emptyList()), refs))
    }

    @Test
    fun `deleted macro reference is reported`() {
        val ok = valid().copy(actions = listOf(BlockDraft(runMacro, mapOf("macro" to "5"))))
        val gone = valid().copy(actions = listOf(BlockDraft(runMacro, mapOf("macro" to "6"))))
        assertEquals(emptyList<String>(), validateRule(ok, refs))
        assertEquals(listOf("Run a macro: Macro was deleted"), validateRule(gone, refs))
    }

    @Test
    fun `deleted mode reference is reported only when starting`() {
        val gone = valid().copy(actions = listOf(BlockDraft(mode, mapOf("state" to "start", "mode" to "9"))))
        val end = valid().copy(actions = listOf(BlockDraft(mode, mapOf("state" to "end"))))
        assertEquals(listOf("Start or end a mode: Mode was deleted"), validateRule(gone, refs))
        assertEquals(emptyList<String>(), validateRule(end, refs))
    }

    @Test
    fun `empty required params are reported per kind`() {
        val d = valid().copy(
            triggers = listOf(BlockDraft(arrive, emptyMap())),
            actions = listOf(
                BlockDraft(tailscale, mapOf("state" to "maybe")),
                BlockDraft(notify, mapOf("title" to "   ")),
            ),
        )
        assertEquals(3, validateRule(d, refs).size)
    }

    @Test
    fun `time param must be HH mm`() {
        val ok = valid().copy(triggers = listOf(BlockDraft(at, mapOf("time" to "07:05"))))
        val bad = valid().copy(triggers = listOf(BlockDraft(at, mapOf("time" to "7pm"))))
        assertTrue(validateRule(ok, refs).isEmpty())
        assertEquals(1, validateRule(bad, refs).size)
    }

    @Test
    fun `place that no longer exists is reported`() {
        val d = valid().copy(triggers = listOf(BlockDraft(arrive, mapOf("placeId" to "9"))))
        assertEquals(listOf("Arrive at place: Place was deleted"), validateRule(d, refs))
    }

    @Test
    fun `mode draft needs a name and one change`() {
        assertEquals(2, validateMode(ModeDraft(0, " ", 0, "", emptyList(), emptyList(), emptyList()), refs).size)
        val ok = ModeDraft(0, "Sleep", 0, "", listOf(BlockDraft(tailscale, mapOf("state" to "on"))), emptyList(), emptyList())
        assertEquals(emptyList<String>(), validateMode(ok, refs))
    }

    @Test
    fun `summary joins triggers and actions`() {
        val s = summarize(valid()) { "Home" }
        assertEquals("Arrive at place Home \u2192 Tailscale on", s)
    }

    @Test fun `categories group with blank as Other last`() {
        val groups = groupByCategory(listOf("Home" to 1, "" to 2, "Water" to 3, "Home" to 4)) { it.first }
        assertEquals(listOf("Home", "Water", "Other"), groups.map { it.first })
        assertEquals(listOf(1, 4), groups[0].second.map { it.second })
    }

    @Test fun `null refs skip the deleted check but still need a pick`() {
        val loading = Refs(places = null, macros = null, modes = null)
        assertEquals(emptyList<String>(), validateBlocks(listOf(BlockDraft(arrive, mapOf("placeId" to "42"))), loading))
        assertEquals(1, validateBlocks(listOf(BlockDraft(arrive, emptyMap())), loading).size)
        assertEquals(emptyList<String>(), validateBlocks(listOf(BlockDraft(runMacro, mapOf("macro" to "7"))), loading))
        val loaded = Refs(places = setOf(1L))
        assertTrue(validateBlocks(listOf(BlockDraft(arrive, mapOf("placeId" to "42"))), loaded).single().contains("deleted"))
    }
}
