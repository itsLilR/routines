package dev.lilrajoo.routines.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.data.toRule
import dev.lilrajoo.routines.engine.blocks.TIME_FORMAT
import dev.lilrajoo.routines.engine.blocks.TimeTrigger
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Next moment at [time] strictly after [now]: today if still ahead, otherwise tomorrow. */
fun nextOccurrence(time: LocalTime, now: ZonedDateTime): ZonedDateTime {
    val today = now.with(time)
    return if (now.isBefore(today)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

/** One alarm per enabled rule with a `trigger.time`; request code is 10_000 + rule id. */
object TimeTriggerScheduler {
    private const val TAG = "TimeTriggerScheduler"
    private const val EXTRA_RULE_ID = "ruleId"
    private const val REQUEST_BASE = 10_000

    /** Arms every enabled time rule and cancels the alarm of every other existing rule. */
    suspend fun rearmAll(context: Context): Boolean {
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val alarms = appContext.getSystemService(AlarmManager::class.java)
        var allOk = true
        for (entity in container.ruleDao.all()) {
            // One rule failing must not stop the others from being armed.
            try {
                rearm(appContext, container, alarms, entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Arming rule '${entity.name}' failed", e)
                allOk = false
            }
        }
        return allOk
    }

    /** [rearmAll] for UI callers: never throws (except cancellation); false when something failed. */
    suspend fun rearmAllSafely(context: Context): Boolean = try {
        rearmAll(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Re-arming time rules failed", e)
        false
    }

    private fun rearm(appContext: Context, container: AppContainer, alarms: AlarmManager, entity: RuleEntity) {
        run {
            val time = if (entity.enabled && entity.triggerId == TimeTrigger.ID) {
                try {
                    entity.toRule(container.registry).trigger.config["time"]?.let { LocalTime.parse(it, TIME_FORMAT) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Rule '${entity.name}' has an unusable time trigger: ${e.message}")
                    null
                }
            } else {
                null
            }
            if (time == null) cancel(appContext, entity.id) else arm(appContext, alarms, entity.id, time)
        }
    }

    fun cancel(context: Context, ruleId: Long) {
        val appContext = context.applicationContext
        appContext.getSystemService(AlarmManager::class.java).cancel(pendingIntent(appContext, ruleId))
    }

    private fun arm(context: Context, alarms: AlarmManager, ruleId: Long, time: LocalTime) {
        val next = nextOccurrence(time, ZonedDateTime.now())
        val trigger = next.toInstant().toEpochMilli()
        val intent = pendingIntent(context, ruleId)
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, intent)
        }
        Log.i(TAG, "Rule $ruleId armed for $next")
    }

    private fun pendingIntent(context: Context, ruleId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_BASE + ruleId.toInt(),
        Intent(context, TimeTriggerReceiver::class.java).putExtra(EXTRA_RULE_ID, ruleId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun ruleIdOf(intent: Intent): Long = intent.getLongExtra(EXTRA_RULE_ID, -1L)
}

class TimeTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ruleId = TimeTriggerScheduler.ruleIdOf(intent)
        if (ruleId < 0) return
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    val entity = container.ruleDao.byId(ruleId)
                    val time = entity?.takeIf { it.enabled && it.triggerId == TimeTrigger.ID }
                        ?.toRule(container.registry)?.trigger?.config?.get("time")
                        ?.let { LocalTime.parse(it, TIME_FORMAT) }
                    if (time != null) {
                        container.engine.dispatch(
                            Event.TimeTick(time),
                            AndroidBlockContext(appContext, container.settings),
                            onlyRuleId = ruleId,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("TimeTriggerReceiver", "Running time rule $ruleId failed", e)
                }
                // Re-arm for the next day (also cancels the alarm if the rule is gone or disabled).
                try {
                    TimeTriggerScheduler.rearmAll(appContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("TimeTriggerReceiver", "Re-arming time rules failed", e)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
