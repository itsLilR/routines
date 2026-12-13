package dev.lilrajoo.routines.ui.water

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** A bottle outline that fills to [fraction] (0..1). Holds no app state, so it can be reused anywhere. */
@Composable
fun BottleView(fraction: Float, modifier: Modifier = Modifier) {
    val level by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 700),
        label = "bottleLevel",
    )
    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase",
    )
    val water = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val neckW = w * 0.36f
        val neckLeft = (w - neckW) / 2
        val shoulderY = h * 0.16f
        val corner = w * 0.18f

        val bottle = Path().apply {
            moveTo(neckLeft, 0f)
            lineTo(neckLeft + neckW, 0f)
            lineTo(neckLeft + neckW, shoulderY * 0.6f)
            // shoulder out to the body
            quadraticTo(w, shoulderY * 0.8f, w, shoulderY + corner)
            lineTo(w, h - corner)
            quadraticTo(w, h, w - corner, h)
            lineTo(corner, h)
            quadraticTo(0f, h, 0f, h - corner)
            lineTo(0f, shoulderY + corner)
            quadraticTo(0f, shoulderY * 0.8f, neckLeft, shoulderY * 0.6f)
            close()
        }

        // The scale spans the body (shoulder to base) so 100% reaches the top of the body.
        val top = shoulderY
        val surface = h - (h - top) * level
        val amplitude = if (animationsEnabled && level > 0f && level < 1f) 4.dp.toPx() else 0f

        clipPath(bottle) {
            if (level > 0f) {
                val wave = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, surface)
                    val steps = 48
                    for (i in 0..steps) {
                        val x = w * i / steps
                        val y = surface + amplitude * sin(phase + x / w * 2 * PI.toFloat())
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(wave, water)
            }
        }
        drawPath(bottle, outline, style = Stroke(width = 3.dp.toPx()))
    }
}
