package dev.lilrajoo.routines.ui.water

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.water.WaterStats
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.water.Streak
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val FireOuter = listOf(Color(0xFFFFD54F), Color(0xFFFF9100), Color(0xFFFF3D00))
private val FireInner = listOf(Color(0xFFFFFDE7), Color(0xFFFFE082))
private val AshOuter = listOf(Color(0xFFCFCFCF), Color(0xFFA8A8A8))
private val AshInner = listOf(Color(0xFFF2F2F2), Color(0xFFDADADA))

/** Text for the chip: "5 day streak", "Log a drink to start a streak", or a nudge when today is still open. */
fun streakLabel(s: Streak): String = when {
    s.days == 0 && s.restorable != null -> "Streak lost · you can restore it"
    s.days == 0 -> "Log a drink to start a streak"
    s.todayDone -> "${s.days} day streak"
    else -> "${s.days} day streak · drink to keep it"
}

/** "Best: 12 days", or a record note when the current streak is the best so far. */
fun bestLabel(s: Streak): String = when {
    s.best <= 0 -> "No best streak yet"
    s.days >= s.best && s.days > 1 -> "New record! Best: ${s.best} days"
    s.best == 1 -> "Best: 1 day"
    else -> "Best: ${s.best} days"
}

/** A flame drawn in a unit box. Lit flames flicker; an unlit one is grey (the streak is waiting for today). */
@Composable
fun StreakFlame(lit: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val flicker = rememberInfiniteTransition(label = "flicker")
    val sway by flicker.animateFloat(-2.5f, 2.5f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway")
    val stretch by flicker.animateFloat(0.97f, 1.05f, infiniteRepeatable(tween(450, easing = LinearEasing), RepeatMode.Reverse), label = "stretch")
    Canvas(modifier.size(size)) {
        val pivot = Offset(this.size.width / 2, this.size.height)
        if (lit) {
            rotate(sway, pivot) { scale(1f, stretch, pivot) { drawFlame(true) } }
        } else {
            drawFlame(false)
        }
    }
}

private fun DrawScope.drawFlame(lit: Boolean) {
    val w = size.width
    val h = size.height
    fun p(x: Float, y: Float) = Offset(x * w, y * h)
    val outer = Path().apply {
        moveTo(p(.5f, 1f).x, p(.5f, 1f).y)
        cubicTo(.2f * w, 1f * h, .08f * w, .78f * h, .14f * w, .58f * h)
        cubicTo(.18f * w, .45f * h, .28f * w, .38f * h, .30f * w, .25f * h)
        cubicTo(.38f * w, .34f * h, .40f * w, .42f * h, .42f * w, .46f * h)
        cubicTo(.42f * w, .28f * h, .50f * w, .12f * h, .60f * w, 0f)
        cubicTo(.66f * w, .18f * h, .86f * w, .36f * h, .88f * w, .60f * h)
        cubicTo(.92f * w, .84f * h, .76f * w, 1f * h, .5f * w, 1f * h)
        close()
    }
    val inner = Path().apply {
        moveTo(.5f * w, 1f * h)
        cubicTo(.36f * w, 1f * h, .30f * w, .88f * h, .33f * w, .77f * h)
        cubicTo(.36f * w, .66f * h, .46f * w, .60f * h, .50f * w, .48f * h)
        cubicTo(.56f * w, .60f * h, .68f * w, .68f * h, .68f * w, .80f * h)
        cubicTo(.68f * w, .92f * h, .60f * w, 1f * h, .5f * w, 1f * h)
        close()
    }
    drawPath(outer, Brush.verticalGradient(if (lit) FireOuter else AshOuter))
    drawPath(inner, Brush.verticalGradient(if (lit) FireInner else AshInner, startY = .45f * h, endY = h))
}

/** Today's date, emitted again just after each midnight while collected. */
fun todayTicks(zone: ZoneId): Flow<LocalDate> = kotlinx.coroutines.flow.flow {
    while (true) {
        val today = LocalDate.now(zone)
        emit(today)
        val next = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        delay((next - System.currentTimeMillis()).coerceAtLeast(0) + 1_000)
    }
}

/**
 * Streak over all drinks, kept current as drinks (from the app, widget or notification), restores or
 * the date change, so an app left open past midnight still counts the new day.
 */
fun streakFlow(container: AppContainer): Flow<Streak> {
    val zone = ZoneId.systemDefault()
    return combine(
        container.waterRepository.drinksBetween(0, Long.MAX_VALUE),
        container.settings.streakRestores,
        todayTicks(zone),
    ) { list, restores, today ->
        val saved = restores.days
        WaterStats.streak(list, today, zone, saved).copy(
            best = WaterStats.bestStreak(list, zone, saved),
            restorable = WaterStats.restorableDay(list, today, zone, saved),
            restoresLeft = restores.leftThisMonth(today),
        )
    }
}

/** "Missed Tue 16 Dec" line for the restore offer. */
fun restoreLabel(s: Streak): String? {
    val day = s.restorable ?: return null
    val left = s.restoresLeft
    val name = day.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM"))
    return if (left > 0) "Missed $name · $left of ${dev.lilrajoo.routines.water.StreakRestores.PER_MONTH} restores left this month"
    else "Missed $name · no restores left this month"
}

/**
 * Small flame and day count for a top bar. The flame flares up with sparks and the number rolls up the first
 * time the app is opened each day, and again on the day's first drink. Before a streak starts it shows a grey 0.
 */
@Composable
fun StreakBadge(container: AppContainer, modifier: Modifier = Modifier) {
    val flow = remember(container) { streakFlow(container) }
    val streak by flow.collectAsState(initial = null)
    val celebratedOn by container.settings.streakCelebratedOn.collectAsState(initial = "loading")
    val s = streak ?: return
    if (celebratedOn == "loading") return

    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val flare = remember { Animatable(0f) }
    var shown by remember { mutableIntStateOf(s.days) }
    var lastSeen by remember { mutableIntStateOf(-1) }

    val celebrated by rememberUpdatedState(celebratedOn)
    // Keyed on the count only: saving the celebrated date below must not restart (and cut short) the animation.
    LaunchedEffect(s.days) {
        val today = LocalDate.now().toString()
        val newDay = celebrated != today
        val grew = lastSeen in 0 until s.days
        lastSeen = s.days
        // No flare for a broken streak (0 days) that is only shown so it can be restored.
        if ((!newDay && !grew) || s.days == 0) {
            shown = s.days
            return@LaunchedEffect
        }
        // Mark first, so another screen's badge doesn't play it again.
        scope.launch { container.settings.setStreakCelebratedOn(today) }
        shown = if (grew || s.todayDone) (s.days - 1).coerceAtLeast(0) else s.days
        flare.snapTo(0f)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { flare.animateTo(1f, tween(1400, easing = LinearEasing)) }
        delay(420)
        shown = s.days
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // 0..1 over the animation: flame swells fast, holds, then settles back with a bounce.
    val t = flare.value
    val swell = when {
        t <= 0f || t >= 1f -> 1f
        t < 0.25f -> 1f + 1.6f * FastOutSlowInEasing.transform(t / 0.25f)
        t < 0.55f -> 2.6f
        else -> 1f + 1.6f * (1f - FastOutSlowInEasing.transform((t - 0.55f) / 0.45f))
    }
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(streakLabel(s), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(bestLabel(s), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            restoreLabel(s)?.let { line ->
                Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                val day = s.restorable
                if (s.restoresLeft > 0 && day != null) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = {
                            menu = false
                            scope.launch { container.settings.useStreakRestore(day) }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text("Restore streak") }
                }
            }
        }
    }
    Row(
        Modifier.clickable(role = Role.Button) { menu = true }.heightIn(min = 48.dp).padding(horizontal = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(streakLabel(s), bestLabel(s), restoreLabel(s)).joinToString(". ") },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(22.dp).zIndex(1f), contentAlignment = Alignment.Center) {
            if (t > 0f && t < 1f) {
                Canvas(Modifier.size(22.dp)) {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0x88FF9100), Color.Transparent), center = center, radius = size.minDimension * 1.6f * swell),
                        radius = size.minDimension * 1.6f * swell,
                    )
                    drawSparks(t)
                }
            }
            StreakFlame(
                lit = s.todayDone || (t > 0f && t < 1f),
                size = 22.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = swell
                    scaleY = swell
                    transformOrigin = TransformOrigin(0.9f, 1f)
                },
            )
        }
        AnimatedContent(
            targetState = shown,
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
            label = "streakCount",
        ) { n ->
            Text("$n", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        // A missed day can still be saved: hint that the badge has something to tap.
        if (s.restorable != null && s.restoresLeft > 0) {
            Text("↺", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
    }
}

/** Sparks fly out from the flame and fade as [t] goes 0 to 1. */
private fun DrawScope.drawSparks(t: Float) {
    val c = Offset(size.width / 2, size.height / 2)
    val colors = listOf(Color(0xFFFFD54F), Color(0xFFFF9100), Color(0xFFFF3D00), Color(0xFFFFF59D))
    for (i in 0 until 14) {
        val angle = (i / 14f) * 2 * PI - PI / 2 + (i % 3) * 0.2
        val reach = size.minDimension * (1.4f + 0.9f * ((i * 7) % 5) / 4f) * t
        val pos = Offset(c.x + (cos(angle) * reach).toFloat(), c.y + (sin(angle) * reach).toFloat() + size.minDimension * 0.8f * t * t)
        drawCircle(colors[i % colors.size].copy(alpha = (1f - t).coerceIn(0f, 1f)), radius = (2.6f - 1.4f * t) * density, center = pos)
    }
}
