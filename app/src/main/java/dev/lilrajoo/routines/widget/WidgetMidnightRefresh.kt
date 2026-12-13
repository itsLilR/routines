package dev.lilrajoo.routines.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.glance.appwidget.updateAll
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** One minute after the next local midnight, in epoch millis. */
fun nextMidnightRefreshMillis(now: ZonedDateTime): Long =
    now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusMinutes(1).toInstant().toEpochMilli()

/** Keeps the widget from showing yesterday's total after midnight. Inexact on purpose. */
fun scheduleNextMidnight(context: Context) {
    val appContext = context.applicationContext
    val alarms = appContext.getSystemService(AlarmManager::class.java)
    val intent = Intent(appContext, WidgetRefreshReceiver::class.java)
    val pending = PendingIntent.getBroadcast(
        appContext, REQUEST_CODE, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    alarms.setAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        nextMidnightRefreshMillis(ZonedDateTime.now()),
        pending,
    )
}

private const val REQUEST_CODE = 1
private const val TAG = "WidgetMidnightRefresh"

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Re-arm first so a failed or cancelled update can't break the midnight chain.
                try {
                    scheduleNextMidnight(appContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Re-arming midnight refresh failed", e)
                }
                try {
                    WaterWidget().updateAll(appContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Midnight widget refresh failed", e)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
