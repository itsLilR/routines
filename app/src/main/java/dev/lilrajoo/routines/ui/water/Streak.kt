package dev.lilrajoo.routines.ui.water

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

/** Text for the chip: "5 day streak", "Start a streak", or a nudge when today is still open. */
fun streakLabel(s: Streak): String = when {
    s.days == 0 -> "Hit your goal to start a streak"
    s.todayDone -> "${s.days} day streak"
    else -> "${s.days} day streak · drink to keep it"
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

/** Pill with the flame and the day count; the number rolls up when it changes. */
@Composable
fun StreakChip(streak: Streak, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StreakFlame(lit = streak.todayDone, size = 22.dp)
        if (streak.days == 0) {
            Text(streakLabel(streak), style = MaterialTheme.typography.bodySmall)
            return@Row
        }
        AnimatedContent(
            targetState = streak.days,
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
            label = "streakCount",
        ) { days ->
            Text(
                "$days",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(streakLabel(streak).removePrefix("${streak.days} "), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Full-screen moment when today's goal is reached: the flame pops in with a spring, sparks burst out,
 * the count rolls from yesterday's number to today's, then it closes itself. Tap to close early.
 */
@Composable
fun StreakCelebration(days: Int, onDone: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val pop = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    var shown by remember { mutableIntStateOf((days - 1).coerceAtLeast(0)) }
    LaunchedEffect(Unit) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        launch { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
        launch { burst.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
        delay(450)
        shown = days
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        delay(2300)
        onDone()
    }
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDone),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(320.dp)) { drawSparks(burst.value) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                StreakFlame(
                    lit = true,
                    size = 150.dp,
                    modifier = Modifier.graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                        alpha = pop.value.coerceIn(0f, 1f)
                    },
                )
                AnimatedContent(
                    targetState = shown,
                    transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                    label = "celebrationCount",
                ) { n ->
                    Text("$n", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Black)
                }
                Text(if (days == 1) "day streak started!" else "day streak!", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Goal reached today", color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Sparks fly out from the centre and fade as [t] goes 0 to 1. */
private fun DrawScope.drawSparks(t: Float) {
    if (t <= 0f || t >= 1f) return
    val c = Offset(size.width / 2, size.height / 2.3f)
    val colors = listOf(Color(0xFFFFD54F), Color(0xFFFF9100), Color(0xFFFF3D00), Color(0xFFFFF59D))
    for (i in 0 until 18) {
        val angle = (i / 18f) * 2 * PI + (i % 3) * 0.15
        val reach = size.minDimension * (0.28f + 0.2f * ((i * 7) % 5) / 4f) * t
        val pos = Offset(c.x + (cos(angle) * reach).toFloat(), c.y + (sin(angle) * reach).toFloat() + 40f * t * t)
        drawCircle(colors[i % colors.size].copy(alpha = 1f - t), radius = (7f - 4f * t) * density, center = pos)
    }
}
