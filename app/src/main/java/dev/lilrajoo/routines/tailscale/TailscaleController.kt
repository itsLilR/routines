package dev.lilrajoo.routines.tailscale

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

interface TailscaleController {
    fun isInstalled(): Boolean
    fun setConnected(on: Boolean)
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

    override fun setConnected(on: Boolean) {
        val intent = Intent(if (on) TailscaleIntents.CONNECT else TailscaleIntents.DISCONNECT)
            .setClassName(TailscaleIntents.PACKAGE, TailscaleIntents.RECEIVER)
        appContext.sendBroadcast(intent)
    }
}
