package dev.lilrajoo.routines.places

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Task
import dev.lilrajoo.routines.data.PlaceDao
import dev.lilrajoo.routines.data.Settings
import dev.lilrajoo.routines.water.prunePlaceIds
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** Registers one geofence per area; request id is "$placeId:$areaId". */
/** How late Play services may report entering or leaving a place; 0 (the default) costs the most battery. */
internal const val GEOFENCE_RESPONSIVENESS_MS = 2 * 60_000

class GeofenceManager(
    context: Context,
    private val placeDao: PlaceDao,
    private val settings: Settings,
) {
    private val appContext = context.applicationContext
    private val client = LocationServices.getGeofencingClient(appContext)

    private val pendingIntent: PendingIntent by lazy {
        // Geofencing needs a mutable PendingIntent so Play Services can add the event extras.
        PendingIntent.getBroadcast(
            appContext,
            0,
            Intent(appContext, GeofenceReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    /** False after Android dropped the geofences (location switched off) or setting them failed. */
    @Volatile
    var registered = false
        internal set

    /** Replaces all registered geofences with the current areas. Never throws for missing permission. */
    suspend fun registerAll() {
        try {
            val areas = placeDao.areas()
            val existing = areas.groupBy({ it.placeId }, { it.id }).mapValues { it.value.toSet() }
            settings.updateInsidePlaceAreas { pruneInside(it, existing) }
            val placeIds = placeDao.places().map { it.id }.toSet()
            settings.updateWaterPlaceIds { prunePlaceIds(it, placeIds) }
            registered = false
            client.removeGeofences(pendingIntent).await()
            val geofences = areas.map { area ->
                Geofence.Builder()
                    .setRequestId("${area.placeId}:${area.id}")
                    .setCircularRegion(area.lat, area.lng, area.radiusM)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                    // Lets Play services batch location checks instead of watching constantly: arriving or
                    // leaving is noticed up to this late, for much less battery.
                    .setNotificationResponsiveness(GEOFENCE_RESPONSIVENESS_MS)
                    .build()
            }
            if (geofences.isEmpty()) {
                registered = true
                return
            }
            val request = GeofencingRequest.Builder()
                // EXIT too, so an area we still think we are inside (reboot, moved area) gets corrected.
                .setInitialTrigger(
                    GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_EXIT,
                )
                .addGeofences(geofences)
                .build()
            client.addGeofences(request, pendingIntent).await()
            registered = true
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot register geofences, location permission missing: ${e.message}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cannot register geofences: ${e.message}")
        }
    }

    suspend fun unregisterAll() {
        try {
            client.removeGeofences(pendingIntent).await()
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot unregister geofences: ${e.message}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cannot unregister geofences: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "GeofenceManager"
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
