package dev.lilrajoo.routines.water

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.RoutinesApp
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import kotlinx.coroutines.flow.first

object WaterReminders {
    private const val TAG = "WaterReminders"

    /** Computes the next reminder time and (re)sets the single alarm, replacing any earlier one. */
    suspend fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        val settings = (appContext as RoutinesApp).container.settings
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        val last = settings.lastWaterEventMillis.first()?.let { Instant.ofEpochMilli(it).atZone(zone) }
        val next = WaterScheduler.nextReminder(
            now = now,
            lastEvent = last,
            windowStart = settings.windowStart.first(),
            windowEnd = settings.windowEnd.first(),
            random = Random.Default,
        )
        val alarms = appContext.getSystemService(AlarmManager::class.java)
        val trigger = next.toInstant().toEpochMilli()
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, alarmIntent(appContext))
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, alarmIntent(appContext))
        }
        Log.i(TAG, "Next water reminder at $next")
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        appContext.getSystemService(AlarmManager::class.java).cancel(alarmIntent(appContext))
    }

    /** Posts the reminder notification immediately, ignoring the place gate. Debug aid. */
    suspend fun fireNow(context: Context) {
        WaterNotifications.show(context.applicationContext)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
