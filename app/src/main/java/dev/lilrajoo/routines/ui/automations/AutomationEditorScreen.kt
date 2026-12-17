package dev.lilrajoo.routines.ui.automations

import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.engine.AndroidBlockContext
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.RuleKind
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import dev.lilrajoo.routines.engine.unmetText
import dev.lilrajoo.routines.ui.blocks.BlockSection
import dev.lilrajoo.routines.ui.blocks.ColorPicker
import dev.lilrajoo.routines.ui.blocks.IconPicker
import dev.lilrajoo.routines.ui.blocks.refs
import dev.lilrajoo.routines.ui.blocks.rememberParamOptions
import dev.lilrajoo.routines.ui.blocks.ruleDraftSaver
import dev.lilrajoo.routines.ui.rules.RuleDraft
import dev.lilrajoo.routines.ui.rules.MacroTemplates
import dev.lilrajoo.routines.ui.rules.RuleTemplates
import dev.lilrajoo.routines.ui.rules.toDraft
import dev.lilrajoo.routines.ui.rules.toEntity
import dev.lilrajoo.routines.ui.rules.validateRule
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "AutomationEditor"
internal const val ALARMS_FAILED = "Saved, but alarms could not be updated"
private const val SAVE_FAILED = "Could not save"

/** Re-arms time alarms and geofences after rules changed; reports a failure through [notify]. Never throws. */
internal suspend fun afterRulesChanged(context: Context, container: AppContainer, notify: (String) -> Unit) {
    var ok = TimeTriggerScheduler.rearmAllSafely(context)
    try {
        container.geofenceManager.registerAll()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Re-registering geofences failed", e)
        ok = false
    }
    if (!ok) notify(ALARMS_FAILED)
}

