package dev.lilrajoo.routines.ui.places

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Pure map helpers for the place editor, kept free of Android/osmdroid types. */

data class LatLng(val lat: Double, val lng: Double)

/** Identity of the selected pin; the map recentres only when this changes. */
data class PinKey(val index: Int, val lat: Double, val lng: Double)

data class MapStart(val point: LatLng, val zoom: Double)

const val AREA_ZOOM = 16.0
const val WORLD_ZOOM = 3.0
const val MAX_LAT = 85.0
private const val EARTH_RADIUS_M = 6_371_008.8

fun shouldRecentre(last: PinKey?, current: PinKey?): Boolean = current != null && current != last

/** First area if any, else last known location, else a world view. */
fun initialCentre(firstArea: LatLng?, lastKnown: LatLng?): MapStart = when {
    firstArea != null -> MapStart(firstArea, AREA_ZOOM)
    lastKnown != null -> MapStart(lastKnown, AREA_ZOOM)
    else -> MapStart(LatLng(20.0, 0.0), WORLD_ZOOM)
}

fun clampLat(lat: Double): Double = lat.coerceIn(-MAX_LAT, MAX_LAT)

/** Closed ring of [segments] + 1 points [radiusM] metres from [centre]. */
fun circlePoints(centre: LatLng, radiusM: Double, segments: Int = 60): List<LatLng> {
    val d = radiusM / EARTH_RADIUS_M
    val lat1 = Math.toRadians(centre.lat)
    val lng1 = Math.toRadians(centre.lng)
    val ring = (0 until segments).map { i ->
        val brg = 2 * Math.PI * i / segments
        val lat2 = asin(sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(brg))
        val lng2 = lng1 + atan2(sin(brg) * sin(d) * cos(lat1), cos(d) - sin(lat1) * sin(lat2))
        LatLng(Math.toDegrees(lat2), Math.toDegrees(lng2))
    }
    return ring + ring.first()
}

fun distanceM(a: LatLng, b: LatLng): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLng = Math.toRadians(b.lng - a.lng)
    val h = sin(dLat / 2).let { it * it } +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).let { it * it }
    return 2 * EARTH_RADIUS_M * asin(sqrt(h))
}
