package dev.lilrajoo.routines.engine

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
    ) = Rule(1L, "Rule", enabled, trigger, conditions, actions)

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
            Rule(1L, "One", true, FakeTrigger(), emptyList(), listOf(FakeAction("one", calls))),
            Rule(2L, "Two", true, FakeTrigger(), emptyList(), listOf(FakeAction("two", calls))),
        )
        engine(rules, mutableListOf()).dispatch(event, ctx, onlyRuleId = 2L)
        assertEquals(listOf("two"), calls)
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
}
