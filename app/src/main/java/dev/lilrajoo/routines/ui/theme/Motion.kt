package dev.lilrajoo.routines.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Shared motion timings so every screen moves the same way. */
object Motion {
    const val FAST_MS = 150
    const val MEDIUM_MS = 250
    const val SLOW_MS = 400
    const val FADE_MS = 200
    const val BAR_STAGGER_MS = 40
    const val COUNT_UP_MS = 450
    const val PRESS_SCALE = 0.95f
    const val BUTTON_PRESS_SCALE = 0.92f
    const val PULSE_PEAK = 1.06f
}

/** True when the system "Remove animations" setting (animator duration scale 0) is on. */
fun reduceMotion(durationScale: Float): Boolean = durationScale == 0f

/** Reads the system animator scale once per composition. Returns true when animations should snap. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        reduceMotion(Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
    }
}

/** A tween that snaps when motion is reduced. */
fun <T> motionTween(reduce: Boolean, durationMs: Int = Motion.MEDIUM_MS, delayMs: Int = 0): FiniteAnimationSpec<T> =
    if (reduce) snap() else tween(durationMillis = durationMs, delayMillis = delayMs)

/** A gentle spring that snaps when motion is reduced. */
fun <T> motionSpring(reduce: Boolean, stiffness: Float = Spring.StiffnessMediumLow): AnimationSpec<T> =
    if (reduce) snap() else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = stiffness)

/** Delay for the bar at [index], capped so long charts do not feel slow. */
fun staggerDelayMs(index: Int, stepMs: Int = Motion.BAR_STAGGER_MS, maxMs: Int = 320): Int =
    (index.coerceAtLeast(0) * stepMs).coerceAtMost(maxMs)
