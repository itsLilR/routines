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
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.shortcuts.runMacroForShortcut
import dev.lilrajoo.routines.shortcuts.surfaceMacros
import dev.lilrajoo.routines.ui.blocks.gradientFor
import kotlinx.coroutines.flow.map
import kotlin.coroutines.cancellation.CancellationException

/** One macro as the widget shows it. */
data class MacroChip(val id: Long, val name: String, val color: Color)

/** The widget chips: the first few macros in list order. Pure so tests can cover it. */
fun macroChipsFor(macros: List<Triple<Long, String, Int>>): List<MacroChip> =
    surfaceMacros(macros).map { (id, name, color) -> MacroChip(id, name, gradientFor(color).first) }

class MacrosWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as RoutinesApp).container
        val initial = try {
            macroChipsFor(container.ruleDao.all().filter { it.kind == RuleKind.MACRO.name }.map { Triple(it.id, it.name, it.color) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Reading macros for the widget failed", e)
            emptyList()
        }
        provideContent {
            val chips = remember {
                container.ruleDao.observeByKind(RuleKind.MACRO.name).map { list -> macroChipsFor(list.map { Triple(it.id, it.name, it.color) }) }
            }.collectAsState(initial).value
            Content(chips)
        }
    }

    @Composable
    private fun Content(chips: List<MacroChip>) {
        Column(GlanceModifier.fillMaxSize().background(ColorProvider(Color(0xFFFFF8F5))).cornerRadius(24.dp).padding(10.dp)) {
            if (chips.isEmpty()) {
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No macros yet", style = TextStyle(color = ColorProvider(Color(0xFF7A6A63)), fontSize = 14.sp))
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
    private fun Chip(chip: MacroChip, modifier: GlanceModifier) {
        Box(
            modifier.fillMaxSize().background(ColorProvider(chip.color)).cornerRadius(20.dp)
                .clickable(actionRunCallback<RunMacroAction>(actionParametersOf(MACRO_ID_KEY to chip.id))),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column(GlanceModifier.padding(horizontal = 12.dp)) {
                Text(chip.name, maxLines = 1, style = TextStyle(color = ColorProvider(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Medium))
                Text("Run", style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp))
            }
        }
    }

    companion object {
        private const val TAG = "MacrosWidget"
        val MACRO_ID_KEY = ActionParameters.Key<Long>("macro_id")
    }
}

/** Widget tap: runs that macro, then redraws. */
class RunMacroAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[MacrosWidget.MACRO_ID_KEY] ?: return
        try {
            val container = (context.applicationContext as RoutinesApp).container
            runMacroForShortcut(context, container, id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("RunMacroAction", "Running a macro from the widget failed", e)
        }
        MacrosWidget().updateAll(context)
    }
}

class MacrosWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MacrosWidget()
}
