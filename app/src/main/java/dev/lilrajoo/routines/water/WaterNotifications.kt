package dev.lilrajoo.routines.water

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import dev.lilrajoo.routines.MainActivity
import dev.lilrajoo.routines.R
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.notifications.NotificationChannels
import dev.lilrajoo.routines.notifications.ensureWater
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

object WaterNotifications {
    const val NOTIFICATION_ID = 1001
    const val EXTRA_ML = "ml"
    const val DRANK_ML = 250
    private const val TAG = "WaterNotifications"
    private const val TITLE = "Drink water"
    private const val DRANK_LABEL = "Drank 250 ml"

    /** Posts (or refreshes) the ongoing reminder. Does nothing when notifications aren't permitted. */
    suspend fun show(context: Context, test: Boolean = false) {
        val container = (context.applicationContext as RoutinesApp).container
        val what = if (test) "Test water notification" else "Water reminder"
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            container.logEvent(what, "Not shown: notifications are not allowed", ok = false)
            return
        }
        val total = container.waterRepository.todayTotalMlNow()
        val goal = container.settings.goalMl.first()
        NotificationChannels.ensureWater(context)

        val drank = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, DrankReceiver::class.java).putExtra(EXTRA_ML, DRANK_ML),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val body = reminderBody(
            total,
            goal,
            java.time.LocalTime.now(),
            container.settings.windowStart.first(),
            container.settings.windowEnd.first(),
        )
        val tap = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("tab", "water"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val action = Notification.Action.Builder(null, DRANK_LABEL, drank).build()
        val mode = notificationMode(container.settings.liveCardEnabled.first(), canPostPromoted(context))

        val builder = Notification.Builder(context, NotificationChannels.WATER)
            .setSmallIcon(R.drawable.ic_stat_water)
            .setContentTitle(TITLE)
            .setContentText(body)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(tap)
            // Do not leave yesterday's total on the lock screen overnight.
            .setTimeoutAfter(
                ongoingTimeoutMillis(ZonedDateTime.now(), container.settings.windowEnd.first()),
            )
        when (mode) {
            NotificationMode.BIG_BUTTON -> {
                // Collapsed is height-capped, so it gets a compact row; big and heads-up get the full-width button.
                fun views(layout: Int) = RemoteViews(context.packageName, layout).apply {
                    setTextViewText(R.id.title, TITLE)
                    setTextViewText(R.id.body, body)
                    setOnClickPendingIntent(R.id.drank, drank)
                }
                val full = views(R.layout.notification_water)
                builder.setStyle(Notification.DecoratedCustomViewStyle())
                    .setCustomContentView(views(R.layout.notification_water_compact))
                    .setCustomBigContentView(full)
                    .setCustomHeadsUpContentView(full)
            }
            NotificationMode.LIVE_CARD -> {
                builder.setStyle(Notification.BigTextStyle().bigText(body)).addAction(action)
                val ok = requestPromotedOngoing(builder)
                Log.i(TAG, "promotion requested=$ok")
            }
        }
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, builder.build())
        container.logEvent(what, "Shown: $body")
    }

    /**
     * Live-update style on Android 16. The method is missing from the compileSdk 36.0 stubs, so it is
     * called reflectively; returns whether the request was made.
     */
    private fun requestPromotedOngoing(builder: Notification.Builder): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return try {
            Notification.Builder::class.java
                .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                .invoke(builder, true)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

}
