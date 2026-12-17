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
    /** Whether the "of X L" line is shown (dropped first when space is short). */
    val showGoal: Boolean = true,
    /** Smaller buttons and label, used when the normal ones do not fit the height. */
    val compact: Boolean = false,
    /** Computed height of the text and buttons (MEDIUM and SMALL); always within the padded widget height. */
    val contentHeight: Dp = 0.dp,
    /** Non-null on the TINY fallback of a roomy widget: tapping anywhere logs this amount. */
    val tapAmount: Int? = null,
)

/** Rough rendered width of a "+ml" button: per-character width scaled by font scale, plus side padding. */
fun buttonWidth(ml: Int, fontScale: Float = 1f, compact: Boolean = false): Dp {
    val perChar = if (compact) 6.5f else 7.5f
    val pad = if (compact) 14f else 18f
    return (buttonLabel(ml).length * perChar * clampScale(fontScale) + pad).dp
}

/** Minimum button height: 30dp, or enough for one line of 13sp text at the font scale. */
fun buttonHeight(fontScale: Float = 1f): Dp = maxOf(30.dp, (16f * clampScale(fontScale) + 14f).dp)

/** Compact button: one line of 11sp text plus padding. */
fun compactButtonHeight(fontScale: Float = 1f): Dp = (11f * 1.25f * clampScale(fontScale) + 10f).dp

private fun textLine(sp: Float, fontScale: Float): Dp = (sp * 1.25f * clampScale(fontScale)).dp

fun buttonLabel(ml: Int): String = "+$ml"

/** Width of a row of buttons with a gap only between them (no leading or trailing gap). */
fun buttonRowWidth(amounts: List<Int>, fontScale: Float = 1f, compact: Boolean = false): Dp =
    if (amounts.isEmpty()) 0.dp
    else amounts.fold(0.dp) { acc, ml -> acc + buttonWidth(ml, fontScale, compact) } + BUTTON_GAP * (amounts.size - 1)

/** Distinct positive amounts, ascending, defaulting to 250; at most [max] of them. */
fun drinkButtons(quickAmounts: List<Int>, max: Int): List<Int> =
    quickAmounts.filter { it > 0 }.distinct().sorted().ifEmpty { listOf(DEFAULT_AMOUNT) }.take(max)

/** The longest prefix of [amounts] whose row (with gaps) fits in [width]. */
private fun fitRow(amounts: List<Int>, width: Dp, fontScale: Float, compact: Boolean): List<Int> {
    var n = amounts.size
    while (n > 0 && buttonRowWidth(amounts.take(n), fontScale, compact) > width) n--
    return amounts.take(n)
}

/** Degradation order when the height is short: full, then no goal line, then compact buttons. */
private val VARIANTS = listOf(true to false, false to false, false to true)

/**
 * Chooses the layout for the measured widget [size] (SizeMode.Exact); buttons always fit the space they get.
 * [fontScale] is the system font scale, which widens and heightens the buttons and text. When even the
 * most compact form does not fit the height, a roomy widget falls back to TINY with tap-to-log.
 */
fun widgetLayout(size: DpSize, quickAmounts: List<Int>, fontScale: Float = 1f): WidgetLayout {
    val w = size.width
    val h = size.height
    return when {
        w < 110.dp -> tiny(w, fontScale, null)
        h < 110.dp -> smallLayout(w, h, quickAmounts, fontScale)
            ?: tiny(w, fontScale, drinkButtons(quickAmounts, 1).first())
        w < 250.dp -> mediumLayout(w, h, quickAmounts, fontScale)
            ?: tiny(w, fontScale, drinkButtons(quickAmounts, 1).first())
        else -> {
            val pad = 10.dp
            val bottle = minOf(48.dp, (h - pad * 2) / 2)
            val area = (w - pad * 2 - bottle - 12.dp).coerceAtLeast(0.dp)
            WidgetLayout(
                Bucket.LARGE, pad, bottle, fitRow(drinkButtons(quickAmounts, 4), area, fontScale, false),
                buttonHeight(fontScale), buttonAreaWidth = area, showLast = h >= 130.dp,
            )
        }
    }
}