/**
 * Edits an automation (① When, ② Do, ③ Only if) or, for [RuleKind.MACRO], a macro (name, colour, icon, ② Do).
 * [ruleId] 0 creates a new one of [kind]; an existing rule keeps its own kind.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationEditorScreen(
    container: AppContainer,
    ruleId: Long,
    kind: RuleKind,
    templateId: String? = null,
    onDone: () -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val registry = container.registry
    val scope = rememberCoroutineScope()
    val options = rememberParamOptions(container)
    val refs = remember(options) { options.refs() }

    var draft by rememberSaveable(ruleId, templateId, stateSaver = ruleDraftSaver(registry)) {
        mutableStateOf<RuleDraft?>(
            if (ruleId == 0L) (RuleTemplates + MacroTemplates).firstOrNull { it.id == templateId }?.toDraft(registry) ?: RuleDraft.empty(kind) else null,
        )
    }
    var loadFailed by rememberSaveable(ruleId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable(ruleId) { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // The saved version, to tell when "Run now" would not include the user's edits. Null until loaded.
    var saved by remember(ruleId) { mutableStateOf<RuleDraft?>(null) }
    var unmet by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(ruleId) {
        if (draft == null) {
            val loaded = try {
                container.ruleDao.byId(ruleId)?.toDraft(registry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Loading the rule failed", e)
                null
            }
            if (loaded == null) loadFailed = true else { draft = loaded; saved = loaded }
        }
    }

    val isMacro = (draft?.kind ?: kind) == RuleKind.MACRO
    val noun = if (isMacro) "macro" else "automation"

    fun save(d: RuleDraft) {
        busy = true
        scope.launch {
            try {
                // Read the stored row now so fields the editor doesn't show (last run) are kept.
                val base = if (d.id == 0L) null else container.ruleDao.byId(d.id)
                container.ruleDao.upsert(d.toEntity(registry, base))
                afterRulesChanged(context, container, notify)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                error = e.message ?: SAVE_FAILED
                busy = false
            } catch (e: Exception) {
                Log.e(TAG, "Saving failed", e)
                error = SAVE_FAILED
                busy = false
            }
        }
    }

    /** Runs the saved automation's actions now, ignoring its triggers; reports through [notify]. */
    fun runNow(name: String) {
        container.appScope.launch {
            val ok = try {
                container.engine.run(ruleId, AndroidBlockContext(context, container.settings), cause = "Run now")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Run now failed", e)
                false
            }
            notify(if (ok) "Ran $name" else "$name had problems \u2014 see Log")
        }
    }

    fun requestRunNow(d: RuleDraft) {
        if (saved != null && saved != d) {
            notify("Save first \u2014 Run now uses the saved version")
            return
        }
        scope.launch {
            val failed = try {
                container.engine.unmetConditions(ruleId, AndroidBlockContext(context, container.settings))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Checking conditions failed", e)
                emptyList()
            }
            if (failed.isEmpty()) runNow(d.name) else unmet = failed
        }
    }

    fun delete(id: Long) {
        busy = true
        scope.launch {
            try {
                val entity = container.ruleDao.byId(id)
                if (entity != null) container.ruleDao.delete(entity)
                try {
                    TimeTriggerScheduler.cancel(context, id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Cancelling alarms failed", e)
                    notify(ALARMS_FAILED)
                }
                afterRulesChanged(context, container, notify)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deleting failed", e)
                error = "Could not delete"
                busy = false
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            val current = draft
            val problems = current?.let { validateRule(it, refs) }.orEmpty()
            TopAppBar(
                title = { Text(if (ruleId == 0L) "New $noun" else "Edit $noun") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (ruleId != 0L && current != null) {
                        IconButton(enabled = !busy, onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete $noun")
                        }
                    }
                    if (ruleId != 0L && current != null && !isMacro) {
                        TextButton(enabled = !busy, onClick = { requestRunNow(current) }) { Text("Run now") }
                    }
                    TextButton(
                        enabled = current != null && problems.isEmpty() && !busy,
                        onClick = { current?.let(::save) },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        val current = draft
        if (current == null) {
            Text(
                if (loadFailed) "This $noun is gone or uses a block that is no longer available." else "Loading\u2026",
                modifier = Modifier.padding(padding).padding(16.dp),
            )
            return@Scaffold
        }
        val problems = validateRule(current, refs)
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = current.name,
                onValueChange = { draft = current.copy(name = it) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (isMacro) {
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                ColorPicker(current.color) { draft = current.copy(color = it) }
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                IconPicker(current.icon, current.color) { draft = current.copy(icon = it) }
            } else {
                BlockSection(
                    title = "\u2460 When",
                    subtitle = "Any of these starts it",
                    kind = Kind.TRIGGER,
                    blocks = current.triggers,
                    specs = registry.specs(Kind.TRIGGER),
                    options = options,
                    control = container.systemControl,
                    numbered = false,
                    onChange = { draft = current.copy(triggers = it) },
                )
            }
            BlockSection(
                title = "\u2461 Do",
                subtitle = "In this order",
                kind = Kind.ACTION,
                blocks = current.actions,
                specs = registry.specs(Kind.ACTION),
                options = options,
                control = container.systemControl,
                numbered = true,
                onChange = { draft = current.copy(actions = it) },
            )
            if (!isMacro) {
                BlockSection(
                    title = "\u2462 Only if",
                    subtitle = "Optional; all must be true",
                    kind = Kind.CONDITION,
                    blocks = current.conditions,
                    specs = registry.specs(Kind.CONDITION),
                    options = options,
                    control = container.systemControl,
                    numbered = false,
                    onChange = { draft = current.copy(conditions = it) },
                )
            }
            ProblemList(problems)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(24.dp))
        }
    }

    unmet?.let { failed ->
        val name = draft?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { unmet = null },
            title = { Text("Run now?") },
            text = { Text(unmetText(failed) + ". Run its actions anyway?") },
            confirmButton = { TextButton(onClick = { unmet = null; runNow(name) }) { Text("Run anyway") } },
            dismissButton = { TextButton(onClick = { unmet = null }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete $noun?") },
            text = { Text("\"${draft?.name.orEmpty()}\" will be removed.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; delete(ruleId) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun ProblemList(problems: List<String>) {
    if (problems.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Still missing:", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
        problems.forEach { Text("\u2022 $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
