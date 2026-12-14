package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Condition
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.Trigger

private fun Map<String, String>.placeId(): Long =
    requireNotNull(get("placeId")?.toLongOrNull()) { "placeId is required" }

class ArrivePlaceTrigger(override val config: Map<String, String>) : Trigger {
    private val placeId = config.placeId()
    override val id = ID
    override fun matches(event: Event): Boolean = event is Event.PlaceArrived && event.placeId == placeId

    companion object { const val ID = "trigger.arrive_place" }
}

class LeavePlaceTrigger(override val config: Map<String, String>) : Trigger {
    private val placeId = config.placeId()
    override val id = ID
    override fun matches(event: Event): Boolean = event is Event.PlaceLeft && event.placeId == placeId

    companion object { const val ID = "trigger.leave_place" }
}

class InPlaceCondition(override val config: Map<String, String>) : Condition {
    private val placeId = config.placeId()
    override val id = ID
    override suspend fun isMet(ctx: BlockContext): Boolean = ctx.isInsidePlace(placeId)

    companion object { const val ID = "condition.in_place" }
}

fun registerPlaceBlocks(registry: BlockRegistry) {
    val params = listOf(ParamSpec("placeId", "Place", ParamType.PLACE))
    registry.register(BlockSpec(ArrivePlaceTrigger.ID, Kind.TRIGGER, "Arrive at place", params, "Places", "When you arrive at a place", "login"), ::ArrivePlaceTrigger)
    registry.register(BlockSpec(LeavePlaceTrigger.ID, Kind.TRIGGER, "Leave place", params, "Places", "When you leave a place", "logout"), ::LeavePlaceTrigger)
    registry.register(BlockSpec(InPlaceCondition.ID, Kind.CONDITION, "Is at place", params, "Places", "Only while you are at a place", "location_on"), ::InPlaceCondition)
}
