package dev.lilrajoo.routines.ui.blocks

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind
import dev.lilrajoo.routines.engine.ParamSpec
import dev.lilrajoo.routines.engine.ParamType
import dev.lilrajoo.routines.engine.blocks.TIME_FORMAT
import dev.lilrajoo.routines.engine.blocks.parseTimeOrNull
import dev.lilrajoo.routines.system.SystemControl
import dev.lilrajoo.routines.ui.rules.BlockDraft
import dev.lilrajoo.routines.ui.rules.DELETED
import java.time.LocalTime
import kotlin.math.roundToInt

/** A special access a block needs before it can work. */
enum class Permission(val settingsAction: String, val label: String) {
    POLICY(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, "Needs Do Not Disturb access"),
    WRITE_SETTINGS(Settings.ACTION_MANAGE_WRITE_SETTINGS, "Needs Modify system settings"),
    /** A normal runtime permission (Nearby devices), asked with the system dialog rather than a settings screen. */
    NEARBY("", "Needs Nearby devices permission to read the device name"),
}

/** Which special access the block [id] needs with [config], or null. */
fun permissionFor(id: String, config: Map<String, String>): Permission? = when (id) {
    "action.dnd" -> Permission.POLICY
    "action.ringer" -> if (config["mode"] == "silent") Permission.POLICY else null
    "action.volume" -> if (config["stream"] == "ring" || config["stream"] == "notification") Permission.POLICY else null
    "action.brightness", "action.rotate", "action.timeout" -> Permission.WRITE_SETTINGS
    "trigger.bluetooth_connected", "trigger.bluetooth_disconnected" -> if (config["name"].isNullOrBlank()) null else Permission.NEARBY
    else -> null
}

fun SystemControl.has(p: Permission): Boolean = when (p) {
    Permission.POLICY -> hasPolicyAccess()
    Permission.WRITE_SETTINGS -> canWriteSettings()
    Permission.NEARBY -> true // checked with the context in [hasPermission]
}

fun hasPermission(control: SystemControl, context: Context, p: Permission): Boolean =
    if (p == Permission.NEARBY) {
        context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } else control.has(p)

fun openPermissionSettings(context: Context, p: Permission) {
    val intent = Intent(p.settingsAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (p == Permission.WRITE_SETTINGS) intent.data = Uri.parse("package:${context.packageName}")
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Log.e("BlockRow", "Opening settings failed", e)
    }
}

/** Existing items offered for reference params, as (stored value, label). */
data class ParamOptions(
    val places: List<Pair<String, String>> = emptyList(),
    val macros: List<Pair<String, String>> = emptyList(),
    val modes: List<Pair<String, String>> = emptyList(),
    val apps: List<Pair<String, String>> = emptyList(),
    /** False while the installed apps are still loading. */
    val appsLoaded: Boolean = false,
    /** False while places, macros and modes are still loading; no "(deleted)" is shown until then. */
    val refsLoaded: Boolean = true,
)

/** Changes each time the screen resumes, e.g. when the user comes back from a settings screen. */
@Composable
fun rememberOnResume(): Int {
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    return tick
}

/** A titled list of blocks of one kind with an "Add" button opening the picker. */
@Composable
fun BlockSection(
    title: String,
    kind: Kind,
    blocks: List<BlockDraft>,
    specs: List<BlockSpec>,
    options: ParamOptions,
    control: SystemControl,
    numbered: Boolean,
    onChange: (List<BlockDraft>) -> Unit,
    subtitle: String? = null,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        blocks.forEachIndexed { i, block ->
            BlockRow(
                block = block,
                number = if (numbered) i + 1 else null,
                options = options,
                control = control,
                onChange = { b -> onChange(blocks.mapIndexed { j, old -> if (j == i) b else old }) },
                onRemove = { onChange(blocks.filterIndexed { j, _ -> j != i }) },
                onMoveUp = if (numbered && i > 0) ({ onChange(blocks.swapped(i, i - 1)) }) else null,
                onMoveDown = if (numbered && i < blocks.lastIndex) ({ onChange(blocks.swapped(i, i + 1)) }) else null,
            )
        }
        OutlinedButton(onClick = { picking = true }) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("Add ${kindNoun(kind)}")
        }
    }
    if (picking) {
        BlockPickerSheet(
            kind = kind,
            specs = specs,
            onPick = { spec -> picking = false; onChange(blocks + BlockDraft(spec, defaults(spec))) },
            onDismiss = { picking = false },
        )
    }
}

private fun <T> List<T>.swapped(a: Int, b: Int): List<T> = toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }

/** First choice preselected for each CHOICE param, so a fresh block is closer to valid. */
private fun defaults(spec: BlockSpec): Map<String, String> =
    spec.params.filter { it.type == ParamType.CHOICE && it.choices.isNotEmpty() }.associate { it.key to it.choices.first() }

