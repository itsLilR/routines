package dev.lilrajoo.routines.data

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.Trigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RuleMapperTest {

    private class ArriveTrigger(override val config: Map<String, String>) : Trigger {
        override val id = "arrive_place"
        override fun matches(event: Event): Boolean =
            event is Event.PlaceArrived && event.placeId == config["placeId"]?.toLong()
    }

    private class FakeAction(override val config: Map<String, String>) : Action {
        override val id = "fake_action"
        override suspend fun run(ctx: BlockContext) = ActionResult(true, "ok")
    }

    private fun registry() = BlockRegistry().apply {
        register(
            BlockSpec("arrive_place", Kind.TRIGGER, "Arrive", listOf(ParamSpec("placeId", "Place", ParamType.PLACE))),
        ) { ArriveTrigger(it) }
        register(BlockSpec("fake_action", Kind.ACTION, "Fake", emptyList())) { FakeAction(it) }
    }

    private val entity = RuleEntity(
        id = 7,
        name = "Home wifi",
        enabled = true,
        triggerId = "arrive_place",
        triggerConfigJson = """{"placeId":"3"}""",
        conditionsJson = "[]",
        actionsJson = """[{"id":"fake_action","config":{"text":"hi"}}]""",
    )

    @Test
    fun `round trip keeps block ids and config`() {
        val registry = registry()
        val rule = entity.toRule(registry)
        assertEquals("arrive_place", rule.trigger.id)
        assertEquals(mapOf("placeId" to "3"), rule.trigger.config)
        assertEquals(mapOf("text" to "hi"), rule.actions.single().config)
        assertEquals(entity, ruleToEntity(rule))
    }

    @Test
    fun `toRule with an unknown block id throws IllegalArgumentException`() {
        val broken = entity.copy(actionsJson = """[{"id":"missing","config":{}}]""")
        assertThrows(IllegalArgumentException::class.java) { broken.toRule(registry()) }
    }
}
