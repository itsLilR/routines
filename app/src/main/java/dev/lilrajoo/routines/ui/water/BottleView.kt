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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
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
    // Always water-blue, whatever the colour theme; a touch lighter on dark surfaces.
    val water = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF4FC3F7) else Color(0xFF1E9BE0)
    val outline = MaterialTheme.colorScheme.outline

    val cap = MaterialTheme.colorScheme.secondary
    val highlight = Color.White.copy(alpha = 0.35f)

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bottle = Path().apply {
            val pts = bottleProfile(w, h)
            moveTo(pts[0].first, pts[0].second)
            for (k in 1 until pts.size) lineTo(pts[k].first, pts[k].second)
            close()
        }

        // The scale spans the body (shoulder to base) so 100% reaches the top of the body.
        val top = h * SHOULDER_END
        val surface = h - (h - top) * level
        val amplitude = if (animationsEnabled && level > 0f && level < 1f) 4.dp.toPx() else 0f

        fun wave(offset: Float, direction: Float, amp: Float): Path = Path().apply {
            moveTo(0f, h)
            lineTo(0f, surface)
            val steps = 48
            for (i in 0..steps) {
                val x = w * i / steps
                lineTo(x, surface + amp * sin(direction * phase + offset + x / w * 2 * PI.toFloat()))
            }
            lineTo(w, h)
            close()
        }

        clipPath(bottle) {
            if (level > 0f) {
                drawPath(wave(1.5f, -1f, amplitude * 0.8f), water.copy(alpha = 0.45f))
                drawPath(wave(0f, 1f, amplitude), water)
            }
        }
        // Cap
        val capW = w * CAP_WIDTH
        drawRoundRect(
            cap,
            topLeft = Offset((w - capW) / 2, 0f),
            size = Size(capW, h * CAP_HEIGHT),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawPath(bottle, outline, style = Stroke(width = 3.dp.toPx()))
        // Vertical highlight on the body's left side
        val hx = w * 0.22f
        drawLine(
            highlight,
            Offset(hx, h * 0.34f),
            Offset(hx, h * 0.84f),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private const val CAP_WIDTH = 0.30f
private const val CAP_HEIGHT = 0.05f
private const val NECK_WIDTH = 0.28f
private const val NECK_END = 0.18f
private const val SHOULDER_END = 0.30f
private const val CORNER = 0.12f

/**
 * Bottle outline as a closed polygon (top-left of the neck, down the left side, across the base,
 * up the right side). Neck to 18% of the height, shoulders curve out to full width by 30%, body to
 * the base with 12%-of-width rounded corners.
 */
fun bottleProfile(w: Float, h: Float): List<Pair<Float, Float>> {
    val neckHalf = w * NECK_WIDTH / 2
    val left = ArrayList<Pair<Float, Float>>()
    left += (w / 2 - neckHalf) to 0f
    left += (w / 2 - neckHalf) to h * NECK_END
    // Shoulder: smooth S-curve from neck width to full width.
    val steps = 10
    for (i in 1..steps) {
        val t = i / steps.toFloat()
        val e = t * t * (3 - 2 * t)
        left += ((w / 2 - neckHalf) * (1 - e)) to (h * NECK_END + (SHOULDER_END - NECK_END) * h * t)
    }
    // Rounded bottom-left corner.
    val r = w * CORNER
    val cornerSteps = 6
    for (i in 0..cornerSteps) {
        val a = (PI / 2 * (cornerSteps - i) / cornerSteps).toFloat()
        left += (r - r * sin(a)) to (h - r + r * cos(a))
    }
    val right = left.reversed().map { (w - it.first) to it.second }
    return left + right
}
