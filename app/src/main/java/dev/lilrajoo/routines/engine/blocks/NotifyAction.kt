package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.notifications.AlertNotifier

class NotifyAction(
    override val config: Map<String, String>,
    private val notifier: AlertNotifier,
) : Action {
    override val id = ID

    override suspend fun run(ctx: BlockContext): ActionResult {
        notifier.notify(config["title"].orEmpty(), config["text"].orEmpty())
        return ActionResult(true, "Notification posted")
    }

    companion object { const val ID = "action.notify" }
}

fun registerNotifyBlock(registry: BlockRegistry, notifier: AlertNotifier) {
    registry.register(
        BlockSpec(
            NotifyAction.ID,
            Kind.ACTION,
            "Send notification",
            listOf(
                ParamSpec("title", "Title", ParamType.TEXT),
                ParamSpec("text", "Text", ParamType.TEXT),
            ),
        ),
    ) { NotifyAction(it, notifier) }
}
