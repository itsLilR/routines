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
import dev.lilrajoo.routines.tailscale.TailscaleController
import kotlin.coroutines.cancellation.CancellationException

class TailscaleAction(
    override val config: Map<String, String>,
    private val controller: TailscaleController,
    private val notifier: AlertNotifier,
    /** Told what was asked for, so it can be checked and retried later. */
    private val onRequested: suspend (on: Boolean) -> Unit = {},
) : Action {
    private val toggle = config["state"] == "toggle"
    private val on: Boolean? = when (config["state"]) {
        "on" -> true
        "off" -> false
        else -> null
    }
    override val id = ID

    override suspend fun run(ctx: BlockContext): ActionResult {
        val requested = if (toggle) true else on
        if (requested == null) return ActionResult(false, "Invalid Tailscale state: ${config["state"] ?: "(missing)"}")
        val installed = try {
            controller.isInstalled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return fail(false, "Tailscale check failed: ${e.message}")
        }
        if (!installed) return fail(false, "Tailscale not installed")
        return try {
            val on = if (toggle) controller.isConnected() != true else requested
            onRequested(on)
            controller.setConnected(on)
            // The switch is a one-way message, so this can't claim it worked; TailscaleKeeper checks that.
            ActionResult(true, if (on) "Asked Tailscale to turn on" else "Asked Tailscale to turn off")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(true, "Tailscale couldn't be switched: ${e.message}")
        }
    }

    private fun fail(installed: Boolean, message: String): ActionResult {
        try {
            notifier.tailscaleFailed(installed)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The failure is still recorded in the Log via the result.
        }
        return ActionResult(false, message)
    }

    companion object { const val ID = "action.tailscale" }
}

fun registerTailscaleBlocks(
    registry: BlockRegistry,
    controller: TailscaleController,
    notifier: AlertNotifier,
    onRequested: suspend (on: Boolean) -> Unit = {},
) {
    registry.register(
        BlockSpec(
            TailscaleAction.ID,
            Kind.ACTION,
            "Switch Tailscale",
            listOf(ParamSpec("state", "Tailscale", ParamType.CHOICE, listOf("on", "off", "toggle"))),
            group = "Connectivity",
            description = "Turn the Tailscale VPN on, off or toggle it",
            icon = "vpn_lock",
        ),
    ) { TailscaleAction(it, controller, notifier, onRequested) }
}
