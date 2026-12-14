package dev.lilrajoo.routines.engine.blocks

import dev.lilrajoo.routines.engine.Action
import dev.lilrajoo.routines.engine.ActionResult
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Starts and stops modes; implemented by the mode manager. */
interface ModeSwitcher {
    suspend fun start(modeId: Long)
    suspend fun stop()
}

/** Runs another macro by id; true when all of its actions succeeded. */
fun interface MacroRunner {
    suspend fun run(macroId: Long, ctx: BlockContext): Boolean
}

/** The macros currently being run, outermost first; carried in the coroutine context to stop loops. */
private class MacroChain(val ids: List<Long>) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<MacroChain>
}

const val MAX_MACRO_DEPTH = 5

/** Runs [block] with [macroId] recorded as running, so a call back to it is caught as a loop. */
suspend fun <T> withMacroChain(macroId: Long, block: suspend () -> T): T {
    val chain = coroutineContext[MacroChain]?.ids.orEmpty()
    return if (macroId in chain) block() else withContext(MacroChain(chain + macroId)) { block() }
}

private inline fun guarded(what: String, block: () -> ActionResult): ActionResult = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ActionResult(false, "$what failed: ${e.message}")
}

private fun number(config: Map<String, String>, key: String, range: IntRange): Int =
    requireNotNull(config[key]?.toIntOrNull()?.takeIf { it in range }) {
        "Invalid $key: ${config[key] ?: "(missing)"} (use ${range.first}-${range.last})"
    }

private fun longParam(config: Map<String, String>, key: String): Long =
    requireNotNull(config[key]?.toLongOrNull()) { "Missing $key" }

private class WaitAction(override val config: Map<String, String>) : Action {
    override val id = "action.wait"
    private val seconds = number(config, "seconds", 1..3600)
    override suspend fun run(ctx: BlockContext): ActionResult {
        delay(seconds * 1000L)
        return ActionResult(true, "Waited ${seconds}s")
    }
}

private class LogWaterAction(
    override val config: Map<String, String>,
    private val logWater: suspend (Int) -> Unit,
) : Action {
    override val id = "action.log_water"
    private val ml = number(config, "ml", 50..2000)
    override suspend fun run(ctx: BlockContext) = guarded("Logging water") {
        logWater(ml)
        ActionResult(true, "Logged $ml ml of water")
    }
}

private class ModeAction(
    override val config: Map<String, String>,
    private val modes: () -> ModeSwitcher,
) : Action {
    override val id = "action.mode"
    private val start = when (config["state"]) {
        "start" -> true
        "end" -> false
        else -> throw IllegalArgumentException("Invalid state: ${config["state"] ?: "(missing)"}")
    }
    private val modeId: Long? = if (start) longParam(config, "mode") else config["mode"]?.toLongOrNull()

    override suspend fun run(ctx: BlockContext) = guarded("Mode") {
        val switcher = modes()
        if (start) {
            switcher.start(modeId!!)
            ActionResult(true, "Mode started")
        } else {
            switcher.stop()
            ActionResult(true, "Mode ended")
        }
    }
}

private class RunMacroAction(
    override val config: Map<String, String>,
    private val macros: () -> MacroRunner,
) : Action {
    override val id = "action.run_macro"
    private val macroId = longParam(config, "macro")

    override suspend fun run(ctx: BlockContext): ActionResult {
        val chain = coroutineContext[MacroChain]?.ids.orEmpty()
        if (macroId in chain) return ActionResult(false, "Macro calls itself")
        if (chain.size >= MAX_MACRO_DEPTH) {
            return ActionResult(false, "Macros are nested more than $MAX_MACRO_DEPTH deep")
        }
        return guarded("Running macro") {
            val ok = withMacroChain(macroId) { macros().run(macroId, ctx) }
            if (ok) ActionResult(true, "Macro ran") else ActionResult(false, "Macro had failures (see the Log)")
        }
    }
}

fun registerRoutineBlocks(
    registry: BlockRegistry,
    logWater: suspend (Int) -> Unit,
    modes: () -> ModeSwitcher,
    macros: () -> MacroRunner,
) {
    fun reg(spec: BlockSpec, factory: (Map<String, String>) -> Any) = registry.register(spec, factory)

    reg(
        BlockSpec(
            "action.wait", Kind.ACTION, "Wait",
            listOf(ParamSpec("seconds", "Seconds", ParamType.NUMBER, min = 1, max = 3600)),
            group = "Routines", description = "Pause before the next action", icon = "hourglass_empty",
        ),
    ) { WaitAction(it) }
    reg(
        BlockSpec(
            "action.run_macro", Kind.ACTION, "Run a macro",
            listOf(ParamSpec("macro", "Macro", ParamType.MACRO)),
            group = "Routines", description = "Run one of your macros", icon = "play_circle",
        ),
    ) { RunMacroAction(it, macros) }
    reg(
        BlockSpec(
            "action.mode", Kind.ACTION, "Start or end a mode",
            listOf(
                ParamSpec("state", "Action", ParamType.CHOICE, listOf("start", "end")),
                ParamSpec("mode", "Mode", ParamType.MODE, onlyWhen = "state" to "start"),
            ),
            group = "Routines", description = "Switch a mode on, or end the active one", icon = "tune",
        ),
    ) { ModeAction(it, modes) }
    reg(
        BlockSpec(
            "action.log_water", Kind.ACTION, "Log water",
            listOf(ParamSpec("ml", "Amount (ml)", ParamType.NUMBER, min = 50, max = 2000)),
            group = "Apps & info", description = "Add a drink to your water log", icon = "water_drop",
        ),
    ) { LogWaterAction(it, logWater) }
}