private fun tiny(w: Dp, fontScale: Float, tapAmount: Int?): WidgetLayout {
    val pad = 6.dp
    return WidgetLayout(
        Bucket.TINY, pad, bottleWidth = 0.dp, buttons = emptyList(), buttonHeight = buttonHeight(fontScale),
        buttonAreaWidth = (w - pad * 2).coerceAtLeast(0.dp), showLast = false, showGoal = false,
        tapAmount = tapAmount,
    )
}

private fun smallLayout(w: Dp, h: Dp, quickAmounts: List<Int>, fontScale: Float): WidgetLayout? {
    val scale = clampScale(fontScale)
    val pad = 8.dp
    val avail = h - pad * 2
    val bottle = minOf(28.dp, avail / 2)
    // bottle, gap, text, gap, buttons
    val area = (w - pad * 2 - bottle - BOTTLE_GAP * 2 - 52.dp * scale).coerceAtLeast(0.dp)
    val max = if (w >= 250.dp) 3 else if (w >= 190.dp) 2 else 1
    for ((goal, compact) in VARIANTS) {
        val buttons = fitRow(drinkButtons(quickAmounts, max), area, fontScale, compact)
        val btnH = if (compact) compactButtonHeight(fontScale) else buttonHeight(fontScale)
        val textH = textLine(15f, fontScale) + if (goal) textLine(11f, fontScale) else 0.dp
        val content = maxOf(textH, if (buttons.isEmpty()) 0.dp else btnH)
        if (content <= avail) {
            return WidgetLayout(
                Bucket.SMALL, pad, bottle, buttons, btnH, area, showLast = false,
                showGoal = goal, compact = compact, contentHeight = content,
            )
        }
    }
    return null
}

private fun mediumLayout(w: Dp, h: Dp, quickAmounts: List<Int>, fontScale: Float): WidgetLayout? {
    val pad = 10.dp
    val avail = h - pad * 2
    val first = drinkButtons(quickAmounts, 1).first()
    for ((goal, compact) in VARIANTS) {
        val btnH = if (compact) compactButtonHeight(fontScale) else buttonHeight(fontScale)
        val textH = textLine(18f, fontScale) + if (goal) textLine(12f, fontScale) else 0.dp
        fun height(n: Int) = textH + 8.dp + btnH * n + BUTTON_GAP * (n - 1)
        val count = if (height(2) <= avail) 2 else if (height(1) <= avail) 1 else continue
        // Always leave room for one button: shrink the bottle rather than drop the log control.
        val bottle = minOf(40.dp, avail / 2, w - pad * 2 - BOTTLE_GAP - buttonWidth(first, fontScale, compact))
            .coerceAtLeast(0.dp)
        val areaW = (w - pad * 2 - bottle - BOTTLE_GAP).coerceAtLeast(0.dp)
        val buttons = drinkButtons(quickAmounts, count).filter { buttonWidth(it, fontScale, compact) <= areaW }
            .ifEmpty { listOf(first) }
        return WidgetLayout(
            Bucket.MEDIUM, pad, bottle, buttons, btnH, areaW, showLast = false,
            showGoal = goal, compact = compact, contentHeight = height(buttons.size),
        )
    }
    return null
}

/** Which of the 11 pre-rendered bottle drawables (0%, 10%, ... 100%) to show. */
fun bottleLevel(fraction: Float): Int = (fraction * 10).roundToInt().coerceIn(0, 10)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** "last 10:42" for the latest drink's time, or "no drinks yet". */
fun lastDrinkLabel(lastMillis: Long?, zone: ZoneId = ZoneId.systemDefault()): String =
    if (lastMillis == null) "no drinks yet"
    else "last " + timeFormat.format(Instant.ofEpochMilli(lastMillis).atZone(zone))

/** Flame emoji and day count for a running streak, or null when there is none. */
fun streakCaption(days: Int): String? = if (days > 0) "\uD83D\uDD25 $days" else null

/** Caption parts joined with a middle dot, skipping empty ones. */
fun captionLine(vararg parts: String?): String = parts.filterNot { it.isNullOrEmpty() }.joinToString(" \u00B7 ")
