package dev.lilrajoo.routines.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import dev.lilrajoo.routines.engine.blocks.PhoneState
import dev.lilrajoo.routines.ui.home.cleanSsid

class AndroidPhoneState(private val context: Context, private val control: SystemControl) : PhoneState {
    private fun battery(): Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    override fun batteryPct(): Int? {
        val i = battery() ?: return null
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) level * 100 / scale else null
    }

    override fun charging(): Boolean {
        val status = battery()?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun capabilities(): List<NetworkCapabilities> {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.mapNotNull { cm.getNetworkCapabilities(it) }
    }

    // A VPN also reports the Wi-Fi transport for its underlying network, so skip VPN networks.
    override fun wifiConnected() =
        capabilities().any { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }

    @Suppress("DEPRECATION")
    override fun wifiName(): String? =
        if (!wifiConnected()) null else cleanSsid(context.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid)

    override fun vpnOn() = capabilities().any { it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }

    override fun ringer(): Ringer? = try { control.ringer() } catch (e: Exception) { null }
}
