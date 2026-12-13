package dev.lilrajoo.routines.places

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.water.WaterReminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Android wipes geofences and alarms on reboot and reinstall; put them back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                try {
                    container.geofenceManager.registerAll()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Re-registering geofences failed", e)
                }
                try {
                    WaterReminders.scheduleNext(appContext)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Re-scheduling water reminder failed", e)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
