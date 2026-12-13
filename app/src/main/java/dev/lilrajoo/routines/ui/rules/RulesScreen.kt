package dev.lilrajoo.routines.ui.rules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import android.util.Log
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.RuleEntity
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import kotlinx.coroutines.launch

const val SAVE_FAILED = "Could not update the rule"
const val ALARM_FAILED = "Saved, but the time alarm couldn't be set"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    container: AppContainer,
    onOpenPlaces: () -> Unit,
    onOpenAbout: () -> Unit,
    onEditRule: (Long) -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val rules by container.ruleDao.observeAll().collectAsState(initial = emptyList())
    val places by container.placeDao.observePlaces().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<RuleEntity?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Routines") },
                actions = {
                    IconButton(onClick = onOpenPlaces) { Icon(Icons.Filled.Place, contentDescription = "Places") }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("About") },
                            onClick = { menuOpen = false; onOpenAbout() },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEditRule(0L) }) {
                Icon(Icons.Filled.Add, contentDescription = "New rule")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (rules.isEmpty()) {
                Text(
                    "No rules yet. Tap + to build one.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(rules, key = { it.id }) { rule ->
                    val summary = remember(rule, places) {
                        rule.toDraft(container.registry)
                            ?.let { draft ->
                                summarize(draft) { id -> places.firstOrNull { it.id.toString() == id }?.name ?: "(deleted place)" }
                            }
                            ?: "Uses a block that is no longer available"
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { onEditRule(rule.id) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.titleMedium)
                            Text(summary, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    try {
                                        container.ruleDao.setEnabled(rule.id, enabled)
                                        if (!TimeTriggerScheduler.rearmAllSafely(context)) notify(ALARM_FAILED)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.e("RulesScreen", "Changing the rule failed", e)
                                        notify(SAVE_FAILED)
                                    }
                                }
                            },
                        )
                        IconButton(onClick = { deleting = rule }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${rule.name}")
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    deleting?.let { rule ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete rule?") },
            text = { Text("\"${rule.name}\" will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch {
                        try {
                            container.ruleDao.delete(rule)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e("RulesScreen", "Deleting the rule failed", e)
                            notify(SAVE_FAILED)
                            return@launch
                        }
                        val cancelled = try {
                            TimeTriggerScheduler.cancel(context, rule.id)
                            true
                        } catch (e: Exception) {
                            false
                        }
                        if (!TimeTriggerScheduler.rearmAllSafely(context) || !cancelled) notify(ALARM_FAILED)
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}
