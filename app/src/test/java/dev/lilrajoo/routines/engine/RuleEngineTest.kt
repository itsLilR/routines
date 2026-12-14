package dev.lilrajoo.routines.engine

import dev.lilrajoo.routines.engine.blocks.registerRoutineBlocks
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {

    private class FakeTrigger(private val match: Boolean = true) : Trigger {
        override val id: String = "fake"
        override val config: Map<String, String> = emptyMap()
        override fun matches(event: Event): Boolean = match
    }

    private class FakeCondition(private val met: Boolean) : Condition {
        override val id: String = "fake"
        override val config: Map<String, String> = emptyMap()
        override suspend fun isMet(ctx: BlockContext): Boolean = met
    }

    private class FakeAction(
        private val name: String,
        private val calls: MutableList<String>,
        private val result: ActionResult = ActionResult(true, name),
        private val failure: Throwable? = null,
    ) : Action {
        override val id: String = "fake"
        override val config: Map<String, String> = emptyMap()
        override suspend fun run(ctx: BlockContext): ActionResult {
            calls += name
            failure?.let { throw it }
            return result
        }
    }

    private val ctx = object : BlockContext {
        override val now: ZonedDateTime = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ZoneId.of("UTC"))
        override suspend fun isInsidePlace(placeId: Long): Boolean = true
        override val android: android.content.Context? = null
    }

    private val event = Event.TimeTick(LocalTime.of(10, 0))

    private fun rule(
        enabled: Boolean = true,
        trigger: Trigger = FakeTrigger(),
        conditions: List<Condition> = emptyList(),
        actions: List<Action>,
        kind: RuleKind = RuleKind.AUTOMATION,
        id: Long = 1L,
    ) = Rule(id, "Rule", enabled, kind, "Other", listOf(trigger), conditions, actions)

    private fun engine(rules: List<Rule>, logged: MutableList<Pair<String, ActionResult>>) =
        RuleEngine({ rules }, { name, result -> logged += name to result })

    @Test
    fun `dispatch runs actions of enabled matching rule`() = runTest {
        val calls = mutableListOf<String>()
        engine(listOf(rule(actions = listOf(FakeAction("a", calls)))), mutableListOf())
            .dispatch(event, ctx)
        assertEquals(listOf("a"), calls)
    }

    @Test
    fun `onlyRuleId runs just that rule`() = runTest {
        val calls = mutableListOf<String>()
        val rules = listOf(
            Rule(1L, "One", true, RuleKind.AUTOMATION, "Other", listOf(FakeTrigger()), emptyList(), listOf(FakeAction("one", calls))),
            Rule(2L, "Two", true, RuleKind.AUTOMATION, "Other", listOf(FakeTrigger()), emptyList(), listOf(FakeAction("two", calls))),
        )
        engine(rules, mutableListOf()).dispatch(event, ctx, onlyRuleId = 2L)
        assertEquals(listOf("two"), calls)
    }

    private class TimeOrPlace(private val time: LocalTime?, private val place: Long?) : Trigger {
        override val id: String = "multi"
        override val config: Map<String, String> = emptyMap()
        override fun matches(event: Event): Boolean =
            (event is Event.TimeTick && event.time == time) || (event is Event.PlaceArrived && event.placeId == place)
    }

    @Test
    fun `rule with two triggers fires on either event`() = runTest {
        val calls = mutableListOf<String>()
        val r = Rule(
            1L, "Multi", true, RuleKind.AUTOMATION, "Other",
            listOf(TimeOrPlace(LocalTime.of(7, 0), null), TimeOrPlace(null, 1L)),
            emptyList(), listOf(FakeAction("a", calls)),
        )
        val e = engine(listOf(r), mutableListOf())
        e.dispatch(Event.TimeTick(LocalTime.of(7, 0)), ctx)
        e.dispatch(Event.PlaceArrived(1L), ctx)
        e.dispatch(Event.PlaceArrived(2L), ctx)
        assertEquals(listOf("a", "a"), calls)
    }

    @Test
    fun `macro never fires from dispatch`() = runTest {
        val calls = mutableListOf<String>()
        engine(listOf(rule(kind = RuleKind.MACRO, actions = listOf(FakeAction("a", calls)))), mutableListOf())
            .dispatch(event, ctx)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `run executes actions in order and returns true when all succeed`() = runTest {
        val calls = mutableListOf<String>()
        val lastRuns = mutableListOf<Triple<Long, Long, Boolean>>()
        val e = RuleEngine(
            { listOf(rule(kind = RuleKind.MACRO, id = 5L, actions = listOf(FakeAction("one", calls), FakeAction("two", calls)))) },
            { _, _ -> },
            { id, millis, ok -> lastRuns += Triple(id, millis, ok) },
            { 123L },
        )
        assertTrue(e.run(5L, ctx))
        assertEquals(listOf("one", "two"), calls)
        assertEquals(listOf(Triple(5L, 123L, true)), lastRuns)
    }

    @Test
    fun `run returns false if any action fails but still runs the rest`() = runTest {
        val calls = mutableListOf<String>()
        val lastRuns = mutableListOf<Triple<Long, Long, Boolean>>()
        val e = RuleEngine(
            {
                listOf(
                    rule(
                        kind = RuleKind.MACRO,
                        id = 5L,
                        actions = listOf(FakeAction("bad", calls, result = ActionResult(false, "no")), FakeAction("next", calls)),
                    ),
                )
            },
            { _, _ -> },
            { id, millis, ok -> lastRuns += Triple(id, millis, ok) },
            { 1L },
        )
        assertFalse(e.run(5L, ctx))
        assertEquals(listOf("bad", "next"), calls)
        assertEquals(false, lastRuns.single().third)
    }

    @Test
    fun `run of a missing rule logs a failure and returns false`() = runTest {
        val logged = mutableListOf<Pair<String, ActionResult>>()
        assertFalse(engine(emptyList(), logged).run(99L, ctx))
        assertFalse(logged.single().second.ok)
    }

    @Test
    fun `disabled rule does nothing`() = runTest {
        val calls = mutableListOf<String>()
        engine(listOf(rule(enabled = false, actions = listOf(FakeAction("a", calls)))), mutableListOf())
            .dispatch(event, ctx)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `non matching trigger does nothing`() = runTest {
        val calls = mutableListOf<String>()
        engine(
            listOf(rule(trigger = FakeTrigger(match = false), actions = listOf(FakeAction("a", calls)))),
            mutableListOf(),
        ).dispatch(event, ctx)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `unmet condition blocks actions`() = runTest {
        val calls = mutableListOf<String>()
        engine(
            listOf(rule(conditions = listOf(FakeCondition(true), FakeCondition(false)), actions = listOf(FakeAction("a", calls)))),
            mutableListOf(),
        ).dispatch(event, ctx)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `actions run in order and each result is logged`() = runTest {
        val calls = mutableListOf<String>()
        val logged = mutableListOf<Pair<String, ActionResult>>()
        engine(
            listOf(rule(actions = listOf(FakeAction("first", calls), FakeAction("second", calls)))),
            logged,
        ).dispatch(event, ctx)
        assertEquals(listOf("first", "second"), calls)
        assertEquals(
            listOf("Rule" to ActionResult(true, "first"), "Rule" to ActionResult(true, "second")),
            logged,
        )
    }

    @Test
    fun `failing action does not stop the next action`() = runTest {
        val calls = mutableListOf<String>()
        val logged = mutableListOf<Pair<String, ActionResult>>()
        engine(
            listOf(
                rule(
                    actions = listOf(
                        FakeAction("boom", calls, failure = IllegalStateException("bad")),
                        FakeAction("next", calls),
                    ),
                ),
            ),
            logged,
        ).dispatch(event, ctx)
        assertEquals(listOf("boom", "next"), calls)
        assertEquals(listOf(false, true), logged.map { it.second.ok })
        assertEquals("bad", logged[0].second.message)
    }

    @Test
    fun `failure without message is logged as error`() = runTest {
        val logged = mutableListOf<Pair<String, ActionResult>>()
        engine(
            listOf(rule(actions = listOf(FakeAction("boom", mutableListOf(), failure = RuntimeException())))),
            logged,
        ).dispatch(event, ctx)
        assertEquals(ActionResult(false, "error"), logged.single().second)
    }

    @Test
    fun `cancellation is rethrown and not logged`() = runTest {
        val logged = mutableListOf<Pair<String, ActionResult>>()
        val engine = engine(
            listOf(rule(actions = listOf(FakeAction("c", mutableListOf(), failure = CancellationException("stop"))))),
            logged,
        )
        var thrown: CancellationException? = null
        try {
            engine.dispatch(event, ctx)
        } catch (e: CancellationException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertTrue(logged.isEmpty())
    }

    @Test
    fun `throwing condition is logged and later rules still run`() = runTest {
        val calls = mutableListOf<String>()
        val logged = mutableListOf<Pair<String, ActionResult>>()
        val bad = rule(
            conditions = listOf(object : Condition {
                override val id: String = "fake"
        override val config: Map<String, String> = emptyMap()
                override suspend fun isMet(ctx: BlockContext): Boolean = throw IllegalStateException("io")
            }),
            actions = listOf(FakeAction("bad", calls)),
        )
        engine(listOf(bad, rule(actions = listOf(FakeAction("good", calls)))), logged).dispatch(event, ctx)
        assertEquals(listOf("good"), calls)
        assertEquals(ActionResult(false, "io"), logged.first().second)
        assertEquals(ActionResult(true, "good"), logged.last().second)
    }

    @Test
    fun `throwing trigger match is logged and later rules still run`() = runTest {
        val calls = mutableListOf<String>()
        val logged = mutableListOf<Pair<String, ActionResult>>()
        val bad = rule(
            trigger = object : Trigger {
                override val id: String = "fake"
        override val config: Map<String, String> = emptyMap()
                override fun matches(event: Event): Boolean = throw RuntimeException()
            },
            actions = listOf(FakeAction("bad", calls)),
        )
        engine(listOf(bad, rule(actions = listOf(FakeAction("good", calls)))), logged).dispatch(event, ctx)
        assertEquals(listOf("good"), calls)
        assertEquals(ActionResult(false, "error"), logged.first().second)
    }

    @Test
    fun `rules are evaluated in list order`() = runTest {
        val calls = mutableListOf<String>()
        val rules = listOf(
            rule(actions = listOf(FakeAction("one", calls))),
            rule(actions = listOf(FakeAction("two", calls))),
        )
        engine(rules, mutableListOf()).dispatch(event, ctx)
        assertEquals(listOf("one", "two"), calls)
    }

    @Test
    fun `registry creates registered block and lists specs by kind`() {
        val registry = BlockRegistry()
        val trigger = BlockSpec("t", Kind.TRIGGER, "T", listOf(ParamSpec("k", "K", ParamType.TEXT)))
        val action = BlockSpec("a", Kind.ACTION, "A", emptyList())
        registry.register(trigger) { FakeTrigger() }
        registry.register(action) { cfg -> cfg }
        assertEquals(listOf(trigger), registry.specs(Kind.TRIGGER))
        assertEquals(listOf(action), registry.specs(Kind.ACTION))
        assertTrue(registry.specs(Kind.CONDITION).isEmpty())
        assertEquals(mapOf("x" to "1"), registry.create("a", mapOf("x" to "1")))
        assertFalse(registry.create("t", emptyMap()) is Action)
    }

    @Test
    fun `registry create with unknown id throws`() {
        val e = assertThrows(IllegalArgumentException::class.java) { BlockRegistry().create("nope", emptyMap()) }
        assertEquals("Unknown block: nope", e.message)
    }

    @Test
    fun `registry register with duplicate id throws`() {
        val registry = BlockRegistry()
        val spec = BlockSpec("dup", Kind.ACTION, "Dup", emptyList())
        registry.register(spec) { Any() }
        assertThrows(IllegalArgumentException::class.java) { registry.register(spec) { Any() } }
    }

    @Test
    fun `macro whose action runs itself runs its body once and fails`() = runTest {
        val calls = mutableListOf<String>()
        val logs = mutableListOf<String>()
        lateinit var engine: RuleEngine
        val registry = BlockRegistry().also {
            registerRoutineBlocks(it, {}, { error("no modes") }, { dev.lilrajoo.routines.engine.blocks.MacroRunner { id, c -> engine.run(id, c) } })
        }
        val self = registry.create("action.run_macro", mapOf("macro" to "1")) as Action
        val rule = Rule(1, "M", true, RuleKind.MACRO, "", emptyList(), emptyList(), listOf(FakeAction("body", calls), self))
        engine = RuleEngine(rules = { listOf(rule) }, log = { _, r -> logs += r.message })
        assertFalse(engine.run(1, ctx))
        assertEquals(listOf("body"), calls)
        assertTrue(logs.contains("Macro calls itself"))
    }

    @Test
    fun `run logs could not be loaded when the rule is stored but failed to load`() = runTest {
        val logs = mutableListOf<String>()
        val engine = RuleEngine(rules = { emptyList() }, log = { _, r -> logs += r.message }, storedIds = { setOf(5L) })
        assertFalse(engine.run(5, ctx))
        assertFalse(engine.run(6, ctx))
        assertEquals(listOf("Rule could not be loaded", "Rule no longer exists"), logs)
    }
}
