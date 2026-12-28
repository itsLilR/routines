package dev.lilrajoo.routines.tailscale

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.engine.BlockContext
import dev.lilrajoo.routines.engine.Rule
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.engine.blocks.ArrivePlaceTrigger
import dev.lilrajoo.routines.engine.blocks.TailscaleAction
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The last state Routines asked Tailscale for. [confirmed] once the VPN was actually seen in that state. */
data class TailscaleRequest(val on: Boolean, val atMillis: Long, val confirmed: Boolean = false, val tries: Int = 0) {
    fun encode(): String = "$on:$atMillis:$confirmed:$tries"

    companion object {
        /** Null for anything unreadable, which only means "nothing asked yet". */
        fun decode(raw: String?): TailscaleRequest? {
            val bits = raw.orEmpty().split(':')
            if (bits.size != 4) return null
            return TailscaleRequest(
                on = bits[0].toBooleanStrictOrNull() ?: return null,
                atMillis = bits[1].toLongOrNull() ?: return null,
                confirmed = bits[2].toBooleanStrictOrNull() ?: return null,
                tries = bits[3].toIntOrNull() ?: return null,
            )
        }
    }
}

interface TailscaleRequestStore {
    suspend fun tailscaleRequest(): TailscaleRequest?

    /** Stores [next] only if the stored request is still [expected], so a newer request is never overwritten. */
    suspend fun replaceTailscaleRequest(expected: TailscaleRequest?, next: TailscaleRequest): Boolean
}

/**
 * The state Tailscale should have at the place you are in: on or off when an enabled "Arrive at place" automation
 * for a place you are inside switches it and its conditions hold; null when none does, or when they disagree.
 */
suspend fun wantedAtPlace(rules: List<Rule>, ctx: BlockContext): Boolean? {
    val wanted = mutableSetOf<Boolean>()
    for (rule in rules) {
        if (!rule.enabled || rule.kind != RuleKind.AUTOMATION) continue
        val state = when (rule.actions.lastOrNull { it.id == TailscaleAction.ID }?.config?.get("state")) {
            "on" -> true
            "off" -> false
            else -> continue
        }
        val here = rule.triggers.any { t ->
            t.id == ArrivePlaceTrigger.ID && t.config["placeId"]?.toLongOrNull()?.let { ctx.isInsidePlace(it) } == true
        }
        if (here && rule.conditions.all { it.isMet(ctx) }) wanted += state
    }
    return wanted.singleOrNull()
}

/**
 * Compares Tailscale's real state with the one it should have, and switches it again when they differ. The switch
 * is a one-way broadcast that Tailscale can miss, so sending it once is not enough.
 *
 * - Whatever Routines last asked for is retried until it is seen to have worked.
 * - At a place with an "Arrive -> Tailscale" automation, that state is also kept while you stay there, unless
 *   Routines itself (another automation or a macro) has asked for the opposite since.
 */
class TailscaleKeeper(
    private val controller: TailscaleController,
    private val store: TailscaleRequestStore,
    private val wanted: suspend () -> Boolean?,
    private val log: suspend (ok: Boolean, message: String) -> Unit,
    private val notifyFailed: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()

    /** True when nothing is left to do; false asks the caller to check again shortly. */
    suspend fun check(): Boolean = mutex.withLock {
        if (!controller.isInstalled()) return@withLock true
        val actual = controller.isConnected() ?: return@withLock true
        val stored = store.tailscaleRequest()
        val here = wanted()
        val request = if (stored != null && !stored.confirmed) {
            stored
        } else {
            val drifted = here != null && here != actual && (stored == null || stored.on == here)
            if (!drifted) return@withLock true
            TailscaleRequest(here!!, clock())
        }
        val word = if (request.on) "on" else "off"
        // Only just asked: give Tailscale time to act before calling it missed.
        val justAsked = request.tries == 0 && request === stored && clock() - request.atMillis < SETTLE_MS
        if (actual == request.on || (justAsked && waitFor(request.on))) {
            store.replaceTailscaleRequest(stored, request.copy(confirmed = true))
            return@withLock true
        }
        // Given up on, unless this place still wants it: then keep trying quietly at each regular check.
        if (request.tries >= MAX_TRIES && here != request.on) return@withLock true

        try {
            controller.setConnected(request.on)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Switching Tailscale failed: ${e.message}")
        }
        val worked = waitFor(request.on)
        val next = request.copy(confirmed = worked, tries = request.tries + 1)
        if (!store.replaceTailscaleRequest(stored, next)) return@withLock false // asked for something else meanwhile
        if (worked) {
            log(true, "Tailscale was still ${if (request.on) "off" else "on"}, turned it $word")
        } else if (next.tries == MAX_TRIES) {
            log(false, "Tailscale didn't turn $word after $MAX_TRIES tries")
            notifyFailed()
        }
        worked || next.tries >= MAX_TRIES
    }

    private suspend fun waitFor(on: Boolean): Boolean {
        repeat(WAIT_SECONDS) {
            if (controller.isConnected() == on) return true
            pause(1_000)
        }
        return controller.isConnected() == on
    }

    companion object {
        const val MAX_TRIES = 3
        private const val WAIT_SECONDS = 10
        private const val SETTLE_MS = 15_000L
        private const val TAG = "TailscaleKeeper"
        private const val WORK_NAME = "tailscale_confirm"

        /** Checks a switch that was just asked for, once Tailscale has had time to act on it. */
        fun checkSoon(context: Context) {
            val request = OneTimeWorkRequestBuilder<TailscaleConfirmWorker>()
                .setInitialDelay(20, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

class TailscaleConfirmWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val done = (applicationContext as RoutinesApp).container.tailscaleKeeper.check()
        if (done || runAttemptCount >= 5) Result.success() else Result.retry()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("TailscaleConfirmWorker", "Checking Tailscale failed", e)
        if (runAttemptCount >= 5) Result.failure() else Result.retry()
    }
}
