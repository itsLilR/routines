package dev.lilrajoo.routines.places

import dev.lilrajoo.routines.engine.Event

/**
 * Turns per-area geofence transitions into per-place Arrive/Leave events.
 * State is place id -> ids of that place's areas currently inside. Only the first
 * entry into a place and the last exit from it produce an event.
 */
class PlaceStateTracker {

    fun onAreaEnter(
        placeId: Long,
        areaId: Long,
        inside: Map<Long, Set<Long>>,
    ): Pair<Map<Long, Set<Long>>, Event?> {
        val areas = inside[placeId].orEmpty()
        if (areaId in areas) return inside to null
        val next = inside + (placeId to (areas + areaId))
        return next to if (areas.isEmpty()) Event.PlaceArrived(placeId) else null
    }

    fun onAreaExit(
        placeId: Long,
        areaId: Long,
        inside: Map<Long, Set<Long>>,
    ): Pair<Map<Long, Set<Long>>, Event?> {
        val areas = inside[placeId].orEmpty()
        if (areaId !in areas) return inside to null
        val remaining = areas - areaId
        return if (remaining.isEmpty()) {
            (inside - placeId) to Event.PlaceLeft(placeId)
        } else {
            (inside + (placeId to remaining)) to null
        }
    }
}

/** Keeps only (placeId, areaId) pairs that still exist; places left empty are dropped. Emits no events. */
fun pruneInside(
    inside: Map<Long, Set<Long>>,
    existing: Map<Long, Set<Long>>,
): Map<Long, Set<Long>> =
    inside.mapNotNull { (placeId, areas) ->
        val kept = areas.intersect(existing[placeId].orEmpty())
        if (kept.isEmpty()) null else placeId to kept
    }.toMap()

/** GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE: location was switched off, so Play Services dropped every geofence. */
private const val GEOFENCE_NOT_AVAILABLE = 1000

/** After that error the stored inside state can no longer be trusted, so it is cleared. */
fun shouldClearInsideOnError(errorCode: Int): Boolean = errorCode == GEOFENCE_NOT_AVAILABLE
