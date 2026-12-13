package dev.lilrajoo.routines.water

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.RoutinesApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** The notification's Drank button. Always logs 250 ml. */
class DrankReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // Cancel first so a second tap on the same notification can't log twice.
                WaterNotifications.cancel(appContext)
                val container = (appContext as RoutinesApp).container
                container.waterRepository.logDrink(WaterNotifications.DRANK_ML)
                container.logEvent("Drank from notification", "Logged ${WaterNotifications.DRANK_ML} ml")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Logging drink failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "DrankReceiver"
    }
}
