package dev.lilrajoo.routines.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import android.util.Log
import kotlin.coroutines.cancellation.CancellationException
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.PlaceEntity
import dev.lilrajoo.routines.engine.BlockRegistry
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.TimeTriggerScheduler
import dev.lilrajoo.routines.engine.blocks.TIME_FORMAT
import dev.lilrajoo.routines.engine.blocks.parseTimeOrNull
import java.time.LocalTime
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class BlockDto(val id: String, val config: Map<String, String>)

@Serializable
private data class DraftDto(
    val id: Long,
    val name: String,
    val enabled: Boolean,
    val trigger: BlockDto?,
    val conditions: List<BlockDto>,
    val actions: List<BlockDto>,
)

/** Keeps the draft across rotation and process death. "" stands for "not loaded yet". */
private fun draftSaver(registry: BlockRegistry): Saver<RuleDraft?, String> {
    fun BlockDraft.dto() = BlockDto(spec.id, config)
    fun BlockDto.block() = registry.spec(id)?.let { BlockDraft(it, config) }
    return Saver(
        save = { d ->
            if (d == null) "" else Json.encodeToString(
                DraftDto.serializer(),
                DraftDto(d.id, d.name, d.enabled, d.trigger?.dto(), d.conditions.map { it.dto() }, d.actions.map { it.dto() }),
            )
        },
        restore = { text ->
            if (text.isEmpty()) {
                null
            } else {
                val dto = Json.decodeFromString(DraftDto.serializer(), text)
                RuleDraft(
                    dto.id,
                    dto.name,
                    dto.enabled,
                    dto.trigger?.block(),
                    dto.conditions.mapNotNull { it.block() },
                    dto.actions.mapNotNull { it.block() },
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleEditorScreen(
    container: AppContainer,
    ruleId: Long,
    onDone: () -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val registry = container.registry
    val scope = rememberCoroutineScope()
    val places by container.placeDao.observePlaces().collectAsState(initial = emptyList())

    val placeIds = remember(places) { places.map { it.id }.toSet() }

    var draft by rememberSaveable(ruleId, stateSaver = draftSaver(registry)) {
        mutableStateOf<RuleDraft?>(if (ruleId == 0L) RuleDraft.empty() else null)
    }
    var loadFailed by rememberSaveable(ruleId) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by rememberSaveable(ruleId) { mutableStateOf<String?>(null) }

    LaunchedEffect(ruleId) {
        if (draft == null) {
            val loaded = container.ruleDao.byId(ruleId)?.toDraft(registry)
            if (loaded == null) loadFailed = true else draft = loaded
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            val current = draft
            val problems = current?.let { validateRule(it, placeIds) }.orEmpty()
            TopAppBar(
                title = { Text(if (ruleId == 0L) "New rule" else "Edit rule") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        enabled = current != null && problems.isEmpty() && !saving,
                        onClick = {
                            val d = current ?: return@TextButton
                            saving = true
                            scope.launch {
                                try {
                                    container.ruleDao.upsert(d.toEntity(registry))
                                    if (!TimeTriggerScheduler.rearmAllSafely(context)) notify(ALARM_FAILED)
                                    onDone()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: IllegalArgumentException) {
                                    saveFailed = e.message ?: "Could not save"
                                    saving = false
                                } catch (e: Exception) {
                                    // Database errors (disk full, locked) must not crash the app or leave Save stuck.
                                    Log.e("RuleEditor", "Saving the rule failed", e)
                                    saveFailed = "Could not save"
                                    saving = false
                                }
                            }
                        },
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        val current = draft
        if (current == null) {
            Text(
                if (loadFailed) "This rule uses a block that is no longer available." else "Loading...",
                modifier = Modifier.padding(padding).padding(16.dp),
            )
            return@Scaffold
        }
        val problems = validateRule(current, placeIds)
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

            SectionTitle("When")
            val trigger = current.trigger
            if (trigger != null) {
                BlockCard(
                    block = trigger,
                    places = places,
                    onChange = { draft = current.copy(trigger = it) },
                    onRemove = { draft = current.copy(trigger = null) },
                )
            } else {
                BlockPicker("Pick trigger", registry.specs(Kind.TRIGGER)) { draft = current.copy(trigger = BlockDraft(it)) }
            }

            SectionTitle("Only if (optional)")
            current.conditions.forEachIndexed { i, block ->
                BlockCard(
                    block = block,
                    places = places,
                    onChange = { draft = current.copy(conditions = current.conditions.replaced(i, it)) },
                    onRemove = { draft = current.copy(conditions = current.conditions.filterIndexed { j, _ -> j != i }) },
                )
            }
            BlockPicker("Add condition", registry.specs(Kind.CONDITION)) {
                draft = current.copy(conditions = current.conditions + BlockDraft(it))
            }

            SectionTitle("Then")
            current.actions.forEachIndexed { i, block ->
                BlockCard(
                    block = block,
                    places = places,
                    onChange = { draft = current.copy(actions = current.actions.replaced(i, it)) },
                    onRemove = { draft = current.copy(actions = current.actions.filterIndexed { j, _ -> j != i }) },
                )
            }
            BlockPicker("Add action", registry.specs(Kind.ACTION)) {
                draft = current.copy(actions = current.actions + BlockDraft(it))
            }

            if (problems.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Still missing:", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                    problems.forEach { Text("\u2022 $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
            saveFailed?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

private fun <T> List<T>.replaced(index: Int, value: T): List<T> = mapIndexed { i, old -> if (i == index) value else old }

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun BlockPicker(label: String, specs: List<BlockSpec>, onPick: (BlockSpec) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            specs.forEach { spec ->
                DropdownMenuItem(text = { Text(spec.label) }, onClick = { open = false; onPick(spec) })
            }
        }
    }
}

@Composable
private fun BlockCard(
    block: BlockDraft,
    places: List<PlaceEntity>,
    onChange: (BlockDraft) -> Unit,
    onRemove: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(block.spec.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Remove ${block.spec.label}") }
        }
        block.spec.params.forEach { param ->
            if (param.onlyWhen?.let { (k, v) -> block.config[k] != v } == true) return@forEach
            ParamEditor(
                param = param,
                value = block.config[param.key].orEmpty(),
                places = places,
                onChange = { onChange(block.copy(config = block.config + (param.key to it))) },
            )
        }
    }
}

@Composable
private fun ParamEditor(param: ParamSpec, value: String, places: List<PlaceEntity>, onChange: (String) -> Unit) {
    when (param.type) {
        ParamType.TEXT, ParamType.APP, ParamType.MACRO, ParamType.MODE -> OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(param.label) },
            modifier = Modifier.fillMaxWidth(),
        )
        ParamType.CHOICE -> Column {
            Text(param.label, style = MaterialTheme.typography.labelMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                param.choices.forEachIndexed { i, choice ->
                    SegmentedButton(
                        selected = value == choice,
                        onClick = { onChange(choice) },
                        shape = SegmentedButtonDefaults.itemShape(i, param.choices.size),
                    ) { Text(choice) }
                }
            }
        }
        ParamType.NUMBER -> OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(param.label) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        ParamType.PLACE -> PlaceDropdown(param.label, value, places, onChange)
        ParamType.TIME -> TimeField(param.label, value, onChange)
    }
}

@Composable
private fun PlaceDropdown(label: String, value: String, places: List<PlaceEntity>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selected = places.firstOrNull { it.id.toString() == value }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { open = true }) { Text(selected?.name ?: "Pick a place") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                if (places.isEmpty()) DropdownMenuItem(text = { Text("No places defined yet") }, onClick = { open = false })
                places.forEach { place ->
                    DropdownMenuItem(text = { Text(place.name) }, onClick = { open = false; onChange(place.id.toString()) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { open = true }) { Text(value.ifEmpty { "Pick a time" }) }
    }
    if (open) {
        val initial = parseTimeOrNull(value) ?: LocalTime.of(8, 0)
        val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    open = false
                    onChange(LocalTime.of(state.hour, state.minute).format(TIME_FORMAT))
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}
