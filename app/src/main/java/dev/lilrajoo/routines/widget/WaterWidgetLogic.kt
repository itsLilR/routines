package dev.lilrajoo.routines.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

enum class Bucket { TINY, SMALL, MEDIUM, LARGE }

val BUTTON_GAP = 6.dp
private const val DEFAULT_AMOUNT = 250
private const val MAX_FONT_SCALE = 2f
private val BOTTLE_GAP = 8.dp

private fun clampScale(fontScale: Float): Float = fontScale.coerceIn(1f, MAX_FONT_SCALE)

/** Everything the composable needs to draw one size; computed purely from the measured size. */
data class WidgetLayout(
    val bucket: Bucket,
    val padding: Dp,
    val bottleWidth: Dp,
    /** Quick amounts (ml) to show as buttons, ascending. */
    val buttons: List<Int>,
    /** Height of each button; grows with the font scale. */
    val buttonHeight: Dp,
    /** Width the buttons may use (a row, or the widest of a stacked column). */
    val buttonAreaWidth: Dp,
    val showLast: Boolean,
)

/** Rough rendered width of a "+ml" button: 7.5dp per character (scaled by font scale) plus 9dp padding each side. */
fun buttonWidth(ml: Int, fontScale: Float = 1f): Dp = (buttonLabel(ml).length * 7.5f * clampScale(fontScale) + 18f).dp

/** Minimum button height: 30dp, or enough for one line of 13sp text at the font scale. */
fun buttonHeight(fontScale: Float = 1f): Dp = maxOf(30.dp, (16f * clampScale(fontScale) + 14f).dp)

fun buttonLabel(ml: Int): String = "+$ml"

/** Width of a row of buttons with a gap only between them (no leading or trailing gap). */
fun buttonRowWidth(amounts: List<Int>, fontScale: Float = 1f): Dp =
    if (amounts.isEmpty()) 0.dp
    else amounts.fold(0.dp) { acc, ml -> acc + buttonWidth(ml, fontScale) } + BUTTON_GAP * (amounts.size - 1)

/** Distinct positive amounts, ascending, defaulting to 250; at most [max] of them. */
fun drinkButtons(quickAmounts: List<Int>, max: Int): List<Int> =
    quickAmounts.filter { it > 0 }.distinct().sorted().ifEmpty { listOf(DEFAULT_AMOUNT) }.take(max)

/** The longest prefix of [amounts] whose row (with gaps) fits in [width]. */
private fun fitRow(amounts: List<Int>, width: Dp, fontScale: Float): List<Int> {
    var n = amounts.size
    while (n > 0 && buttonRowWidth(amounts.take(n), fontScale) > width) n--
    return amounts.take(n)
}

/**
 * Chooses the layout for the measured widget [size] (SizeMode.Exact); buttons always fit the space they get.
 * [fontScale] is the system font scale, which widens and heightens the buttons and text.
 */
fun widgetLayout(size: DpSize, quickAmounts: List<Int>, fontScale: Float = 1f): WidgetLayout {
    val w = size.width
    val h = size.height
    val scale = clampScale(fontScale)
    val btnH = buttonHeight(fontScale)
    return when {
        w < 110.dp -> {
            val pad = 6.dp
            WidgetLayout(
                Bucket.TINY, pad, bottleWidth = 0.dp, buttons = emptyList(), buttonHeight = btnH,
                buttonAreaWidth = (w - pad * 2).coerceAtLeast(0.dp), showLast = false,
            )
        }
        h < 110.dp -> {
            val pad = 8.dp
            val bottle = minOf(28.dp, (h - pad * 2) / 2)
            // bottle, gap, text, gap, buttons
            val area = (w - pad * 2 - bottle - BOTTLE_GAP * 2 - 52.dp * scale).coerceAtLeast(0.dp)
            val max = if (w >= 250.dp) 3 else if (w >= 190.dp) 2 else 1
            WidgetLayout(
                Bucket.SMALL, pad, bottle, fitRow(drinkButtons(quickAmounts, max), area, fontScale), btnH,
                buttonAreaWidth = area, showLast = false,
            )
        }
        w < 250.dp -> {
            val pad = 10.dp
            val first = drinkButtons(quickAmounts, 1).first()
            // Always leave room for one button: shrink the bottle rather than drop the log control.
            val bottle = minOf(40.dp, (h - pad * 2) / 2, w - pad * 2 - BOTTLE_GAP - buttonWidth(first, fontScale))
                .coerceAtLeast(0.dp)
            val areaW = (w - pad * 2 - bottle - BOTTLE_GAP).coerceAtLeast(0.dp)
            val areaH = (h - pad * 2 - 44.dp * scale).coerceAtLeast(0.dp)
            val byHeight = ((areaH + BUTTON_GAP) / (btnH + BUTTON_GAP)).toInt().coerceIn(1, 2)
            val buttons = drinkButtons(quickAmounts, byHeight).filter { buttonWidth(it, fontScale) <= areaW }
                .ifEmpty { listOf(first) }
            WidgetLayout(
                Bucket.MEDIUM, pad, bottle, buttons, btnH, buttonAreaWidth = areaW, showLast = false,
            )
        }
        else -> {
            val pad = 10.dp
            val bottle = minOf(48.dp, (h - pad * 2) / 2)
            val area = (w - pad * 2 - bottle - 12.dp).coerceAtLeast(0.dp)
            WidgetLayout(
                Bucket.LARGE, pad, bottle, fitRow(drinkButtons(quickAmounts, 4), area, fontScale), btnH,
                buttonAreaWidth = area, showLast = h >= 130.dp,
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
