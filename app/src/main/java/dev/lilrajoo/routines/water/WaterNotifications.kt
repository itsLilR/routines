package dev.lilrajoo.routines.water

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dev.lilrajoo.routines.MainActivity
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.notifications.NotificationChannels
import dev.lilrajoo.routines.notifications.ensureWater
import java.util.Locale
import kotlinx.coroutines.flow.first

object WaterNotifications {
    const val NOTIFICATION_ID = 1001
    const val EXTRA_ML = "ml"
    const val DRANK_ML = 250

    /** Posts (or refreshes) the ongoing reminder. Does nothing when notifications aren't permitted. */
    suspend fun show(context: Context) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val container = (context.applicationContext as RoutinesApp).container
        val total = container.waterRepository.todayTotalMlNow()
        val goal = container.settings.goalMl.first()
        NotificationChannels.ensureWater(context)

        val drank = PendingIntent.getBroadcast(
            context,
            1,
            Intent(context, DrankReceiver::class.java).putExtra(EXTRA_ML, DRANK_ML),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(context, NotificationChannels.WATER)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Drink water")
            .setContentText("${litres(total)} of ${litres(goal)} today")
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    2,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .addAction(Notification.Action.Builder(null, "Drank", drank).build())
        requestPromotedOngoing(builder)
        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, builder.build())
    }

    /**
     * Live-update style on Android 16. The method is missing from the compileSdk 36.0 stubs, so it is
     * called reflectively; on any failure the notification stays an ordinary ongoing one.
     */
    private fun requestPromotedOngoing(builder: Notification.Builder) {
        if (Build.VERSION.SDK_INT < 36) return
        try {
            Notification.Builder::class.java
                .getMethod("setRequestPromotedOngoing", Boolean::class.javaPrimitiveType)
                .invoke(builder, true)
        } catch (e: Exception) {
            // Not available on this build; keep the plain ongoing notification.
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    internal fun litres(ml: Int): String = String.format(Locale.US, "%.1f L", ml / 1000.0)
}
