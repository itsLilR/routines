package dev.lilrajoo.routines.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.alarms.ExactAlarms
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.data.toRule
import dev.lilrajoo.routines.engine.blocks.TIME_FORMAT
import dev.lilrajoo.routines.engine.blocks.TimeTrigger
import dev.lilrajoo.routines.modes.MODE_SLOTS
import dev.lilrajoo.routines.modes.modeAlarmTimes
import dev.lilrajoo.routines.modes.modeRequestCode
import dev.lilrajoo.routines.modes.modeRequestCodeInRange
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

/** One alarm per (enabled automation, time-trigger index); request code is 10_000 + rule id * 8 + index. */
object TimeTriggerScheduler {
    private const val TAG = "TimeTriggerScheduler"
    private const val EXTRA_RULE_ID = "ruleId"
    private const val EXTRA_INDEX = "index"
    private const val EXTRA_MODE_ID = "modeId"
    private const val REQUEST_BASE = 10_000
    internal const val MAX_TIME_TRIGGERS = 8

    /** Arms every enabled time automation and cancels every other alarm slot of every existing rule. */
    suspend fun rearmAll(context: Context): Boolean {
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        var allOk = true
        val entities = container.ruleDao.all()
        // Battery-level triggers share this "something changed, re-arm" moment.
        dev.lilrajoo.routines.device.BatteryWatcher.refresh(appContext, container)
        // v0.7.1 armed one alarm at 10_000 + id; drop those first so they cannot double-fire or collide with new codes.
        for (entity in entities) cancelLegacy(appContext, entity.id)
        for (entity in entities) {
            // One rule failing must not stop the others from being armed.
            try {
                rearm(appContext, container, entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Arming rule '${entity.name}' failed", e)
                allOk = false
            }
        }
        if (!rearmModes(appContext, container)) allOk = false
        return allOk
    }

    /** Mode time triggers: slots 0..7 start, 8..15 end, request code [modeRequestCode]. */
    private suspend fun rearmModes(appContext: Context, container: AppContainer): Boolean {
        var allOk = true
        for (mode in container.modeDao.modes()) {
            if (!modeRequestCodeInRange(mode.id)) {
                Log.e(TAG, "Mode '${mode.name}' id ${mode.id} is too large for an alarm code; its time triggers are not armed")
                allOk = false
                continue
            }
            try {
                val times = modeAlarmTimes(mode)
                for (index in 0 until MODE_SLOTS) {
                    val pi = modePendingIntent(appContext, mode.id, index)
                    val time = times[index]
                    if (time == null) {
                        appContext.getSystemService(AlarmManager::class.java).cancel(pi)
                    } else {
                        val next = nextOccurrence(time, ZonedDateTime.now())
                        ExactAlarms.schedule(appContext, next.toInstant().toEpochMilli(), pi)
                        Log.i(TAG, "Mode ${mode.id} trigger $index armed for $next")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Arming mode '${mode.name}' failed", e)
                allOk = false
            }
        }
        return allOk
    }

    /** Cancels every alarm slot of a mode (call when deleting it). */
    fun cancelMode(context: Context, modeId: Long) {
        val appContext = context.applicationContext
        val alarms = appContext.getSystemService(AlarmManager::class.java)
        for (index in 0 until MODE_SLOTS) alarms.cancel(modePendingIntent(appContext, modeId, index))
    }

    private fun modePendingIntent(context: Context, modeId: Long, index: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        modeRequestCode(modeId, index),
        Intent(context, TimeTriggerReceiver::class.java).putExtra(EXTRA_MODE_ID, modeId).putExtra(EXTRA_INDEX, index),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun modeIdOf(intent: Intent): Long = intent.getLongExtra(EXTRA_MODE_ID, -1L)

    /** [rearmAll] for UI callers: never throws (except cancellation); false when something failed. */
    suspend fun rearmAllSafely(context: Context): Boolean = try {
        rearmAll(context)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Re-arming time rules failed", e)
        false
    }

    /** The "time" of each time trigger of [entity], in trigger order, or empty if it should not be armed. */
    internal fun timesOf(entity: RuleEntity, container: AppContainer): List<LocalTime> {
        if (!entity.enabled || entity.kind != RuleKind.AUTOMATION.name) return emptyList()
        return try {
            entity.toRule(container.registry).triggers
                .filter { it.id == TimeTrigger.ID }
                .mapNotNull { it.config["time"]?.let { t -> LocalTime.parse(t, TIME_FORMAT) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Rule '${entity.name}' has an unusable time trigger: ${e.message}")
            emptyList()
        }
    }

    private fun rearm(appContext: Context, container: AppContainer, entity: RuleEntity) {
        val times = timesOf(entity, container)
        if (times.size > MAX_TIME_TRIGGERS) {
            Log.w(TAG, "Rule '${entity.name}' has ${times.size} time triggers; only the first $MAX_TIME_TRIGGERS are armed")
        }
        for (index in 0 until MAX_TIME_TRIGGERS) {
            val time = times.getOrNull(index)
            if (time == null) cancel(appContext, entity.id, index) else arm(appContext, entity.id, index, time)
        }
    }

    /** Cancels every alarm slot of the rule. */
    fun cancel(context: Context, ruleId: Long) {
        val appContext = context.applicationContext
        for (index in 0 until MAX_TIME_TRIGGERS) cancel(appContext, ruleId, index)
    }

    private fun cancelLegacy(context: Context, ruleId: Long) {
        val legacy = PendingIntent.getBroadcast(
            context,
            REQUEST_BASE + ruleId.toInt(),
            Intent(context, TimeTriggerReceiver::class.java).putExtra(EXTRA_RULE_ID, ruleId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        context.getSystemService(AlarmManager::class.java).cancel(legacy)
    }

    private fun cancel(context: Context, ruleId: Long, index: Int) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, ruleId, index))
    }

    private fun arm(context: Context, ruleId: Long, index: Int, time: LocalTime) {
        val next = nextOccurrence(time, ZonedDateTime.now())
        val trigger = next.toInstant().toEpochMilli()
        ExactAlarms.schedule(context, trigger, pendingIntent(context, ruleId, index))
        Log.i(TAG, "Rule $ruleId trigger $index armed for $next")
    }

    internal fun requestCode(ruleId: Long, index: Int): Int = REQUEST_BASE + (ruleId * MAX_TIME_TRIGGERS + index).toInt()

    private fun pendingIntent(context: Context, ruleId: Long, index: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode(ruleId, index),
        Intent(context, TimeTriggerReceiver::class.java).putExtra(EXTRA_RULE_ID, ruleId).putExtra(EXTRA_INDEX, index),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun ruleIdOf(intent: Intent): Long = intent.getLongExtra(EXTRA_RULE_ID, -1L)

    internal fun indexOf(intent: Intent): Int = intent.getIntExtra(EXTRA_INDEX, 0)
}

class TimeTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val modeId = TimeTriggerScheduler.modeIdOf(intent)
        if (modeId >= 0) {
            onModeAlarm(context, modeId, TimeTriggerScheduler.indexOf(intent))
            return
        }
        val ruleId = TimeTriggerScheduler.ruleIdOf(intent)
        if (ruleId < 0) return
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    val entity = container.ruleDao.byId(ruleId)
                    val time = entity?.let { TimeTriggerScheduler.timesOf(it, container) }
                        ?.getOrNull(TimeTriggerScheduler.indexOf(intent))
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

    private fun onModeAlarm(context: Context, modeId: Long, index: Int) {
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    val time = container.modeDao.byId(modeId)?.let { modeAlarmTimes(it)[index] }
                    if (time != null) container.modeManager.onEvent(Event.TimeTick(time), onlyModeId = modeId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("TimeTriggerReceiver", "Running mode $modeId time trigger failed", e)
                }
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
