package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class Bucket { SMALL, MEDIUM, LARGE }

val SMALL_SIZE = DpSize(57.dp, 57.dp)
val MEDIUM_SIZE = DpSize(130.dp, 130.dp)
val LARGE_SIZE = DpSize(250.dp, 130.dp)

/** The largest breakpoint that fits inside [size], like Glance's Responsive mode picks. */
fun sizeBucket(size: DpSize): Bucket = when {
    size.width >= LARGE_SIZE.width && size.height >= LARGE_SIZE.height -> Bucket.LARGE
    size.width >= MEDIUM_SIZE.width && size.height >= MEDIUM_SIZE.height -> Bucket.MEDIUM
    else -> Bucket.SMALL
}

/** Which of the 11 pre-rendered bottle drawables (0%, 10%, ... 100%) to show. */
fun bottleLevel(fraction: Float): Int = (fraction * 10).roundToInt().coerceIn(0, 10)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** "last 10:42" for the latest drink's time, or "no drinks yet". */
fun lastDrinkLabel(lastMillis: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
    if (lastMillis == null) "no drinks yet"
    else "last " + timeFormat.format(Instant.ofEpochMilli(lastMillis).atZone(zone))
