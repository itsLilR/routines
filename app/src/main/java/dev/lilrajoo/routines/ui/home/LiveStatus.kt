package dev.lilrajoo.routines.ui.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.os.BatteryManager
import android.util.Log
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.system.Ringer
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** What the Home "Right now" cards show. Null fields are unknown. */
data class LiveStatus(
    val batteryPct: Int?,
    val charging: Boolean,
    val wifiName: String?,
    val placeName: String?,
    val locationOn: Boolean,
    val vpnOn: Boolean,
    val ringer: Ringer?,
    val waterMl: Int,
    val waterGoalMl: Int,
    /** False when network state can't be watched; Wi-Fi and VPN are then unknown. */
    val networkKnown: Boolean = true,
    /** On Wi-Fi; [wifiName] is null when Android hides the name. */
    val wifiConnected: Boolean = false,
)

/** The first place (in [places] order) the user is inside of, i.e. with a non-empty set of areas; else null. */
fun placeLabel(inside: Map<Long, Set<Long>>, places: List<PlaceEntity>): String? =
    places.firstOrNull { inside[it.id].orEmpty().isNotEmpty() }?.name

/** A displayable SSID, or null when Android hides it ("<unknown ssid>") or there is none. */
fun cleanSsid(raw: String?): String? {
    val s = raw?.removeSurrounding("\"")?.trim()
    return if (s.isNullOrEmpty() || s == WifiManagerUnknownSsid) null else s
}

private const val WifiManagerUnknownSsid = "<unknown ssid>"

/** "Last ran HH:mm ✓/✗" or "Never ran"; [time] formats the millis. */
fun lastRanLabel(millis: Long?, ok: Boolean?, time: (Long) -> String): String =
    if (millis == null) "Never ran" else "Last ran ${time(millis)} ${if (ok == false) "✗" else "✓"}"

private data class Battery(val pct: Int?, val charging: Boolean)
private data class Net(val wifi: Boolean, val ssid: String?, val vpn: Boolean, val known: Boolean = true)

private fun broadcasts(context: Context, vararg actions: String): Flow<Intent?> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) { trySend(intent) }
    }
    val filter = IntentFilter().apply { actions.forEach(::addAction) }
    // Sticky broadcasts (battery) come back from register; others start with null.
    val sticky = context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    trySend(sticky)
    awaitClose { context.unregisterReceiver(receiver) }
}.conflate()

private fun batteryFlow(context: Context): Flow<Battery> =
    broadcasts(context, Intent.ACTION_BATTERY_CHANGED).filterNotNull().map { intent ->
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else null
        Battery(pct, status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
    }

private fun networkFlow(context: Context): Flow<Net> = callbackFlow {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = mutableMapOf<Network, NetworkCapabilities>()
    fun emit() {
        val all = synchronized(caps) { caps.values.toList() }
        // A VPN (e.g. Tailscale) also reports TRANSPORT_WIFI for its underlying network but carries
        // VpnTransportInfo, so only a non-VPN network's WifiInfo has the SSID.
        val wifiNets = all.filter { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
        val wifi = wifiNets.firstOrNull { it.transportInfo is WifiInfo } ?: wifiNets.firstOrNull()
        val ssid = wifiNets.firstNotNullOfOrNull { cleanSsid((it.transportInfo as? WifiInfo)?.ssid) }
        trySend(Net(wifi != null, ssid, all.any { it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }))
    }
    // Location info is needed for the SSID; the app holds location permission.
    val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
        override fun onCapabilitiesChanged(network: Network, nc: NetworkCapabilities) {
            synchronized(caps) { caps[network] = nc }
            emit()
        }
        override fun onLost(network: Network) {
            synchronized(caps) { caps.remove(network) }
            emit()
        }
    }
    // Without NOT_VPN, VPN networks match too.
    val request = NetworkRequest.Builder().removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
    trySend(Net(false, null, false))
    try {
        cm.registerNetworkCallback(request, callback)
    } catch (e: Exception) {
        Log.e("LiveStatus", "Network callback failed", e)
        trySend(Net(false, null, false, known = false))
    }
    awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
}.conflate()

private fun locationFlow(context: Context): Flow<Boolean> {
    val lm = context.getSystemService(LocationManager::class.java)
    return broadcasts(context, LocationManager.PROVIDERS_CHANGED_ACTION).map { lm.isLocationEnabled }
}

private fun ringerFlow(context: Context, container: AppContainer): Flow<Ringer?> =
    broadcasts(context, AudioManager.RINGER_MODE_CHANGED_ACTION).map {
        try {
            container.systemControl.ringer()
        } catch (e: Exception) {
            Log.e("LiveStatus", "Reading the ringer failed", e)
            null
        }
    }

/** Live phone state for Home. Every receiver and callback is removed when collection stops. */
fun liveStatusFlow(context: Context, container: AppContainer): Flow<LiveStatus> {
    val app = context.applicationContext
    val device = combine(batteryFlow(app), networkFlow(app), locationFlow(app), ringerFlow(app, container)) { b, n, loc, r ->
        LiveStatus(
            batteryPct = b.pct, charging = b.charging,
            wifiName = if (n.wifi) n.ssid else null,
            wifiConnected = n.wifi,
            placeName = null, locationOn = loc, vpnOn = n.vpn, ringer = r,
            waterMl = 0, waterGoalMl = 0, networkKnown = n.known,
        )
    }
    val place = combine(container.settings.insidePlaceAreas, container.placeDao.observePlaces()) { inside, places ->
        placeLabel(inside, places)
    }
    val water = combine(container.waterRepository.todayTotalMl(), container.settings.goalMl) { ml, goal -> ml to goal }
    return combine(device, place, water) { d, p, (ml, goal) -> d.copy(placeName = p, waterMl = ml, waterGoalMl = goal) }
        .distinctUntilChanged()
}
