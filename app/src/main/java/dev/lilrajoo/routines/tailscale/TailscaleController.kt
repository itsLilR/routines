package dev.lilrajoo.routines.tailscale

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

interface TailscaleController {
    fun isInstalled(): Boolean
    fun setConnected(on: Boolean)

    /** Whether a VPN looks active right now (Tailscale exposes no state API); null when unknown. */
    fun isConnected(): Boolean? = null
}

object TailscaleIntents {
    const val PACKAGE = "com.tailscale.ipn"
    const val RECEIVER = "com.tailscale.ipn.IPNReceiver"

    // Pending device verification (Task 5, Step 1).
    const val CONNECT = "com.tailscale.ipn.CONNECT_VPN"
    const val DISCONNECT = "com.tailscale.ipn.DISCONNECT_VPN"
}

class AndroidTailscaleController(context: Context) : TailscaleController {
    private val appContext = context.applicationContext

    override fun isInstalled(): Boolean = try {
        appContext.packageManager.getPackageInfo(TailscaleIntents.PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    override fun isConnected(): Boolean? {
        val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
        // Any network, not just the active one: Tailscale can be up without carrying this app's own traffic.
        @Suppress("DEPRECATION")
        return cm.allNetworks.any {
            cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
        }
    }

    override fun setConnected(on: Boolean) {
        val intent = Intent(if (on) TailscaleIntents.CONNECT else TailscaleIntents.DISCONNECT)
            .setClassName(TailscaleIntents.PACKAGE, TailscaleIntents.RECEIVER)
        appContext.sendBroadcast(intent)
    }
}
