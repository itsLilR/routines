package dev.lilrajoo.routines.alarms

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.MainActivity

/** How a reminder alarm is scheduled: alarm-clock (never deferred) or inexact (fallback). */
enum class AlarmKind { ALARM_CLOCK, INEXACT }

/** Pure choice: alarm-clock alarms when exact alarms are allowed, inexact otherwise. */
fun alarmKind(canExact: Boolean): AlarmKind = if (canExact) AlarmKind.ALARM_CLOCK else AlarmKind.INEXACT

/**
 * Shared scheduling for reminders the user must get on time. On this phone, exact alarms
 * (`setExactAndAllowWhileIdle`) are deferred by up to 75% of the delay, while alarm-clock
 * alarms are not, so those are used whenever the app may schedule exact alarms.
 */
object ExactAlarms {
    private const val TAG = "ExactAlarms"
    private const val SHOW_REQUEST_CODE = 3
    private const val EXTRA_TAB = "tab"

    /** Schedules [operation] at [triggerAtMillis], replacing any earlier alarm with the same PendingIntent. */
    fun schedule(context: Context, triggerAtMillis: Long, operation: PendingIntent) {
        val appContext = context.applicationContext
        val alarms = appContext.getSystemService(AlarmManager::class.java)
        when (alarmKind(alarms.canScheduleExactAlarms())) {
            AlarmKind.ALARM_CLOCK -> try {
                alarms.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent(appContext)),
                    operation,
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm permission revoked; falling back to inexact", e)
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
            }
            AlarmKind.INEXACT -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    /** Opens the app on the Water tab when the status-bar alarm icon is tapped. */
    private fun showIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        SHOW_REQUEST_CODE,
        Intent(context, MainActivity::class.java).putExtra(EXTRA_TAB, "water"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
