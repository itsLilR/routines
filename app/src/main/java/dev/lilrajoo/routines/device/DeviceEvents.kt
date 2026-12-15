package dev.lilrajoo.routines.device

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.engine.AndroidBlockContext
import dev.lilrajoo.routines.engine.Event
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "DeviceEvents"

/** Runs automations and modes for [event]; one failing never stops the other. */
suspend fun dispatchDeviceEvent(context: Context, container: AppContainer, event: Event) {
    Log.i(TAG, "$event")
    try {
        container.engine.dispatch(event, AndroidBlockContext(context, container.settings))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Running rules for $event failed", e)
    }
    try {
        container.modeManager.onEvent(event)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Switching modes for $event failed", e)
    }
}

/** Bluetooth connect / disconnect. The device name needs the Nearby devices permission; without it only "any device" matches. */
class BluetoothEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val connected = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        val name = if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            try { device?.name } catch (e: SecurityException) { null }
        } else null
        val event = if (connected) Event.BluetoothConnected(name) else Event.BluetoothDisconnected(name)
        val app = context.applicationContext as RoutinesApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                dispatchDeviceEvent(app, app.container, event)
            } finally {
                pending.finish()
            }
        }
    }
}
