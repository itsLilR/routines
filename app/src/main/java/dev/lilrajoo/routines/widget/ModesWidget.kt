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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.lilrajoo.routines.RoutinesApp
import dev.lilrajoo.routines.ui.blocks.gradientFor
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlin.coroutines.cancellation.CancellationException

/** One mode as the widget shows it. */
data class ModeChip(val id: Long, val name: String, val color: Color, val on: Boolean)

/** At most this many modes fit the widget; the rest stay in the app. */
const val MODES_WIDGET_MAX = 4

class ModesWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as RoutinesApp).container
        val initial = try {
            read(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Reading modes for the widget failed", e)
            emptyList()
        }
        provideContent {
            val chips = remember {
                combine(container.modeDao.observeModes(), container.modeManager.active) { modes, active ->
                    chipsFor(modes.map { Triple(it.id, it.name, it.color) }, active?.modeId)
                }
            }.collectAsState(initial).value
            Content(chips)
        }
    }

    @Composable
    private fun Content(chips: List<ModeChip>) {
        Column(GlanceModifier.fillMaxSize().background(ColorProvider(Color(0xFFFFF8F5))).cornerRadius(24.dp).padding(10.dp)) {
            if (chips.isEmpty()) {
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No modes yet", style = TextStyle(color = ColorProvider(Color(0xFF7A6A63)), fontSize = 14.sp))
                }
            } else {
                chips.chunked(2).forEachIndexed { rowIndex, row ->
                    if (rowIndex > 0) Spacer(GlanceModifier.height(8.dp))
                    Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        row.forEachIndexed { i, chip ->
                            if (i > 0) Spacer(GlanceModifier.width(8.dp))
                            Chip(chip, GlanceModifier.defaultWeight())
                        }
                        // A lone last chip keeps the same width as the others.
                        if (row.size == 1) {
                            Spacer(GlanceModifier.width(8.dp))
                            Spacer(GlanceModifier.defaultWeight())
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Chip(chip: ModeChip, modifier: GlanceModifier) {
        val bg = if (chip.on) chip.color else Color(0xFFE8DED8)
        val fg = if (chip.on) Color.White else Color(0xFF53443D)
        Box(
            modifier.fillMaxSize().background(ColorProvider(bg)).cornerRadius(20.dp)
                .clickable(actionRunCallback<ToggleModeAction>(actionParametersOf(MODE_ID_KEY to chip.id))),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column(GlanceModifier.padding(horizontal = 12.dp)) {
                Text(chip.name, maxLines = 1, style = TextStyle(color = ColorProvider(fg), fontSize = 15.sp, fontWeight = FontWeight.Medium))
                Text(if (chip.on) "On" else "Off", style = TextStyle(color = ColorProvider(fg), fontSize = 12.sp))
            }
        }
    }

    private suspend fun read(context: Context): List<ModeChip> {
        val container = (context.applicationContext as RoutinesApp).container
        val modes = container.modeDao.modes()
        return chipsFor(modes.map { Triple(it.id, it.name, it.color) }, container.modeDao.active()?.modeId)
    }

    companion object {
        private const val TAG = "ModesWidget"
        val MODE_ID_KEY = ActionParameters.Key<Long>("mode_id")
    }
}

/** The widget rows: the first [MODES_WIDGET_MAX] modes in order, the active one marked on. Pure so tests can cover it. */
fun chipsFor(modes: List<Triple<Long, String, Int>>, activeId: Long?): List<ModeChip> =
    modes.take(MODES_WIDGET_MAX).map { (id, name, color) -> ModeChip(id, name, gradientFor(color).first, id == activeId) }

/** Widget tap: switches that mode on, or off if it is the active one. */
class ToggleModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[ModesWidget.MODE_ID_KEY] ?: return
        try {
            (context.applicationContext as RoutinesApp).container.modeManager.toggle(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ToggleModeAction", "Switching mode from the widget failed", e)
        }
        ModesWidget().updateAll(context)
    }
}

class ModesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ModesWidget()
}
