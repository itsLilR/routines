package dev.lilrajoo.routines.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.glance.appwidget.updateAll
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.backup.BackupFile
import dev.lilrajoo.routines.backup.BackupManager
import dev.lilrajoo.routines.ui.backup.RestoreConfirmDialog
import dev.lilrajoo.routines.ui.backup.RestoreResultDialog
import dev.lilrajoo.routines.ui.blocks.Permission
import dev.lilrajoo.routines.ui.blocks.has
import dev.lilrajoo.routines.ui.blocks.openPermissionSettings
import dev.lilrajoo.routines.ui.blocks.rememberOnResume
import dev.lilrajoo.routines.ui.theme.AppTheme
import dev.lilrajoo.routines.ui.theme.ThemeMode
import dev.lilrajoo.routines.ui.theme.swatchesFor
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** A file the user picked, read and checked, waiting for "Restore?"; [folder] is set when it came from picking a backup folder. */
private data class PendingRestore(val file: BackupFile, val folder: Uri?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenLog: () -> Unit,
    onOpenAbout: () -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current.applicationContext
    val mode by container.settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    val treeUri by container.settings.backupTreeUri.collectAsState(initial = null)
    val lastSaved by container.settings.backupLastSaved.collectAsState(initial = null)
    val lastError by container.settings.backupLastError.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val backup = container.backupManager

    var pending by remember { mutableStateOf<PendingRestore?>(null) }
    var result by remember { mutableStateOf<Result<List<String>>?>(null) }

    // Picking a folder that already holds a backup asks "Restore from it?" before anything is written there.
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        scope.launch {
            val existing = backup.findBackupIn(tree)
            if (existing == null) {
                useFolder(container, tree, notify)
                return@launch
            }
            backup.readFrom(existing)
                .onSuccess { pending = PendingRestore(it, tree) }
                .onFailure {
                    notify("That folder has a backup Routines can't use (${it.message}); folder not changed")
                }
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            backup.readFrom(uri)
                .onSuccess { pending = PendingRestore(it, null) }
                .onFailure { notify("Can't restore: ${it.message}") }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            backup.exportTo(uri)
                .onSuccess { notify("Exported a copy") }
                .onFailure { notify("Export failed: ${it.message}") }
        }
    }

    val resume = rememberOnResume()
    val policy = remember(resume) { container.systemControl.has(Permission.POLICY) }
    val write = remember(resume) { container.systemControl.has(Permission.WRITE_SETTINGS) }

    Scaffold(modifier = modifier, topBar = { TopAppBar(title = { Text("Settings") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            SectionTitle("Backup")
            NavRow(
                "Auto-backup file",
                if (treeUri == null) "Off – choose a folder to keep ${BackupManager.FILE_NAME} up to date"
                else "${folderLabel(treeUri!!)}/${BackupManager.FILE_NAME}",
            ) { pickFolder.launch(null) }
            if (treeUri != null) {
                InfoRow(
                    "Last saved",
                    lastSaved?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) + " · after every change" }
                        ?: "Not yet",
                )
                lastError?.let { InfoRow("Last error", it, error = true) }
            }
            NavRow("Restore from file", "Macros, modes, automations, places, water settings") {
                pickFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            }
            NavRow("Export a copy", "Save a backup file anywhere you like") { export.launch(BackupManager.FILE_NAME) }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionTitle("Theme")
            ThemeMode.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = option == mode, onClick = { scope.launch { container.settings.setThemeMode(option) } })
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == mode, onClick = null)
                    Text(option.label, modifier = Modifier.padding(start = 12.dp))
                }
            }

            SectionTitle("Colour theme")
            val appTheme by container.settings.appTheme.collectAsState(initial = AppTheme.DEFAULT)
            AppTheme.entries.forEach { option ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = option == appTheme, onClick = { scope.launch { container.settings.setAppTheme(option) } })
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == appTheme, onClick = null)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(option.label)
                        if (option == AppTheme.DEFAULT) {
                            Text("Sunset and Midnight; wallpaper colours on Follow phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    swatchesFor(option).forEach { c ->
                        Box(Modifier.padding(start = 4.dp).size(20.dp).background(c, CircleShape))
                    }
                }
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            EarbudsSection()

            HorizontalDivider(Modifier.padding(top = 8.dp))
            SectionTitle("Permissions")
            PermissionRow("Do Not Disturb access", "Silent ringer, Do Not Disturb, ring volume", policy) {
                openPermissionSettings(context, Permission.POLICY)
            }
            PermissionRow("Modify system settings", "Brightness, auto-rotate, screen timeout", write) {
                openPermissionSettings(context, Permission.WRITE_SETTINGS)
            }

            HorizontalDivider(Modifier.padding(top = 8.dp))
            NavRow("Log", "What your rules and reminders did", onOpenLog)
            HorizontalDivider()
            NavRow("About", "Version, updates and licences", onOpenAbout)
        }
    }

    pending?.let { p ->
        if (p.folder == null) {
            RestoreConfirmDialog(
                p.file,
                onConfirm = {
                    pending = null
                    container.appScope.launch { result = safeRestore(container, p.file, null) }
                },
                onDismiss = { pending = null },
            )
        } else {
            // A folder with an existing backup: restore it, or keep the current data (the file is overwritten
            // with it on the next change), or leave the folder setting as it was.
            AlertDialog(
                onDismissRequest = { pending = null },
                title = { Text("Restore from it?") },
                text = {
                    Text(
                        "This folder already has a backup (${dev.lilrajoo.routines.ui.backup.backupSummary(p.file)}). " +
                            "Restore it, replacing your current macros, modes, automations and places? If you keep your " +
                            "current data instead, the backup there is overwritten with it on the next change.",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pending = null
                        container.appScope.launch { result = safeRestore(container, p.file, p.folder) }
                    }) { Text("Restore") }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { pending = null }) { Text("Cancel") }
                        TextButton(onClick = {
                            pending = null
                            scope.launch { useFolder(container, p.folder, notify) }
                        }) { Text("Keep mine") }
                    }
                },
            )
        }
    }
    result?.let { r -> RestoreResultDialog(r) { result = null } }
}

