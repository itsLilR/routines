package dev.lilrajoo.routines.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.water.WaterReminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Debug builds only: `adb shell am broadcast -a dev.lilrajoo.routines.debug.FIRE_REMINDER -p dev.lilrajoo.routines`. */
class FireReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WaterReminders.fireNow(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FireReminderReceiver", "fireNow failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}
