package dev.lilrajoo.routines.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import dev.lilrajoo.routines.tailscale.TailscaleIntents

/** Posts user-visible alerts. An interface so blocks can be tested on the JVM. */
interface AlertNotifier {
    fun notify(title: String, text: String)

    /** Tailscale could not be switched; the tap opens Tailscale, or its Play Store page if not installed. */
    fun tailscaleFailed(installed: Boolean)
}

object NotificationChannels {
    const val ALERTS = "alerts"
    const val WATER = "water_alerts"
    const val UPDATES = "updates"
    internal const val LEGACY_WATER = "water"

    fun ensureAlerts(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(ALERTS, "Alerts", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }
}

fun NotificationChannels.ensureWater(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    // The old channel had banners off; deleting it also cancels any notification still posted on it.
    if (nm.getNotificationChannel(NotificationChannels.LEGACY_WATER) != null) {
        nm.deleteNotificationChannel(NotificationChannels.LEGACY_WATER)
    }
    nm.createNotificationChannel(
        NotificationChannel(NotificationChannels.WATER, "Water reminders", NotificationManager.IMPORTANCE_HIGH),
    )
}

fun NotificationChannels.ensureUpdates(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
        NotificationChannel(NotificationChannels.UPDATES, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
    )
}

class AndroidAlertNotifier(context: Context) : AlertNotifier {
    private val appContext = context.applicationContext

    override fun notify(title: String, text: String) =
        post(NOTIFY_ID, title, text, null)

    override fun tailscaleFailed(installed: Boolean) {
        val tap = if (installed) {
            appContext.packageManager.getLaunchIntentForPackage(TailscaleIntents.PACKAGE)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${TailscaleIntents.PACKAGE}"))
        }
        post(TAILSCALE_ID, "Tailscale couldn't be switched \u2014 tap to open", "", tap)
    }

    private fun post(id: Int, title: String, text: String, tap: Intent?) {
        if (appContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationChannels.ensureAlerts(appContext)
        val builder = android.app.Notification.Builder(appContext, NotificationChannels.ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setAutoCancel(true)
        if (text.isNotEmpty()) builder.setContentText(text)
        if (tap != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    appContext,
                    id,
                    tap.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
        appContext.getSystemService(NotificationManager::class.java).notify(id, builder.build())
    }

    private companion object {
        const val TAILSCALE_ID = 5001
        const val NOTIFY_ID = 5002
    }
}
