package dev.lilrajoo.routines.places

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.data.AreaEntity
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the phone is, give or take [accuracyM] metres. */
data class Fix(val lat: Double, val lng: Double, val accuracyM: Float)

/** An area whose stored inside / outside state is wrong. */
data class AreaCorrection(val placeId: Long, val areaId: Long, val inside: Boolean)

/** Extra metres past the edge before a fix counts as outside, so standing near the edge never flips back and forth. */
private const val EDGE_M = 50.0

/** Great-circle distance in metres. */
fun metresBetween(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
    return 2 * 6_371_000.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

/** True inside, false outside, null when [fix] is too rough or too close to the edge to say. */
fun isInside(fix: Fix, lat: Double, lng: Double, radiusM: Float): Boolean? {
    val distance = metresBetween(fix.lat, fix.lng, lat, lng)
    return when {
        distance <= radiusM && fix.accuracyM <= maxOf(radiusM, 100f) -> true
        distance - fix.accuracyM > radiusM + EDGE_M -> false
        else -> null
    }
}

/** The areas where [inside] (place id -> area ids) disagrees with [fix]; leaving comes before arriving. */
fun areaCorrections(fix: Fix, areas: List<AreaEntity>, inside: Map<Long, Set<Long>>): List<AreaCorrection> =
    areas.mapNotNull { area ->
        val now = isInside(fix, area.lat, area.lng, area.radiusM) ?: return@mapNotNull null
        val stored = area.id in inside[area.placeId].orEmpty()
        if (now == stored) null else AreaCorrection(area.placeId, area.id, now)
    }.sortedBy { it.inside }

/** True when [json] (a stored block list) depends on being at, arriving at or leaving a place. */
fun usesPlaceBlock(json: String): Boolean =
    json.contains("\"trigger.arrive_place\"") || json.contains("\"trigger.leave_place\"") || json.contains("\"condition.in_place\"")

/**
 * Safety net for geofences. Android drops them whenever location is switched off and sometimes reports an arrival
 * late or never, so about every 15 minutes (the shortest period WorkManager allows) this compares the places
 * Routines thinks you are in with a fresh location, and runs any arrival or departure that was missed.
 */
object PlaceWatcher {
    private const val TAG = "PlaceWatcher"
    private const val WORK_NAME = "place_watch"

    /** Corrects missed arrivals and departures, then checks Tailscale against the result. */
    suspend fun check(context: Context, container: AppContainer) {
        val app = context.applicationContext
        try {
            correctPlaces(app, container)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Checking places failed", e)
        }
        container.tailscaleKeeper.check()
    }

    private suspend fun correctPlaces(app: Context, container: AppContainer) {
        if (!isNeeded(container)) return
        if (app.getSystemService(LocationManager::class.java)?.isLocationEnabled != true) return
        // Location went off and on again since the geofences were set: put them back.
        if (!container.geofenceManager.registered) container.geofenceManager.registerAll()
        val fix = currentFix(app) ?: return
        for (c in areaCorrections(fix, container.placeDao.areas(), container.settings.insideNow())) {
            Log.i(TAG, "Missed ${if (c.inside) "arrival at" else "departure from"} area ${c.placeId}:${c.areaId}")
            applyAreaTransition(app, container, c.placeId, c.areaId, enter = c.inside)
        }
    }

    private suspend fun currentFix(app: Context): Fix? {
        val allowed = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            .all { app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (!allowed) return null
        // Balanced power uses Wi-Fi and cell towers rather than GPS.
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(60_000)
            .setDurationMillis(20_000)
            .build()
        // The Play services result is null when no location could be found in time.
        val location: android.location.Location? =
            LocationServices.getFusedLocationProviderClient(app).getCurrentLocation(request, null).await()
        return location?.let { Fix(it.latitude, it.longitude, it.accuracy) }
    }

    private suspend fun isNeeded(container: AppContainer): Boolean =
        container.ruleDao.enabled().any { usesPlaceBlock(it.triggersJson) || usesPlaceBlock(it.conditionsJson) } ||
            container.modeDao.modes().any { usesPlaceBlock(it.startTriggersJson) || usesPlaceBlock(it.endTriggersJson) }

    /** Starts or stops the regular check depending on whether anything enabled uses a place. */
    suspend fun refresh(context: Context, container: AppContainer) {
        val needed = try {
            isNeeded(container)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Checking for place blocks failed", e)
            return
        }
        val work = WorkManager.getInstance(context.applicationContext)
        if (needed) {
            val request = PeriodicWorkRequestBuilder<PlaceWorker>(15, TimeUnit.MINUTES).build()
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            work.cancelUniqueWork(WORK_NAME)
        }
    }
}

class PlaceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            PlaceWatcher.check(applicationContext, (applicationContext as RoutinesApp).container)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("PlaceWorker", "Place check failed", e)
        }
        return Result.success() // the next regular check is the retry
    }
}
