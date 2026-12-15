package dev.lilrajoo.routines.earbuds

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType

/** What the action calls; the real one talks Bluetooth, tests swap in a fake. */
fun interface EarbudSwitcher {
    suspend fun set(mode: EarbudMode): EarbudResult
}

/** The choices shown in the editor, and the mode each one means. */
val EARBUD_CHOICES: Map<String, EarbudMode> = mapOf(
    "noise cancelling" to EarbudMode.NOISE_CANCELLING,
    "transparency" to EarbudMode.AMBIENT,
    "off" to EarbudMode.OFF,
)

private class EarbudAction(override val config: Map<String, String>, private val switcher: EarbudSwitcher) : Action {
    override val id = "action.earbuds"
    private val mode = requireNotNull(EARBUD_CHOICES[config["mode"]]) { "Invalid earbud mode: ${config["mode"] ?: "(missing)"}" }

    override suspend fun run(ctx: BlockContext): ActionResult = when (val r = switcher.set(mode)) {
        is EarbudResult.Done -> ActionResult(true, "Earbuds set to ${mode.label.lowercase()}")
        is EarbudResult.Failed -> ActionResult(false, "Earbuds: ${r.reason}")
    }
}

fun registerEarbudBlocks(registry: BlockRegistry, switcher: EarbudSwitcher) {
    registry.register(
        BlockSpec(
            "action.earbuds", Kind.ACTION, "Earbuds listening mode",
            listOf(ParamSpec("mode", "Mode", ParamType.CHOICE, EARBUD_CHOICES.keys.toList())),
            group = "Sound", description = "Sony earbuds: noise cancelling, transparency or off", icon = "headphones",
        ),
    ) { EarbudAction(it, switcher) }
}
