package dev.lilrajoo.routines.ui.rules

import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleDraftTest {
    private val arrive = BlockSpec("trigger.arrive_place", Kind.TRIGGER, "Arrive at place", listOf(ParamSpec("placeId", "Place", ParamType.PLACE)))
    private val at = BlockSpec("trigger.time", Kind.TRIGGER, "At time", listOf(ParamSpec("time", "Time", ParamType.TIME)))
    private val tailscale = BlockSpec("action.tailscale", Kind.ACTION, "Tailscale", listOf(ParamSpec("state", "State", ParamType.CHOICE, listOf("on", "off"))))
    private val notify = BlockSpec("action.notify", Kind.ACTION, "Notify", listOf(ParamSpec("title", "Title", ParamType.TEXT)))

    private fun valid() = RuleDraft(
        id = 0,
        name = "Home VPN",
        enabled = true,
        trigger = BlockDraft(arrive, mapOf("placeId" to "3")),
        conditions = emptyList(),
        actions = listOf(BlockDraft(tailscale, mapOf("state" to "on"))),
    )

    @Test
    fun `complete rule has no problems`() {
        assertEquals(emptyList<String>(), validateRule(valid()))
    }

    @Test
    fun `missing name trigger and action are reported`() {
        val problems = validateRule(RuleDraft(0, "  ", true, null, emptyList(), emptyList()))
        assertEquals(3, problems.size)
    }

    @Test
    fun `empty required params are reported per kind`() {
        val d = valid().copy(
            trigger = BlockDraft(arrive, emptyMap()),
            actions = listOf(
                BlockDraft(tailscale, mapOf("state" to "maybe")),
                BlockDraft(notify, mapOf("title" to "   ")),
            ),
        )
        assertEquals(3, validateRule(d).size)
    }

    @Test
    fun `time param must be HH mm`() {
        val ok = valid().copy(trigger = BlockDraft(at, mapOf("time" to "07:05")))
        val bad = valid().copy(trigger = BlockDraft(at, mapOf("time" to "7pm")))
        assertTrue(validateRule(ok).isEmpty())
        assertEquals(1, validateRule(bad).size)
    }

    @Test
    fun `summary joins trigger and actions`() {
        val s = summarize(valid()) { "Home" }
        assertEquals("Arrive at place Home \u2192 Tailscale on", s)
    }
}
