package dev.lilrajoo.routines.ui.water

import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import dev.lilrajoo.routines.ui.theme.Motion
import dev.lilrajoo.routines.ui.theme.rememberReduceMotion
import dev.lilrajoo.routines.ui.theme.staggerDelayMs
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import dev.lilrajoo.routines.data.DrinkEntity
import dev.lilrajoo.routines.water.WaterStats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.ui.theme.Accent
import dev.lilrajoo.routines.ui.theme.Radii
import dev.lilrajoo.routines.ui.theme.RoutinesAccents
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** One bar: its label under the axis, the value text above it, and its height in ml (null = no bar). */
data class ChartBar(val label: String, val valueText: String, val ml: Int?, val highlight: Boolean = false)

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy")

fun dailyBars(history: WaterHistory): List<ChartBar> = history.daily.mapIndexed { i, d ->
    val last = i == history.daily.lastIndex
    ChartBar(
        label = if (last) "Today" else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
        valueText = if (d.ml == 0) "" else formatLitres(d.ml),
        ml = d.ml,
        highlight = last,
    )
}

fun weeklyBars(history: WaterHistory): List<ChartBar> = history.weekly.map { w ->
    ChartBar(
        label = if (w.start == w.end) "${w.start.dayOfMonth}" else "${w.start.dayOfMonth}–${w.end.dayOfMonth}",
        valueText = w.avgMl?.let { formatLitres(it) } ?: "–",
        ml = w.avgMl,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterHistoryCard(
    history: WaterHistory,
    onShiftMonth: (Long) -> Unit,
    onEditDrink: (DrinkEntity) -> Unit,
    onAddForDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedWeek by rememberSaveable { mutableStateOf<Int?>(null) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    Card(modifier.fillMaxWidth(), shape = Radii.card, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Last 7 days", "Weekly average").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = view == i,
                        onClick = { view = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                        icon = {},
                    ) { Text(label, maxLines = 1) }
                }
            }
            if (view == 0) {
                val bars = dailyBars(history)
                val avg = history.daily.takeIf { it.isNotEmpty() }?.let { d -> d.sumOf { it.ml } / d.size } ?: 0
                Text("Average ${formatLitres(avg)} a day", style = MaterialTheme.typography.bodyMedium)
                val selIndex = history.daily.indexOfFirst { it.date.toEpochDay() == selectedDay }.takeIf { it >= 0 }
                BarChart(bars, history.goalMl, selIndex) { i ->
                    val d = history.daily[i].date.toEpochDay()
                    selectedDay = if (selectedDay == d) null else d
                }
                selectedDay?.let { DayDetails(LocalDate.ofEpochDay(it), history, today, zone, onEditDrink, onAddForDay) }
                    ?: Text("Tap a bar to see that day.", style = MaterialTheme.typography.bodySmall)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onShiftMonth(-1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(monthTitle.format(history.month), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onShiftMonth(1) }, enabled = history.canGoForward) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
                val week = selectedWeek?.let { history.weekly.getOrNull(it) }
                BarChart(weeklyBars(history), history.goalMl, if (week == null) null else selectedWeek) { i ->
                    selectedWeek = if (selectedWeek == i) null else i
                    selectedDay = null
                }
                Text("Average a day for each week (Monday to Sunday). Tap a week to see its days.", style = MaterialTheme.typography.bodySmall)
                if (week != null) {
                    WaterStats.weekDays(history.drinks, week, today, zone).forEach { d ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { selectedDay = if (selectedDay == d.date.toEpochDay()) null else d.date.toEpochDay() }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            Text(dayLabel(d.date, today), modifier = Modifier.weight(1f))
                            Text(formatLitres(d.ml), fontWeight = if (d.ml >= history.goalMl) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    selectedDay?.let { DayDetails(LocalDate.ofEpochDay(it), history, today, zone, onEditDrink, onAddForDay) }
                }
            }
        }
    }
}

/** Simple bars with a dashed goal line; the tallest of the bars and the goal sets the scale. */
@Composable
private fun BarChart(bars: List<ChartBar>, goalMl: Int, selected: Int? = null, onTap: (Int) -> Unit = {}) {
    val tones = RoutinesAccents[Accent.WATER]
    val faded = tones.onContainer.copy(alpha = 0.45f)
    val goalColor = MaterialTheme.colorScheme.outline
    val top = maxOf(goalMl, bars.maxOfOrNull { it.ml ?: 0 } ?: 0).coerceAtLeast(1)
    val reduce = rememberReduceMotion()
    // Bars grow from zero whenever the data (values or count) changes; the first frame starts empty.
    val growth = remember { Animatable(0f) }
    val key = remember(bars) { bars.map { it.ml } }
    LaunchedEffect(key) {
        if (reduce) growth.snapTo(1f) else {
            growth.snapTo(0f)
            growth.animateTo(1f, tween(Motion.SLOW_MS + staggerDelayMs(bars.size - 1), easing = FastOutSlowInEasing))
        }
    }
    Column {
        Row(Modifier.fillMaxWidth()) {
            bars.forEach { b ->
                Text(b.valueText, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f))
            }
        }
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).pointerInput(bars.size) {
                detectTapGestures { pos ->
                    val i = (pos.x / (size.width.toFloat() / bars.size.coerceAtLeast(1))).toInt()
                    if (i in bars.indices) onTap(i)
                }
            },
        ) {
            val slot = size.width / bars.size.coerceAtLeast(1)
            val barW = slot * 0.55f
            bars.forEachIndexed { i, b ->
                val ml = b.ml ?: return@forEachIndexed
                val total = (Motion.SLOW_MS + staggerDelayMs(bars.size - 1)).toFloat()
                val own = Motion.SLOW_MS / total
                val start = staggerDelayMs(i) / total
                val local = ((growth.value - start) / own).coerceIn(0f, 1f)
                val h = size.height * ml / top * local
                drawRoundRect(
                    color = if (b.highlight || i == selected) tones.onContainer else faded,
                    topLeft = Offset(i * slot + (slot - barW) / 2, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(8.dp.toPx()),
                )
            }
            val goalY = size.height - size.height * goalMl / top
            drawLine(goalColor, Offset(0f, goalY), Offset(size.width, goalY), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            bars.forEach { b ->
                Text(b.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
        Text("Dashed line: daily goal ${formatLitres(goalMl)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}

/** The drinks of one day under the chart: tap one to edit it, or add one to that day. */
@Composable
private fun DayDetails(
    day: LocalDate,
    history: WaterHistory,
    today: LocalDate,
    zone: ZoneId,
    onEditDrink: (DrinkEntity) -> Unit,
    onAddForDay: (LocalDate) -> Unit,
) {
    val drinks = WaterStats.drinksOn(history.drinks, day, zone)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${dayLabel(day, today)} · ${formatLitres(drinks.sumOf { it.ml })}",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (!day.isBefore(today.minusDays(6))) TextButton(onClick = { onAddForDay(day) }) { Text("Add drink") }
        }
        if (drinks.isEmpty()) Text("Nothing logged.", style = MaterialTheme.typography.bodySmall)
        drinks.forEach { d ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onEditDrink(d) }.padding(vertical = 8.dp, horizontal = 4.dp),
            ) {
                Text("${d.ml} ml", modifier = Modifier.weight(1f))
                Text(detailTime.format(Instant.ofEpochMilli(d.timestampMillis).atZone(zone)), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val detailTime = DateTimeFormatter.ofPattern("HH:mm")
