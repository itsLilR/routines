package dev.lilrajoo.routines.ui.home

import android.content.Context
import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import dev.lilrajoo.routines.ui.theme.Motion
import dev.lilrajoo.routines.ui.theme.motionSpring
import dev.lilrajoo.routines.ui.theme.rememberReduceMotion
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.engine.AndroidBlockContext
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.system.Ringer
import dev.lilrajoo.routines.ui.automations.afterRulesChanged
import dev.lilrajoo.routines.ui.blocks.gradientFor
import dev.lilrajoo.routines.ui.blocks.iconFor
import dev.lilrajoo.routines.ui.rules.RuleTemplates
import dev.lilrajoo.routines.ui.theme.Accent
import dev.lilrajoo.routines.ui.theme.Radii
import dev.lilrajoo.routines.ui.theme.RoutinesAccents
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private const val TAG = "Home"
private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun formatHhMm(millis: Long): String = HHMM.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** Runs a macro in the app scope (it outlives the screen) and reports the outcome. */
fun runMacro(context: Context, container: AppContainer, rule: RuleEntity, notify: (String) -> Unit) {
    val app = context.applicationContext
    container.appScope.launch {
        val ok = try {
            container.engine.run(rule.id, AndroidBlockContext(app, container.settings))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Running macro failed", e)
            false
        }
        notify(if (ok) "Ran ${rule.name}" else "${rule.name} had problems — see Log")
    }
}

/** Toggles a mode in the app scope. */
fun toggleMode(container: AppContainer, id: Long, notify: (String) -> Unit) {
    container.appScope.launch {
        try {
            container.modeManager.toggle(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Switching mode failed", e)
            notify("Couldn't switch the mode — see Log")
        }
    }
}

/** Switches the active mode off in the app scope. */
fun stopMode(container: AppContainer, notify: (String) -> Unit) {
    container.appScope.launch {
        try {
            container.modeManager.stop()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Switching mode off failed", e)
            notify("Couldn't switch the mode off \u2014 see Log")
        }
    }
}

/** Switches an automation on/off and re-arms alarms and geofences. */
suspend fun setRuleEnabled(context: Context, container: AppContainer, rule: RuleEntity, enabled: Boolean, notify: (String) -> Unit) {
    try {
        container.ruleDao.setEnabled(rule.id, enabled)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Changing the rule failed", e)
        notify("Could not update the automation")
        return
    }
    afterRulesChanged(context.applicationContext, container, notify)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: AppContainer,
    onEditMacro: (Long) -> Unit,
    onEditAutomation: (Long) -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status by remember { liveStatusFlow(context, container) }.collectAsStateWithLifecycle(initialValue = null)
    val macros by remember { container.ruleDao.observeByKind(RuleKind.MACRO.name) }.collectAsState(initial = emptyList())
    val automations by remember { container.ruleDao.observeByKind(RuleKind.AUTOMATION.name) }.collectAsState(initial = emptyList())
    val activeMode by remember {
        combine(container.modeManager.active, container.modeDao.observeModes()) { a, modes ->
            a?.let { act -> modes.firstOrNull { it.id == act.modeId }?.let { it to act.startedMillis } }
        }
    }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    Scaffold(modifier = modifier, topBar = { TopAppBar(title = { Text("Home") }, actions = { dev.lilrajoo.routines.ui.water.StreakBadge(container) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionLabel("Right now")
            activeMode?.let { (mode, since) ->
                ActiveModeCard(mode, since) { stopMode(container, notify) }
            }
            status?.let { StatusGrid(it) }

            SectionLabel("Macros")
            if (macros.isEmpty()) {
                Text("No macros yet", style = MaterialTheme.typography.titleMedium)
                Text(
                    "A macro is a set of actions you run with one tap. Create one in the Automate tab.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TileGrid(columns = 3, items = macros) { item, m ->
                if (item is RuleEntity) {
                    GradientTile(item.name, null, item.color, item.icon, true, m, height = 78,
                        onClick = { runMacro(context, container, item, notify) },
                        onLongClick = { onEditMacro(item.id) })
                }
            }

            SectionLabel("Automations")
            if (automations.isEmpty()) {
                Text("No automations yet", style = MaterialTheme.typography.titleMedium)
                Text(
                    "An automation runs actions by itself when something happens. Create one in the Automate tab.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            automations.forEach { rule ->
                AutomationCard(rule, subtitle = lastRanLabel(rule.lastRunMillis, rule.lastRunOk, ::formatHhMm),
                    onClick = { onEditAutomation(rule.id) },
                    onToggle = { on -> scope.launch { setRuleEnabled(context, container, rule, on, notify) } })
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
    )
}

@Composable
private fun ActiveModeCard(mode: ModeEntity, since: Long, onTurnOff: () -> Unit) {
    val (a, b) = gradientFor(mode.color)
    Row(
        Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(a, b)), Radii.hero).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(iconFor(mode.icon), contentDescription = null, tint = Color.White)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text("Mode", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            Text("${mode.name} · since ${formatHhMm(since)}", style = MaterialTheme.typography.titleMedium, color = Color.White)
        }
        FilledTonalButton(onClick = onTurnOff) { Text("Turn off") }
    }
}

@Composable
private fun StatusGrid(s: LiveStatus) {
    val ringer = when (s.ringer) {
        Ringer.RING -> "Ring"
        Ringer.VIBRATE -> "Vibrate"
        Ringer.SILENT -> "Silent"
        null -> "Unknown"
    }
    val cells = listOf(
        Triple("Battery", s.batteryPct?.let { "$it%" + if (s.charging) " · charging" else "" } ?: "Unknown", Accent.BATTERY),
        Triple("Wi-Fi", if (!s.networkKnown) "Unavailable" else (s.wifiName ?: "Not connected"), Accent.NETWORK),
        Triple("Place", s.placeName?.let { "At $it" } ?: "Not at a place", Accent.PLACE),
        Triple("Location", if (s.locationOn) "On" else "Off", Accent.PLACE),
        Triple("VPN", if (!s.networkKnown) "Unavailable" else if (s.vpnOn) "Connected" else "Off", Accent.NETWORK),
        Triple("Ringer", ringer, Accent.SOUND),
    )
    cells.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, value, accent) ->
                InfoCard(label, value, accent, Modifier.weight(1f)) {
                    if (label == "Battery" && s.batteryPct != null) {
                        AccentProgress(s.batteryPct / 100f, accent)
                    }
                }
            }
        }
    }
    InfoCard("Water today", "${s.waterMl} / ${s.waterGoalMl} ml", Accent.WATER, Modifier.fillMaxWidth()) {
        if (s.waterGoalMl > 0) {
            AccentProgress((s.waterMl.toFloat() / s.waterGoalMl).coerceIn(0f, 1f), Accent.WATER)
        }
    }
}

@Composable
private fun InfoCard(label: String, value: String, accent: Accent, modifier: Modifier, extra: @Composable () -> Unit = {}) {
    val tones = RoutinesAccents[accent]
    Card(modifier, shape = Radii.card, colors = CardDefaults.cardColors(containerColor = tones.container, contentColor = tones.onContainer)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = tones.onContainer.copy(alpha = 0.75f))
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            extra()
        }
    }
}

