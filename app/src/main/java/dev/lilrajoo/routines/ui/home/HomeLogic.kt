package dev.lilrajoo.routines.ui.home

import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.ui.theme.Accent
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Greeting for the hour of day (0–23). */
fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..23 -> "Good evening"
    else -> "Good night"
}

/** "Tuesday · at Home", or just the weekday when not at a place. */
fun homeSubtitle(day: DayOfWeek, place: String?): String {
    val name = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return if (place == null) name else "$name · at $place"
}

const val WIFI_NAME_HINT = "Android hides the network name unless Routines has precise location. Tap to allow it."

/** One "Right now" chip. [hint] is set when tapping the chip can explain or fix something. */
data class StatusChip(val label: String, val value: String, val accent: Accent, val hint: String? = null)

fun statusChips(s: LiveStatus): List<StatusChip> {
    val ringer = when (s.ringer) {
        Ringer.RING -> "Ring"
        Ringer.VIBRATE -> "Vibrate"
        Ringer.SILENT -> "Silent"
        null -> "Unknown"
    }
    val wifi = when {
        !s.networkKnown -> StatusChip("Wi-Fi", "Unavailable", Accent.NETWORK)
        s.wifiName != null -> StatusChip("Wi-Fi", s.wifiName, Accent.NETWORK)
        s.wifiConnected -> StatusChip("Wi-Fi", "Connected", Accent.NETWORK, WIFI_NAME_HINT)
        else -> StatusChip("Wi-Fi", "Not connected", Accent.NETWORK)
    }
    return listOf(
        StatusChip("Battery", s.batteryPct?.let { "$it%" + if (s.charging) " · charging" else "" } ?: "Unknown", Accent.BATTERY),
        wifi,
        StatusChip("Place", s.placeName ?: "Not at a place", Accent.PLACE),
        StatusChip("VPN", if (!s.networkKnown) "Unavailable" else if (s.vpnOn) "Connected" else "Off", Accent.MODE),
        StatusChip("Location", if (s.locationOn) "On" else "Off", Accent.PLACE),
        StatusChip("Ringer", ringer, Accent.SOUND),
    )
}

/** Share of the daily goal drunk, 0..1; 0 when there is no goal. */
fun waterFraction(ml: Int, goalMl: Int): Float = if (goalMl <= 0) 0f else (ml.toFloat() / goalMl).coerceIn(0f, 1f)

/** Millilitres as litres with one decimal ("1.2L", "2L"); [unit] adds the "L". */
fun litres(ml: Int, unit: Boolean = true): String {
    val text = String.format(Locale.ROOT, "%.1f", ml / 1000.0).removeSuffix(".0")
    return if (unit) "${text}L" else text
}

private val FIRST_TRIGGER = Regex("\"id\"\\s*:\\s*\"(trigger\\.[a-z_]+)\"")

/** Accent for an automation's first trigger: places orange, time purple; anything else blue. */
fun triggerAccent(triggersJson: String): Accent = when (FIRST_TRIGGER.find(triggersJson)?.groupValues?.get(1)) {
    "trigger.arrive_place", "trigger.leave_place" -> Accent.PLACE
    "trigger.time" -> Accent.MODE
    else -> Accent.NETWORK
}
