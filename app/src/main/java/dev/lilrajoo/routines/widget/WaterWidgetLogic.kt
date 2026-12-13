package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class Bucket { TINY, SMALL, MEDIUM, LARGE }

val BUTTON_HEIGHT = 30.dp
val BUTTON_GAP = 6.dp
private const val DEFAULT_AMOUNT = 250
private val BOTTLE_GAP = 8.dp
private val SMALL_TEXT_WIDTH = 52.dp
private val MEDIUM_TEXT_HEIGHT = 44.dp

/** Everything the composable needs to draw one size; computed purely from the measured size. */
data class WidgetLayout(
    val bucket: Bucket,
    val padding: Dp,
    val bottleWidth: Dp,
    /** Quick amounts (ml) to show as buttons, ascending. */
    val buttons: List<Int>,
    /** True when the buttons form a column (medium); false when they form a row. */
    val stacked: Boolean,
    val buttonAreaWidth: Dp,
    val buttonAreaHeight: Dp,
    val showLast: Boolean,
    val showProgressBar: Boolean,
)

/** Rough rendered width of a "+ml" button: 7.5dp per character plus 9dp padding each side. */
fun buttonWidth(ml: Int): Dp = (buttonLabel(ml).length * 7.5f + 18f).dp

fun buttonLabel(ml: Int): String = "+$ml"

fun buttonRowWidth(amounts: List<Int>): Dp =
    if (amounts.isEmpty()) 0.dp else amounts.fold(0.dp) { acc, ml -> acc + buttonWidth(ml) } + BUTTON_GAP * (amounts.size - 1)

/** Distinct positive amounts, ascending, defaulting to 250; at most [max] of them. */
fun drinkButtons(quickAmounts: List<Int>, max: Int): List<Int> =
    quickAmounts.filter { it > 0 }.distinct().sorted().ifEmpty { listOf(DEFAULT_AMOUNT) }.take(max)

/** The longest prefix of [amounts] whose row (with gaps) fits in [width]. */
private fun fitRow(amounts: List<Int>, width: Dp): List<Int> {
    var n = amounts.size
    while (n > 0 && buttonRowWidth(amounts.take(n)) > width) n--
    return amounts.take(n)
}

/** Chooses the layout for the measured widget [size] (SizeMode.Exact); buttons always fit the space they get. */
fun widgetLayout(size: DpSize, quickAmounts: List<Int>): WidgetLayout {
    val w = size.width
    val h = size.height
    return when {
        w < 110.dp -> {
            val pad = 6.dp
            WidgetLayout(
                Bucket.TINY, pad, bottleWidth = 0.dp, buttons = emptyList(), stacked = false,
                buttonAreaWidth = (w - pad * 2).coerceAtLeast(0.dp), buttonAreaHeight = 0.dp,
                showLast = false, showProgressBar = false,
            )
        }
        h < 110.dp -> {
            val pad = 8.dp
            val bottle = minOf(28.dp, (h - pad * 2) / 2)
            val area = (w - pad * 2 - bottle - BOTTLE_GAP - SMALL_TEXT_WIDTH).coerceAtLeast(0.dp)
            val max = if (w >= 250.dp) 3 else if (w >= 190.dp) 2 else 1
            WidgetLayout(
                Bucket.SMALL, pad, bottle, fitRow(drinkButtons(quickAmounts, max), area), stacked = false,
                buttonAreaWidth = area, buttonAreaHeight = (h - pad * 2).coerceAtLeast(0.dp),
                showLast = false, showProgressBar = false,
            )
        }
        w < 250.dp -> {
            val pad = 10.dp
            val bottle = minOf(40.dp, (h - pad * 2) / 2)
            val areaW = (w - pad * 2 - bottle - BOTTLE_GAP).coerceAtLeast(0.dp)
            val areaH = (h - pad * 2 - MEDIUM_TEXT_HEIGHT).coerceAtLeast(0.dp)
            val byHeight = ((areaH + BUTTON_GAP) / (BUTTON_HEIGHT + BUTTON_GAP)).toInt().coerceIn(0, 2)
            val buttons = drinkButtons(quickAmounts, byHeight).filter { buttonWidth(it) <= areaW }
            WidgetLayout(
                Bucket.MEDIUM, pad, bottle, buttons, stacked = true,
                buttonAreaWidth = areaW, buttonAreaHeight = areaH,
                showLast = false, showProgressBar = false,
            )
        }
        else -> {
            val pad = 10.dp
            val bottle = minOf(48.dp, (h - pad * 2) / 2)
            val area = (w - pad * 2 - bottle - 12.dp).coerceAtLeast(0.dp)
            WidgetLayout(
                Bucket.LARGE, pad, bottle, fitRow(drinkButtons(quickAmounts, 4), area), stacked = false,
                buttonAreaWidth = area, buttonAreaHeight = (h - pad * 2).coerceAtLeast(0.dp),
                showLast = h >= 130.dp, showProgressBar = true,
            )
        }
    }
}

/** Which of the 11 pre-rendered bottle drawables (0%, 10%, ... 100%) to show. */
fun bottleLevel(fraction: Float): Int = (fraction * 10).roundToInt().coerceIn(0, 10)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** "last 10:42" for the latest drink's time, or "no drinks yet". */
fun lastDrinkLabel(lastMillis: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
    if (lastMillis == null) "no drinks yet"
    else "last " + timeFormat.format(Instant.ofEpochMilli(lastMillis).atZone(zone))
