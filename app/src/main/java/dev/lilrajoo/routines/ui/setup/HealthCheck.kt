package dev.lilrajoo.routines.ui.setup

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import dev.lilrajoo.routines.notifications.NotificationChannels
import dev.lilrajoo.routines.notifications.ensureWater
import dev.lilrajoo.routines.water.WaterReminders
import dev.lilrajoo.routines.widget.scheduleNextMidnight
import kotlin.coroutines.cancellation.CancellationException

// ---- Pure core (JVM-tested) -------------------------------------------------------------

object HealthIds {
    const val NOTIFICATIONS = "notifications"
    const val POPUP = "popup"
    const val FINE_LOCATION = "fine_location"
    const val BACKGROUND_LOCATION = "background_location"
    const val EXACT_ALARMS = "exact_alarms"
    const val BATTERY = "battery"
    const val COLOROS_AUTOSTART = "coloros_autostart"
}

data class PermissionSnapshot(
    val notifications: Boolean,
    /** The water channel is allowed to show pop-up (heads-up) banners. */
    val popupAllowed: Boolean,
    val fineLocation: Boolean,
    val backgroundLocation: Boolean,
    val exactAlarms: Boolean,
    val batteryUnrestricted: Boolean,
    val colorOsAutostartConfirmed: Boolean,
)

data class HealthStatus(
    val id: String,
    val label: String,
    val ok: Boolean,
    /** Required items gate the setup "Done" button; the rest are recommended. */
    val required: Boolean,
)

fun healthItems(s: PermissionSnapshot): List<HealthStatus> = listOf(
    HealthStatus(HealthIds.NOTIFICATIONS, "Notifications", s.notifications, required = true),
    HealthStatus(HealthIds.POPUP, "Pop-up notifications", s.popupAllowed, required = false),
    HealthStatus(HealthIds.FINE_LOCATION, "Precise location", s.fineLocation, required = true),
    // Background location is only grantable after fine location, so it cannot be ok without it.
    HealthStatus(
        HealthIds.BACKGROUND_LOCATION,
        "Location all the time",
        s.fineLocation && s.backgroundLocation,
        required = true,
    ),
    HealthStatus(HealthIds.EXACT_ALARMS, "Exact alarms", s.exactAlarms, required = true),
    HealthStatus(HealthIds.BATTERY, "Unrestricted battery", s.batteryUnrestricted, required = true),
    HealthStatus(
        HealthIds.COLOROS_AUTOSTART,
        "ColorOS auto-start and background activity",
        s.colorOsAutostartConfirmed,
        required = false,
    ),
)

fun allRequiredOk(items: List<HealthStatus>): Boolean = items.all { !it.required || it.ok }

fun missingRequired(items: List<HealthStatus>): List<HealthStatus> = items.filter { it.required && !it.ok }

/** Re-arm only when required items went from missing to all ok; the first reading (null) never counts. */
fun shouldRearm(prev: Boolean?, now: Boolean): Boolean = prev == false && now

// ---- Android shell ----------------------------------------------------------------------

private const val TAG = "HealthCheck"

private fun granted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

fun readSnapshot(context: Context, colorOsAutostartConfirmed: Boolean): PermissionSnapshot {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val power = context.getSystemService(PowerManager::class.java)
    val nm = context.getSystemService(NotificationManager::class.java)
    NotificationChannels.ensureWater(context)
    return PermissionSnapshot(
        notifications = granted(context, Manifest.permission.POST_NOTIFICATIONS),
        popupAllowed = nm.getNotificationChannel(NotificationChannels.WATER)?.importance
            ?.let { it >= NotificationManager.IMPORTANCE_HIGH } ?: false,
        fineLocation = granted(context, Manifest.permission.ACCESS_FINE_LOCATION),
        backgroundLocation = granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION),
        exactAlarms = alarms.canScheduleExactAlarms(),
        batteryUnrestricted = power.isIgnoringBatteryOptimizations(context.packageName),
        colorOsAutostartConfirmed = colorOsAutostartConfirmed,
    )
}

private fun packageUri(context: Context): Uri = Uri.parse("package:${context.packageName}")

fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))

/**
 * Settings-page intent for items fixed outside a runtime permission dialog; null for items
 * that use the permission launcher (notifications, fine and background location).
 */
fun settingsFixIntent(context: Context, id: String): Intent? = when (id) {
    HealthIds.EXACT_ALARMS -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context))
    HealthIds.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context))
    HealthIds.COLOROS_AUTOSTART -> appDetailsIntent(context)
    HealthIds.POPUP -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.WATER)
    else -> null
}

/** Starts [intent]; if no activity handles it, falls back to the app's details page. */
fun startSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "No activity for ${intent.action}; opening app details", e)
        try {
            context.startActivity(appDetailsIntent(context))
        } catch (e2: ActivityNotFoundException) {
            Log.e(TAG, "App details page unavailable", e2)
        }
    }
}

/** Re-registers geofences and alarms; run once the permissions they need are granted. Never throws. */
suspend fun rearmEverything(context: Context, container: AppContainer) {
    val appContext = context.applicationContext
    try {
        container.geofenceManager.registerAll()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Re-registering geofences failed", e)
    }
    try {
        WaterReminders.scheduleNext(appContext)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Re-scheduling water reminder failed", e)
    }
    try {
        scheduleNextMidnight(appContext)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Re-arming widget midnight refresh failed", e)
    }
    TimeTriggerScheduler.rearmAllSafely(appContext)
}

/** Current health items plus a way to force a re-read; also re-reads on every ON_RESUME. */
class HealthState(val items: List<HealthStatus>, val refresh: () -> Unit)

@Composable
fun rememberHealthState(container: AppContainer): HealthState {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    val confirmed by container.settings.colorOsAutostartConfirmed.collectAsState(initial = false)

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val items = remember(tick, confirmed) { healthItems(readSnapshot(context, confirmed)) }
    return HealthState(items) { tick++ }
}
