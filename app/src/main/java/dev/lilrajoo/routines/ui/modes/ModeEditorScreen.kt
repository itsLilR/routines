package dev.lilrajoo.routines.ui.modes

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
import androidx.compose.runtime.collectAsState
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
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import dev.lilrajoo.routines.ui.automations.ProblemList
import dev.lilrajoo.routines.ui.blocks.BlockSection
import dev.lilrajoo.routines.ui.blocks.ColorPicker
import dev.lilrajoo.routines.ui.blocks.IconPicker
import dev.lilrajoo.routines.ui.blocks.modeDraftSaver
import dev.lilrajoo.routines.ui.blocks.refs
import dev.lilrajoo.routines.ui.blocks.rememberParamOptions
import dev.lilrajoo.routines.ui.rules.ModeDraft
import dev.lilrajoo.routines.ui.rules.toDraft
import dev.lilrajoo.routines.ui.rules.toEntity
import dev.lilrajoo.routines.ui.rules.validateMode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "ModeEditor"

/**
 * Edits a mode: name, colour, icon, the restorable changes applied "While on", and its start/end triggers.
 *
 * An active mode may be edited freely: its restore record is self-contained, so switching it off later
 * undoes exactly what was applied when it started. Deleting an active mode switches it off (restoring) first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeEditorScreen(
    container: AppContainer,
    modeId: Long,
    templateId: String? = null,
    onDone: () -> Unit,
    notify: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val registry = container.registry
    val scope = rememberCoroutineScope()
    val options = rememberParamOptions(container)
    val refs = remember(options) { options.refs() }
    val active by container.modeManager.active.collectAsState(initial = null)
    val isActive = modeId != 0L && active?.modeId == modeId

    var draft by rememberSaveable(modeId, stateSaver = modeDraftSaver(registry)) {
        mutableStateOf<ModeDraft?>(
            if (modeId == 0L) ModeTemplates.firstOrNull { it.id == templateId }?.toDraft(registry)
                ?: ModeDraft(0, "", 0, "", emptyList(), emptyList(), emptyList())
            else null,
        )
    }
    var loadFailed by rememberSaveable(modeId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable(modeId) { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(modeId) {
        if (draft == null) {
            val loaded = try {
                container.modeDao.byId(modeId)?.toDraft(registry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Loading the mode failed", e)
                null
            }
            if (loaded == null) loadFailed = true else draft = loaded
        }
    }

    suspend fun rearm(done: String) {
        if (!TimeTriggerScheduler.rearmAllSafely(context)) notify("$done, but alarms could not be updated")
    }

    fun save(d: ModeDraft) {
        busy = true
        scope.launch {
            try {
                val order = if (d.id == 0L) container.modeDao.modes().maxOfOrNull { it.sortOrder + 1 } ?: 0 else d.sortOrder
                container.modeDao.upsert(d.copy(sortOrder = order).toEntity(registry))
                rearm("Saved")
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                error = e.message ?: "Could not save"
                busy = false
            } catch (e: Exception) {
                Log.e(TAG, "Saving the mode failed", e)
                error = "Could not save"
                busy = false
            }
        }
    }

    fun delete() {
        busy = true
        scope.launch {
            try {
                container.modeManager.deleteMode(modeId)
                try {
                    TimeTriggerScheduler.cancelMode(context, modeId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Cancelling mode alarms failed", e)
                    notify("Deleted, but its alarms could not be cancelled")
                }
                rearm("Deleted")
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deleting the mode failed", e)
                error = "Could not delete"
                busy = false
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            val current = draft
            val problems = current?.let { validateMode(it, refs) }.orEmpty()
            TopAppBar(
                title = { Text(if (modeId == 0L) "New mode" else "Edit mode") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (modeId != 0L && current != null) {
                        IconButton(enabled = !busy, onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete mode")
                        }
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
                if (loadFailed) "This mode is gone or uses a block that is no longer available." else "Loading\u2026",
                modifier = Modifier.padding(padding).padding(16.dp),
            )
            return@Scaffold
        }
        val triggerSpecs = registry.specs(Kind.TRIGGER)
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isActive) {
                Text(
                    "${current.name} is on. Changes apply the next time it starts; switching it off still restores what it changed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = current.name,
                onValueChange = { draft = current.copy(name = it) },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Colour", style = MaterialTheme.typography.labelLarge)
            ColorPicker(current.color) { draft = current.copy(color = it) }
            Text("Icon", style = MaterialTheme.typography.labelLarge)
            IconPicker(current.icon, current.color) { draft = current.copy(icon = it) }
            BlockSection(
                title = "While on",
                subtitle = "Undone when the mode switches off",
                kind = Kind.ACTION,
                blocks = current.changes,
                specs = registry.specs(Kind.ACTION).filter { it.restorable },
                options = options,
                control = container.systemControl,
                numbered = false,
                onChange = { draft = current.copy(changes = it) },
            )
            BlockSection(
                title = "Turn on automatically",
                subtitle = "Optional",
                kind = Kind.TRIGGER,
                blocks = current.startTriggers,
                specs = triggerSpecs,
                options = options,
                control = container.systemControl,
                numbered = false,
                onChange = { draft = current.copy(startTriggers = it) },
            )
            BlockSection(
                title = "Turn off automatically",
                subtitle = "Optional",
                kind = Kind.TRIGGER,
                blocks = current.endTriggers,
                specs = triggerSpecs,
                options = options,
                control = container.systemControl,
                numbered = false,
                onChange = { draft = current.copy(endTriggers = it) },
            )
            ProblemList(validateMode(current, refs))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete mode?") },
            text = {
                Text(
                    if (isActive) "\"${draft?.name.orEmpty()}\" is on. It will be turned off (restoring your settings) and removed."
                    else "\"${draft?.name.orEmpty()}\" will be removed.",
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false; delete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
