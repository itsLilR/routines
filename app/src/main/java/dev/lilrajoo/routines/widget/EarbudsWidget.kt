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
import androidx.glance.GlanceModifier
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
        Column(GlanceModifier.fillMaxSize().background(ColorProvider(Color(0xFFFFF8F5))).cornerRadius(24.dp).padding(10.dp)) {
            Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                EarbudMode.entries.forEachIndexed { i, mode ->
                    if (i > 0) Spacer(GlanceModifier.width(8.dp))
                    Chip(mode, mode == state.mode, GlanceModifier.defaultWeight())
                }
            }
            if (state.message != null) {
                Text(state.message, maxLines = 2, style = TextStyle(color = ColorProvider(Color(0xFF93000A)), fontSize = 11.sp))
            }
        }
    }

    @Composable
    private fun Chip(mode: EarbudMode, on: Boolean, modifier: GlanceModifier) {
        val bg = if (on) Color(0xFF3949AB) else Color(0xFFE8DED8)
        val fg = if (on) Color.White else Color(0xFF53443D)
        Box(
            modifier.fillMaxSize().background(ColorProvider(bg)).cornerRadius(20.dp)
                .clickable(actionRunCallback<SetEarbudModeAction>(actionParametersOf(MODE_KEY to mode.name))),
            contentAlignment = Alignment.Center,
        ) {
            Text(mode.label, maxLines = 2, style = TextStyle(color = ColorProvider(fg), fontSize = 13.sp, fontWeight = FontWeight.Medium))
        }
    }

    companion object {
        val MODE_KEY = ActionParameters.Key<String>("earbud_mode")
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
