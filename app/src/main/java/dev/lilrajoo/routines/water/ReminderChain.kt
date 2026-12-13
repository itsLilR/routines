package dev.lilrajoo.routines.water

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Records the reminder event, then schedules the next reminder. Each step is isolated, so a failure
 * to record (for example a full disk) can never stop the chain; cancellation is still rethrown.
 */
suspend fun recordThenSchedule(
    record: suspend () -> Unit,
    schedule: suspend () -> Unit,
    onError: (String, Exception) -> Unit = { _, _ -> },
) {
    try {
        record()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError("Recording the water event failed", e)
    }
    try {
        schedule()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError("Scheduling the next water reminder failed", e)
    }
}

/**
 * Serialises read-compute-set sequences. Every writer stores the last event before it schedules, so
 * whichever scheduling call runs last sees the newest event and wins.
 */
class ScheduleGate {
    private val mutex = Mutex()

    suspend fun <T> exclusive(block: suspend () -> T): T = mutex.withLock { block() }
}
