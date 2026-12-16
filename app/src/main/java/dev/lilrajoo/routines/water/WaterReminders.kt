package dev.lilrajoo.routines.water

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.alarms.ExactAlarms
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import kotlinx.coroutines.flow.first

object WaterReminders {
    private const val TAG = "WaterReminders"

    /** Process-wide: onCreate, receivers, the widget and settings all call scheduleNext. */
    private val gate = ScheduleGate()

    /** Computes the next reminder time and (re)sets the single alarm, replacing any earlier one. */
    suspend fun scheduleNext(context: Context) {
        gate.exclusive { scheduleNextLocked(context) }
    }

    private suspend fun scheduleNextLocked(context: Context) {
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
            minGap = java.time.Duration.ofMinutes(settings.reminderMinGapMin.first().toLong()),
            maxExtra = java.time.Duration.ofMinutes(settings.reminderExtraMin.first().toLong()),
            random = Random.Default,
        )
        val trigger = next.toInstant().toEpochMilli()
        ExactAlarms.schedule(appContext, trigger, alarmIntent(appContext))
        Log.i(TAG, "Next water reminder at $next")
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        appContext.getSystemService(AlarmManager::class.java).cancel(alarmIntent(appContext))
    }

    /** Posts the reminder notification immediately, ignoring the place gate. Debug aid. */
    suspend fun fireNow(context: Context, test: Boolean = false) {
        WaterNotifications.show(context.applicationContext, test)
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
