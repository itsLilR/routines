package dev.lilrajoo.routines.device

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.engine.Event
import dev.lilrajoo.routines.system.AndroidPhoneState
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/** The event for the battery moving from [previous] to [current] percent, or null when nothing changed or nothing is known. */
fun batteryEvent(previous: Int?, current: Int?): Event.BatteryLevel? =
    if (previous == null || current == null || previous == current) null else Event.BatteryLevel(previous, current)

/** True when [json] (a stored block list) holds a battery-level trigger. */
fun usesBatteryTrigger(json: String): Boolean = json.contains("\"trigger.battery_")

/**
 * Battery-level triggers are checked every 15 minutes (the shortest period Android's WorkManager allows),
 * because Android doesn't deliver battery-level broadcasts to a stopped app. A crossing is caught by comparing
 * with the level seen last time, so a threshold can't be skipped over, only noticed up to 15 minutes late.
 */
object BatteryWatcher {
    private const val TAG = "BatteryWatcher"
    private const val WORK_NAME = "battery_level_watch"

    suspend fun check(context: Context, container: AppContainer) {
        val app = context.applicationContext
        val now = AndroidPhoneState(app, container.systemControl).batteryPct() ?: return
        val previous = container.settings.lastBatteryPct()
        if (previous == now) return // nothing changed: skip the write as well as the event
        container.settings.setLastBatteryPct(now)
        batteryEvent(previous, now)?.let { dispatchDeviceEvent(app, container, it) }
    }

    /** Starts or stops the periodic check depending on whether any enabled automation or any mode uses a battery trigger. */
    suspend fun refresh(context: Context, container: AppContainer) {
        val needed = try {
            container.ruleDao.enabled().any { usesBatteryTrigger(it.triggersJson) } ||
                container.modeDao.modes().any { usesBatteryTrigger(it.startTriggersJson) || usesBatteryTrigger(it.endTriggersJson) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Checking for battery triggers failed", e)
            return
        }
        val work = WorkManager.getInstance(context.applicationContext)
        if (needed) {
            val request = PeriodicWorkRequestBuilder<BatteryWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.NONE)
                .build()
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            work.cancelUniqueWork(WORK_NAME)
        }
    }
}

class BatteryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as RoutinesApp).container
        return try {
            BatteryWatcher.check(applicationContext, container)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("BatteryWorker", "Battery check failed", e)
            Result.retry()
        }
    }
}
