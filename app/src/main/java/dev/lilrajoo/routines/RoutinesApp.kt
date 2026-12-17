package dev.lilrajoo.routines

import android.app.Application
import android.util.Log
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import dev.lilrajoo.routines.notifications.NotificationChannels
import dev.lilrajoo.routines.notifications.ensureWater
import dev.lilrajoo.routines.update.UpdateScheduler
import dev.lilrajoo.routines.water.WaterReminders
import dev.lilrajoo.routines.widget.scheduleNextMidnight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class RoutinesApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        try {
            NotificationChannels.ensureWater(this)
        } catch (e: Exception) {
            Log.e("RoutinesApp", "Creating water channel failed", e)
        }
        container.backupManager.start(container.appScope)
        // MY_PACKAGE_REPLACED doesn't fire on first install, so make sure an alarm exists on every start.
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WaterReminders.scheduleNext(this@RoutinesApp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("RoutinesApp", "Scheduling water reminder failed", e)
            }
            try {
                // Geofences vanish when location is toggled and are re-added here; a stale "inside" is corrected.
                container.geofenceManager.registerAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("RoutinesApp", "Registering geofences failed", e)
            }
            try {
                scheduleNextMidnight(this@RoutinesApp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("RoutinesApp", "Scheduling widget midnight refresh failed", e)
            }
            dev.lilrajoo.routines.modes.startModeSurfaceRefresh(this@RoutinesApp, container)
            dev.lilrajoo.routines.shortcuts.startMacroSurfaceRefresh(this@RoutinesApp, container)
            try {
                container.modeManager.seedSleepIfEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("RoutinesApp", "Adding the Sleep mode failed", e)
            }
            try {
                TimeTriggerScheduler.rearmAll(this@RoutinesApp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("RoutinesApp", "Arming time triggers failed", e)
            }
            try {
                UpdateScheduler.apply(this@RoutinesApp, container.settings.autoUpdateCheck.first())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("RoutinesApp", "Scheduling the update check failed", e)
            }
        }
    }
}