@Composable
private fun AccentProgress(fraction: Float, accent: Accent) {
    val tones = RoutinesAccents[accent]
    LinearProgressIndicator(
        progress = { fraction },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(6.dp),
        color = tones.strong,
        trackColor = tones.onContainer.copy(alpha = 0.15f),
        strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
    )
}

/** Marker for the dashed "＋ New …" tile at the end of a grid. */
object AddTile

@Composable
fun TileGrid(columns: Int, items: List<Any>, tile: @Composable (Any, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile(it, Modifier.weight(1f)) }
                // Keep a short last row the same tile width as the others.
                repeat(columns - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A tile in the item's own colour when [on], muted otherwise. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GradientTile(
    title: String,
    subtitle: String?,
    color: Int,
    icon: String,
    on: Boolean,
    modifier: Modifier,
    height: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val (a, b) = gradientFor(color)
    val bg = if (on) Brush.linearGradient(listOf(a, b))
    else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHigh))
    val fg = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    val reduce = rememberReduceMotion()
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val pulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val scale by animateFloatAsState(
        if (pressed) Motion.PRESS_SCALE else 1f,
        motionSpring(reduce, Spring.StiffnessMedium), label = "tileScale",
    )
    // A quick success pulse after a tap: grows a touch and flashes brighter, then settles.
    fun pulseNow() {
        if (reduce) return
        scope.launch {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(Motion.FAST_MS))
            pulse.animateTo(0f, tween(Motion.MEDIUM_MS))
        }
    }
    Column(
        modifier.height(height.dp)
            .graphicsLayer {
                val s = scale * (1f + (Motion.PULSE_PEAK - 1f) * pulse.value)
                scaleX = s; scaleY = s
            }
            .background(bg, Radii.tile)
            .drawWithContent {
                drawContent()
                if (pulse.value > 0f) drawRect(Color.White.copy(alpha = 0.18f * pulse.value))
            }
            .combinedClickable(
                interactionSource = press, indication = LocalIndication.current,
                onClick = { pulseNow(); onClick() }, onLongClick = onLongClick, onLongClickLabel = "Edit",
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(iconFor(icon), contentDescription = null, tint = if (on) Color.White else a, modifier = Modifier.size(22.dp))
        Column {
            Text(title, color = fg, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, color = fg.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 1) }
        }
    }
}

@Composable
fun AddTileBox(label: String, modifier: Modifier, height: Int, onClick: () -> Unit) {
    Box(
        modifier.height(height.dp)
            .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, Radii.tile)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun AutomationCard(rule: RuleEntity, subtitle: String, onClick: () -> Unit, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val tones = RoutinesAccents[Accent.MODE]
    Card(
        onClick = onClick,
        shape = Radii.card,
        colors = CardDefaults.cardColors(containerColor = tones.container, contentColor = tones.onContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(rule.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tones.onContainer.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = rule.enabled, onCheckedChange = onToggle)
        }
    }
}
