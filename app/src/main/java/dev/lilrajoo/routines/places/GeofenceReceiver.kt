package dev.lilrajoo.routines.places

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.engine.AndroidBlockContext
import dev.lilrajoo.routines.engine.Event
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: return
        if (geofencingEvent.hasError()) {
            Log.w(TAG, "Geofencing error code ${geofencingEvent.errorCode}")
            if (shouldClearInsideOnError(geofencingEvent.errorCode)) {
                // Location was switched off: geofences are gone and EXITs will never arrive. Forget "inside";
                // registerAll on the next app start or resume puts the geofences back.
                val container = (context.applicationContext as RoutinesApp).container
                val pending = goAsync()
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        container.settings.updateInsidePlaceAreas { emptyMap() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Clearing inside state failed", e)
                    } finally {
                        pending.finish()
                    }
                }
            }
            return
        }
        val enter = when (geofencingEvent.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> true
            Geofence.GEOFENCE_TRANSITION_EXIT -> false
            else -> return
        }
        val ids = geofencingEvent.triggeringGeofences.orEmpty().mapNotNull { parseRequestId(it.requestId) }
        if (ids.isEmpty()) return

        val appContext = context.applicationContext
        val container = (appContext as RoutinesApp).container
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val tracker = PlaceStateTracker()
                for ((placeId, areaId) in ids) {
                    try {
                        var event: Event? = null
                        container.settings.updateInsidePlaceAreas { inside ->
                            val (next, e) =
                                if (enter) tracker.onAreaEnter(placeId, areaId, inside)
                                else tracker.onAreaExit(placeId, areaId, inside)
                            event = e
                            next
                        }
                        event?.let {
                            Log.i(TAG, "$it")
                            // Independent: a failing rule must not stop mode switching, and vice versa.
                            try {
                                container.engine.dispatch(it, AndroidBlockContext(appContext, container.settings))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Running rules for $it failed", e)
                            }
                            try {
                                container.modeManager.onEvent(it)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Switching modes for $it failed", e)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Handling geofence $placeId:$areaId failed", e)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Geofence handling failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    internal companion object {
        const val TAG = "GeofenceReceiver"

        /** "placeId:areaId" -> pair, or null when malformed. */
        fun parseRequestId(requestId: String): Pair<Long, Long>? {
            val parts = requestId.split(":")
            if (parts.size != 2) return null
            val placeId = parts[0].toLongOrNull() ?: return null
            val areaId = parts[1].toLongOrNull() ?: return null
            return placeId to areaId
        }
    }
}
