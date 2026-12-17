package dev.lilrajoo.routines.engine

import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipReasonsTest {
    private class Cond(override val id: String, private val met: Boolean) : Condition {
        override val config: Map<String, String> = emptyMap()
        override suspend fun isMet(ctx: BlockContext) = met
    }

    private class Trig : Trigger {
        override val id = "t"
        override val config: Map<String, String> = emptyMap()
        override fun matches(event: Event) = true
    }

    private class Act(private val calls: MutableList<String>) : Action {
        override val id = "a"
        override val config: Map<String, String> = emptyMap()
        override suspend fun run(ctx: BlockContext): ActionResult { calls += "a"; return ActionResult(true, "done") }
    }

    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long) = true
        override val android: android.content.Context? = null
    }

    private val names = mapOf("c1" to "Battery level above 30", "c2" to "Wi-Fi connected", "t" to "Arrived at Work")

    @Test
    fun `explainUnmet lists only failed conditions with fallback to id`() {
        val conds = listOf(Cond("c1", false), Cond("c2", true), Cond("zz", false))
        val out = explainUnmet(conds, listOf(false, true, false)) { names[it.id] }
        assertEquals(listOf("Battery level above 30", "zz"), out)
    }

    @Test
    fun `messages read naturally for one and many`() {
        assertEquals("Skipped: Only if \"A\" was not met", skipMessage(listOf("A")))
        assertEquals("Only if \"A\", \"B\" and \"C\" were not met", unmetText(listOf("A", "B", "C")))
    }

    @Test
    fun `describeBlock joins label and readable values`() {
        val spec = BlockSpec(
            "condition.battery", Kind.CONDITION, "Battery level",
            listOf(ParamSpec("level", "Is", ParamType.CHOICE, listOf("below")), ParamSpec("place", "P", ParamType.PLACE), ParamSpec("percent", "%", ParamType.NUMBER)),
        )
        assertEquals("Battery level below 30", describeBlock(spec, mapOf("level" to "below", "place" to "7", "percent" to "30")))
    }

    @Test
    fun `throttle suppresses repeats within ten minutes only`() {
        val t = SkipThrottle()
        assertTrue(t.shouldLog(1, "r", 0))
        assertFalse(t.shouldLog(1, "r", 9 * 60_000L))
        assertTrue(t.shouldLog(2, "r", 9 * 60_000L))
        assertTrue(t.shouldLog(1, "r", 10 * 60_000L))
    }

    @Test
    fun `dispatch logs a deduped skip and run adds the trigger cause`() = runTest {
        val calls = mutableListOf<String>()
        val logged = mutableListOf<ActionResult>()
        var now = 0L
        val blocked = Rule(1, "R", true, RuleKind.AUTOMATION, "x", listOf(Trig()), listOf(Cond("c1", false)), listOf(Act(calls)))
        val off = Rule(2, "Off", false, RuleKind.AUTOMATION, "x", listOf(Trig()), emptyList(), listOf(Act(calls)))
        val open = Rule(3, "Open", true, RuleKind.AUTOMATION, "x", listOf(Trig()), emptyList(), listOf(Act(calls)))
        val engine = RuleEngine({ listOf(blocked, off, open) }, { _, r -> logged += r }, clock = { now }, describe = { id, _ -> names[id] })
        val event = Event.TimeTick(LocalTime.of(10, 0))
        engine.dispatch(event, ctx)
        engine.dispatch(event, ctx)
        assertEquals(listOf("a", "a"), calls)
        val msgs = logged.map { it.message }
        assertEquals(1, msgs.count { it == "Skipped: Only if \"Battery level above 30\" was not met" })
        assertEquals(1, msgs.count { it == "Skipped: this automation is turned off" })
        assertTrue(msgs.contains("done (triggered by: Arrived at Work)"))
        now = 11 * 60_000L
        engine.dispatch(event, ctx)
        assertEquals(2, logged.count { it.message.startsWith("Skipped: Only if") })
        assertEquals(listOf("Battery level above 30"), engine.unmetConditions(1, ctx))
    }
}
