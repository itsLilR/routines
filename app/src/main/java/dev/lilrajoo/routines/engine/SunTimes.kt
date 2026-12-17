package dev.lilrajoo.routines.engine

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Sunrise and sunset from the NOAA solar equations: offline, accurate to a minute or two away from the poles.
 * Pure, so it is unit tested.
 */
object SunTimes {
    /** Sun's centre 0.833° below the horizon: refraction plus the sun's radius, the usual sunrise definition. */
    private const val ZENITH_DEG = 90.833

    /**
     * When the sun rises ([sunrise] true) or sets on [date] at [lat], [lng], in [zone]. Null when it doesn't that
     * day (polar night or midnight sun).
     */
    fun event(date: LocalDate, lat: Double, lng: Double, zone: ZoneId, sunrise: Boolean): ZonedDateTime? {
        val gamma = 2 * Math.PI / 365 * (date.dayOfYear - 1)
        val eqTime = 229.18 * (
            0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma)
            )
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val latRad = Math.toRadians(lat)
        val cosHa = cos(Math.toRadians(ZENITH_DEG)) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl)
        if (cosHa > 1 || cosHa < -1) return null
        val ha = Math.toDegrees(acos(cosHa))
        val utcMinutes = 720 - 4 * (if (sunrise) lng + ha else lng - ha) - eqTime
        return date.atStartOfDay(ZoneOffset.UTC)
            .plusSeconds((utcMinutes * 60).toLong())
            .withZoneSameInstant(zone)
    }
}
