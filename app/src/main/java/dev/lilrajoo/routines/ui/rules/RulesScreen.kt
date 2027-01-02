package dev.lilrajoo.routines.ui.rules

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.lazy.LazyColumn
import dev.lilrajoo.routines.ui.theme.Motion
import dev.lilrajoo.routines.ui.theme.motionTween
import dev.lilrajoo.routines.ui.theme.rememberReduceMotion
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.ModeEntity
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.ui.home.AddTile
import dev.lilrajoo.routines.ui.home.AddTileBox
import dev.lilrajoo.routines.ui.home.AutomationCard
import dev.lilrajoo.routines.ui.home.GradientTile
import dev.lilrajoo.routines.ui.home.SectionLabel
import dev.lilrajoo.routines.ui.home.TileGrid
import dev.lilrajoo.routines.ui.home.setRuleEnabled
import dev.lilrajoo.routines.ui.home.toggleMode
import kotlinx.coroutines.launch

/** Automations grouped by category in first-seen order; a blank category goes to "Other", which comes last. */
fun <T> groupByCategory(items: List<T>, category: (T) -> String): List<Pair<String, List<T>>> {
    val groups = items.groupBy { category(it).trim().ifEmpty { "Other" } }
    return groups.entries.sortedBy { it.key == "Other" }.map { it.key to it.value }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    container: AppContainer,
    onOpenPlaces: () -> Unit,
    onEditRule: (Long) -> Unit,
    onEditMode: (Long) -> Unit,
    onEditMacro: (Long) -> Unit,
    onOpenTemplates: (TemplateKind) -> Unit,
    notify: (String) -> Unit,
    view: AutomateView,
    onViewChange: (AutomateView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val automations by remember { container.ruleDao.observeByKind(RuleKind.AUTOMATION.name) }.collectAsState(initial = null)
    val macros by remember { container.ruleDao.observeByKind(RuleKind.MACRO.name) }.collectAsState(initial = emptyList())
    val modes by remember { container.modeDao.observeModes() }.collectAsState(initial = emptyList())
    val active by container.modeManager.active.collectAsState(initial = null)
    val places by remember { container.placeDao.observePlaces() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    var menuMacro by remember { mutableStateOf<dev.lilrajoo.routines.data.RuleEntity?>(null) }

    menuMacro?.let { macro ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { menuMacro = null },
            title = { Text(macro.name) },
            text = {
                Column {
                    androidx.compose.material3.TextButton(onClick = { menuMacro = null; onEditMacro(macro.id) }) { Text("Edit") }
                    androidx.compose.material3.TextButton(onClick = {
                        menuMacro = null
                        val ok = dev.lilrajoo.routines.shortcuts.requestPinMacro(context, macro)
                        if (!ok) notify("Your launcher can't pin shortcuts")
                    }) { Text("Add to home screen") }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { menuMacro = null }) { Text("Cancel") } },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Automate") },
                actions = {
                    androidx.compose.material3.TextButton(onClick = {
                        onOpenTemplates(when (view) { AutomateView.MODES -> TemplateKind.MODE; AutomateView.AUTOMATIONS -> TemplateKind.AUTOMATION; AutomateView.MACROS -> TemplateKind.MACRO })
                    }) { Text("Templates") }
                    IconButton(onClick = onOpenPlaces) { Icon(Icons.Filled.Place, contentDescription = "Places") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { when (view) { AutomateView.MODES -> onEditMode(0L); AutomateView.AUTOMATIONS -> onEditRule(0L); AutomateView.MACROS -> onEditMacro(0L) } },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(view.single) },
                shape = dev.lilrajoo.routines.ui.theme.Radii.card,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
        ViewSwitch(view) { onViewChange(it) }
        val reduce = rememberReduceMotion()
        Crossfade(view, animationSpec = motionTween(reduce, Motion.FADE_MS), label = "automateView") { v ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (v == AutomateView.MODES) {
                if (modes.isEmpty()) item(key = "modes-empty") { EmptyHint("No modes yet", "A mode changes several settings while it is on, and puts them back when it ends.") }
                item(key = "modes") {
                    TileGrid(columns = 2, items = modes) { item, m ->
                        if (item is ModeEntity) {
                            val on = active?.modeId == item.id
                            GradientTile(
                                item.name, if (on) "On" else "Off", item.color, item.icon, on, m, height = 92,
                                onClick = { toggleMode(container, item.id, notify) },
                                onLongClick = { onEditMode(item.id) },
                            )
                        }
                    }
                }
            }
            if (v == AutomateView.MACROS) {
                if (macros.isEmpty()) item(key = "macros-empty") { EmptyHint("No macros yet", "A macro is a set of actions you run with one tap.") }
                item(key = "macros") {
                    TileGrid(columns = 3, items = macros) { item, m ->
                        if (item is dev.lilrajoo.routines.data.RuleEntity) {
                            GradientTile(item.name, null, item.color, item.icon, true, m, height = 78,
                                onClick = { dev.lilrajoo.routines.ui.home.runMacro(context, container, item, notify) },
                                onLongClick = { menuMacro = item })
                        }
                    }
                }
            }
            val list = if (v == AutomateView.AUTOMATIONS) automations else emptyList()
            if (v == AutomateView.AUTOMATIONS && list != null && list.isEmpty()) {
                item(key = "empty") { EmptyHint("No automations yet", "An automation runs actions by itself when something happens.") }
            }
            groupByCategory(list.orEmpty()) { it.category }.forEach { (category, rules) ->
                val isCollapsed = collapsed[category] == true
                item(key = "cat:$category") {
                    Row(
                        Modifier.animateItem().fillMaxWidth().clickable(role = Role.Button) { collapsed[category] = !isCollapsed }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            category.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        Icon(
                            if (isCollapsed) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                            contentDescription = if (isCollapsed) "Expand $category" else "Collapse $category",
                        )
                    }
                }
                if (!isCollapsed) {
                    items(rules, key = { it.id }) { rule ->
                        val summary = remember(rule, places) {
                            rule.toDraft(container.registry)
                                ?.let { draft ->
                                    summarize(draft) { id -> places.firstOrNull { it.id.toString() == id }?.name ?: "(deleted place)" }
                                }
                                ?: "Uses a block that is no longer available"
                        }
                        AutomationCard(
                            rule, summary,
                            modifier = Modifier.animateItem(),
                            onClick = { onEditRule(rule.id) },
                            onToggle = { on -> scope.launch { setRuleEnabled(context, container, rule, on, notify) } },
                        )
                    }
                }
            }
        }
        }
        }
    }
}

/** The three things this tab manages; [single] is the name used on the add button. */
enum class AutomateView(val label: String, val single: String) {
    MODES("Modes", "Mode"), AUTOMATIONS("Automations", "Automation"), MACROS("Macros", "Macro")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(selected: AutomateView, onSelect: (AutomateView) -> Unit) {
    androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        AutomateView.entries.forEachIndexed { index, v ->
            SegmentedButton(
                selected = v == selected,
                onClick = { onSelect(v) },
                icon = {},
                shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(index, AutomateView.entries.size),
            ) { Text(v.label) }
        }
    }
}

@Composable
private fun EmptyHint(title: String, text: String) {
    androidx.compose.foundation.layout.Column(Modifier.padding(top = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
