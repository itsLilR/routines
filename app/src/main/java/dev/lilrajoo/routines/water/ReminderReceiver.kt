package dev.lilrajoo.routines.water

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.RoutinesApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** The reminder alarm fired: gate on place, notify, record the event, schedule the next one. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    val places = container.settings.waterPlaceIds.first()
                    val inside = container.settings.insidePlaceAreas.first()
                    if (shouldRemind(places, inside)) WaterNotifications.show(appContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Posting water reminder failed", e)
                } finally {
                    // Always record the event and reschedule, or one posting failure ends all reminders.
                    container.settings.setLastWaterEventMillis(System.currentTimeMillis())
                    WaterReminders.scheduleNext(appContext)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Water reminder handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "ReminderReceiver"
    }
}
