package dev.lilrajoo.routines.widget

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.size
import android.content.Intent
import dev.lilrajoo.routines.MainActivity
import dev.lilrajoo.routines.R
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.earbuds.EarbudMode
import dev.lilrajoo.routines.earbuds.EarbudResult
import dev.lilrajoo.routines.earbuds.SonyEarbuds
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/** Home-screen buttons for the three listening modes of Sony earbuds. */
class EarbudsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val settings = (context.applicationContext as RoutinesApp).container.settings
        provideContent {
            val last = remember { settings.earbudState }.collectAsState(EarbudState(null, null)).value
            Content(last)
        }
    }

    @Composable
    private fun Content(state: EarbudState) {
        val context = LocalContext.current
        val allowed = SonyEarbuds.hasPermission(context)
        val message = if (allowed) state.message else "Tap to allow Nearby devices"
        Column(GlanceModifier.fillMaxSize().background(ColorProvider(Color(0xFFFFF8F5))).cornerRadius(24.dp).padding(10.dp)) {
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                EarbudMode.entries.forEachIndexed { i, mode ->
                    if (i > 0) Spacer(GlanceModifier.width(8.dp))
                    Chip(mode, mode == state.mode, allowed, GlanceModifier.defaultWeight())
                }
            }
            if (message != null) {
                Text(message, maxLines = 2, style = TextStyle(color = ColorProvider(Color(0xFF93000A)), fontSize = 11.sp))
            }
        }
    }

    @Composable
    private fun Chip(mode: EarbudMode, on: Boolean, allowed: Boolean, modifier: GlanceModifier) {
        val context = LocalContext.current
        val bg = if (on) Color(0xFF3949AB) else Color(0xFFE8DED8)
        val fg = if (on) Color.White else Color(0xFF53443D)
        // Without the permission a tap opens the app at the place that asks for it; a widget can't show that dialog itself.
        val tap = if (allowed) actionRunCallback<SetEarbudModeAction>(actionParametersOf(MODE_KEY to mode.name))
        else actionStartActivity(Intent(context, MainActivity::class.java).putExtra("open", "earbuds").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Box(
            modifier.fillMaxSize().background(ColorProvider(bg)).cornerRadius(20.dp).clickable(tap),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(iconFor(mode)),
                contentDescription = mode.label,
                colorFilter = ColorFilter.tint(ColorProvider(fg)),
                modifier = GlanceModifier.size(28.dp),
            )
        }
    }

    companion object {
        val MODE_KEY = ActionParameters.Key<String>("earbud_mode")

        /** The icon for each mode: headphones, an ear, and crossed-out headphones. */
        fun iconFor(mode: EarbudMode): Int = when (mode) {
            EarbudMode.NOISE_CANCELLING -> R.drawable.ic_earbud_anc
            EarbudMode.AMBIENT -> R.drawable.ic_earbud_ambient
            EarbudMode.OFF -> R.drawable.ic_earbud_off
        }
    }
}

/** The mode last set from the app or widget (earbuds can't be asked cheaply) and the last problem, if any. */
data class EarbudState(val mode: EarbudMode?, val message: String?)

/** Widget tap: switch the earbuds, remember the outcome, redraw. */
class SetEarbudModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val mode = EarbudMode.fromKey(parameters[EarbudsWidget.MODE_KEY]) ?: return
        val settings = (context.applicationContext as RoutinesApp).container.settings
        try {
            val result = withTimeoutOrNull(WIDGET_TIMEOUT_MS) { SonyEarbuds.setMode(context, mode) }
                ?: EarbudResult.Failed("Timed out.")
            when (result) {
                is EarbudResult.Done -> settings.setEarbudState(result.confirmed ?: mode, null)
                is EarbudResult.Failed -> settings.setEarbudState(settings.currentEarbudMode(), result.reason)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("SetEarbudModeAction", "Switching earbuds from the widget failed", e)
        }
        EarbudsWidget().updateAll(context)
    }

    private companion object {
        const val WIDGET_TIMEOUT_MS = 9_000L
    }
}

class EarbudsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EarbudsWidget()
}