/** One block: its label, its params as drop-downs and pickers, and remove / move buttons. */
@Composable
fun BlockRow(
    block: BlockDraft,
    number: Int?,
    options: ParamOptions,
    control: SystemControl,
    onChange: (BlockDraft) -> Unit,
    onRemove: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val (container, content) = kindColors(block.spec.kind)
    val context = LocalContext.current
    val resume = rememberOnResume()
    val permission = permissionFor(block.spec.id, block.config)
    var grantedNow by remember { mutableStateOf(false) }
    val nearbyLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { grantedNow = it }
    val missing = remember(permission, resume, grantedNow) { permission?.takeIf { !hasPermission(control, context, it) } }
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (number != null) {
                    Surface(shape = CircleShape, color = content, contentColor = container, modifier = Modifier.size(24.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("$number", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                    }
                    Box(Modifier.size(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(block.spec.label, style = MaterialTheme.typography.titleSmall)
                    if (block.spec.description.isNotEmpty()) Text(block.spec.description, style = MaterialTheme.typography.bodySmall)
                }
                // Numbered blocks run in order: both arrows always show, greyed when the block can't move that way.
                if (number != null) {
                    IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                    IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                }
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, "Remove ${block.spec.label}") }
            }
            block.spec.params.forEach { param ->
                if (param.onlyWhen?.let { (k, v) -> block.config[k] != v } == true) return@forEach
                ParamEditor(param, block.config[param.key].orEmpty(), options) {
                    onChange(block.copy(config = block.config + (param.key to it)))
                }
            }
            if (missing != null) {
                AssistChip(
                    onClick = {
                        if (missing == Permission.NEARBY) nearbyLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                        else openPermissionSettings(context, missing)
                    },
                    label = { Text("Grant \u2013 ${missing.label}") },
                    leadingIcon = { Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
        }
    }
}

@Composable
private fun ParamEditor(param: ParamSpec, value: String, options: ParamOptions, onChange: (String) -> Unit) {
    when (param.type) {
        ParamType.TEXT -> OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(param.label) },
            modifier = Modifier.fillMaxWidth(),
        )
        ParamType.CHOICE -> Dropdown(param.label, if (value.isEmpty()) "Choose" else choiceLabel(value), false, value, param.choices.map { it to choiceLabel(it) }, "", onChange)
        ParamType.NUMBER -> NumberSlider(param, value, onChange)
        ParamType.TIME -> TimeField(param.label, value, onChange)
        ParamType.PLACE -> ReferenceDropdown(param.label, value, options.places, "No places yet", options.refsLoaded, onChange)
        ParamType.MACRO -> ReferenceDropdown(param.label, value, options.macros, "No macros yet", options.refsLoaded, onChange)
        ParamType.MODE -> ReferenceDropdown(param.label, value, options.modes, "No modes yet", options.refsLoaded, onChange)
        ParamType.APP -> AppField(param.label, value, options, onChange)
    }
}

@Composable
private fun AppField(label: String, value: String, options: ParamOptions, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val selected = options.apps.firstOrNull { it.first == value }?.second
    val text = when {
        value.isEmpty() -> "Choose"
        selected != null -> selected
        options.appsLoaded -> DELETED
        else -> value
    }
    FieldButton(label, text, value.isNotEmpty() && selected == null && options.appsLoaded) { open = true }
    if (open) {
        AppPickerDialog(options.apps, options.appsLoaded, value, onPick = { open = false; onChange(it) }, onDismiss = { open = false })
    }
}

@Composable
private fun ReferenceDropdown(
    label: String,
    value: String,
    items: List<Pair<String, String>>,
    emptyText: String,
    itemsKnown: Boolean,
    onChange: (String) -> Unit,
) {
    val selected = items.firstOrNull { it.first == value }?.second
    val text = when {
        value.isEmpty() -> "Choose"
        selected != null -> selected
        itemsKnown -> DELETED
        else -> value
    }
    Dropdown(label, text, value.isNotEmpty() && selected == null && itemsKnown, value, items, emptyText, onChange)
}

@Composable
private fun FieldButton(label: String, text: String, isError: Boolean, onClick: () -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        }
    }
}

@Composable
private fun Dropdown(
    label: String,
    text: String,
    isError: Boolean,
    selected: String,
    items: List<Pair<String, String>>,
    emptyText: String,
    onPick: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    FieldButton(label, text, isError) { open = true }
    if (open) {
        PickerDialog(label, items, selected, onPick = { open = false; onPick(it) }, onDismiss = { open = false }, emptyText = emptyText)
    }
}

/** "play_pause" -> "Play pause". Only what is shown; the stored value stays as it is. */
fun choiceLabel(value: String): String = value.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
private fun NumberSlider(param: ParamSpec, value: String, onChange: (String) -> Unit) {
    val min = param.min ?: 0
    val max = param.max ?: 100
    val current = value.toIntOrNull()?.coerceIn(min, max)
    Column {
        Row {
            Text(param.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(current?.toString() ?: "Not set", style = MaterialTheme.typography.labelLarge)
        }
        Slider(
            value = (current ?: min).toFloat(),
            onValueChange = { onChange(it.roundToInt().toString()) },
            valueRange = min.toFloat()..max.toFloat(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FieldButton(label, value.ifEmpty { "Pick a time" }, false) { open = true }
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