private suspend fun useFolder(container: AppContainer, tree: Uri, notify: (String) -> Unit) {
    try {
        container.backupManager.setFolder(tree)
        notify("Backup folder set")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        notify("Couldn't use that folder: ${e.message}")
    }
}

/**
 * Restores [file]; when [folder] is given it becomes the backup folder only after the restore succeeded, so a
 * failed restore never makes the user's only backup the target of the next auto-write.
 */
private suspend fun safeRestore(container: AppContainer, file: BackupFile, folder: Uri?): Result<List<String>> = try {
    container.backupManager.restore(file).also { r ->
        if (r.isSuccess && folder != null) container.backupManager.setFolder(folder)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

/** The last path segment of a tree URI, e.g. "primary:Documents/Routines" -> "Documents/Routines". */
private fun folderLabel(uri: String): String =
    Uri.decode(Uri.parse(uri).lastPathSegment ?: uri).substringAfter(':').ifEmpty { "Chosen folder" }

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun InfoRow(title: String, value: String, error: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onGrant: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        if (granted) {
            Text("Granted", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        } else {
            FilledTonalButton(onClick = onGrant) { Text("Grant") }
        }
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

/** Try Sony earbuds from here; the same switch backs the Earbuds widget and the "Earbuds listening mode" action. */
@Composable
private fun EarbudsSection() {
    val context = LocalContext.current.applicationContext
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var granted by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(dev.lilrajoo.routines.earbuds.SonyEarbuds.hasPermission(context)) }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var status by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        scope.launch { try { dev.lilrajoo.routines.widget.EarbudsWidget().updateAll(context) } catch (_: Exception) {} }
    }
    SectionTitle("Earbuds (Sony)")
    Text(
        "Switch noise cancelling, transparency or off. Needs Nearby devices, and works while the Sony app is closed. Add the Earbuds widget to your home screen for one-tap buttons.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    if (!granted) {
        TextButton(onClick = { ask.launch(android.Manifest.permission.BLUETOOTH_CONNECT) }, Modifier.padding(horizontal = 8.dp)) { Text("Allow Nearby devices") }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            dev.lilrajoo.routines.earbuds.EarbudMode.entries.forEach { mode ->
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        status = "Talking to the earbuds\u2026"
                        scope.launch {
                            val r = dev.lilrajoo.routines.earbuds.SonyEarbuds.setMode(context, mode)
                            status = when (r) {
                                is dev.lilrajoo.routines.earbuds.EarbudResult.Done ->
                                    "Set to ${mode.label.lowercase()}" + if (r.confirmed == mode) " (confirmed by the earbuds)" else " (sent, no confirmation)"
                                is dev.lilrajoo.routines.earbuds.EarbudResult.Failed -> r.reason
                            }
                            busy = false
                        }
                    },
                ) { Text(mode.label) }
            }
        }
    }
    status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
}
