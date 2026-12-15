package dev.lilrajoo.routines.ui.rules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
    onNewRoutineFromTemplate: (String) -> Unit,
    onNewModeFromTemplate: (String) -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val automations by remember { container.ruleDao.observeByKind(RuleKind.AUTOMATION.name) }.collectAsState(initial = null)
    val modes by remember { container.modeDao.observeModes() }.collectAsState(initial = emptyList())
    val active by container.modeManager.active.collectAsState(initial = null)
    val places by remember { container.placeDao.observePlaces() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    var showTemplates by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (showTemplates) TemplatePicker(
        onPickRoutine = { showTemplates = false; onNewRoutineFromTemplate(it) },
        onPickMode = { showTemplates = false; onNewModeFromTemplate(it) },
        onDismiss = { showTemplates = false },
    )

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Routines") },
                actions = {
                    androidx.compose.material3.TextButton(onClick = { showTemplates = true }) { Text("Templates") }
                    IconButton(onClick = onOpenPlaces) { Icon(Icons.Filled.Place, contentDescription = "Places") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onEditRule(0L) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Routine") },
                shape = dev.lilrajoo.routines.ui.theme.Radii.card,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "modes-label") { SectionLabel("Modes") }
            item(key = "modes") {
                TileGrid(columns = 2, items = modes + AddTile) { item, m ->
                    if (item is ModeEntity) {
                        val on = active?.modeId == item.id
                        GradientTile(
                            item.name, if (on) "On" else "Off", item.color, item.icon, on, m, height = 92,
                            onClick = { toggleMode(container, item.id, notify) },
                            onLongClick = { onEditMode(item.id) },
                        )
                    } else {
                        AddTileBox("New mode", m, height = 92) { onEditMode(0L) }
                    }
                }
            }
            val list = automations
            if (list != null && list.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "No routines yet",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
            groupByCategory(list.orEmpty()) { it.category }.forEach { (category, rules) ->
                val isCollapsed = collapsed[category] == true
                item(key = "cat:$category") {
                    Row(
                        Modifier.fillMaxWidth().clickable { collapsed[category] = !isCollapsed }.padding(top = 12.dp, bottom = 2.dp),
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
                            onClick = { onEditRule(rule.id) },
                            onToggle = { on -> scope.launch { setRuleEnabled(context, container, rule, on, notify) } },
                        )
                    }
                }
            }
        }
    }
}
