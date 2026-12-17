package dev.lilrajoo.routines.update

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.lilrajoo.routines.BuildConfig
import dev.lilrajoo.routines.MainActivity
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.notifications.NotificationChannels
import dev.lilrajoo.routines.notifications.ensureUpdates
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Daily check: notifies once per new version; a tap opens About with the update dialog. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as RoutinesApp).container
        if (!container.settings.autoUpdateCheck.first()) return Result.success()
        val result = UpdateClient.check(BuildConfig.VERSION_NAME)
        if (result is CheckResult.Available) {
            val tag = result.info.tag
            if (container.settings.lastNotifiedUpdate.first() != tag && postNotification(applicationContext, result.info)) {
                container.settings.setLastNotifiedUpdate(tag)
            }
        }
        return Result.success()
    }
}

object UpdateScheduler {
    private const val TAG = "UpdateScheduler"
    private const val WORK_NAME = "daily_update_check"
    private const val NOTIFICATION_ID = 5003

    internal fun notificationId() = NOTIFICATION_ID

    fun enable(context: Context) {
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun disable(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    fun apply(context: Context, enabled: Boolean) {
        try {
            if (enabled) enable(context) else disable(context)
        } catch (e: Exception) {
            Log.e(TAG, "Scheduling the update check failed", e)
        }
    }
}

/** True when the notification was posted (so the version counts as notified). */
private fun postNotification(context: Context, info: UpdateInfo): Boolean {
    if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        return false
    }
    NotificationChannels.ensureUpdates(context)
    val tap = Intent(context, MainActivity::class.java)
        .putExtra("open", "about")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    val pending = PendingIntent.getActivity(
        context,
        UpdateScheduler.notificationId(),
        tap,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val notification = Notification.Builder(context, NotificationChannels.UPDATES)
        .setSmallIcon(android.R.drawable.stat_sys_download_done)
        .setContentTitle("Routines v${info.version} is available")
        .setContentText("Tap to update, or see what's new")
        .setContentIntent(pending)
        .addAction(
            Notification.Action.Builder(
                null,
                "See changelog",
                PendingIntent.getActivity(
                    context,
                    UpdateScheduler.notificationId() + 1,
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(changelogUrl(info))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            ).build(),
        )
        .setAutoCancel(true)
        .build()
    context.getSystemService(NotificationManager::class.java).notify(UpdateScheduler.notificationId(), notification)
    return true
}
