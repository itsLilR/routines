package dev.lilrajoo.routines.ui.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.backup.BackupFile
import dev.lilrajoo.routines.backup.BackupManager
import dev.lilrajoo.routines.backup.OpenedBackup
import dev.lilrajoo.routines.backup.PasswordNeededException
import dev.lilrajoo.routines.engine.RuleKind
import kotlinx.coroutines.launch

/** "3 macros, 1 mode, 4 automations, 2 places". */
fun backupSummary(file: BackupFile): String {
    fun n(count: Int, word: String) = "$count $word${if (count == 1) "" else "s"}"
    val macros = file.rules.count { it.kind == RuleKind.MACRO.name }
    return listOf(
        n(macros, "macro"),
        n(file.modes.size, "mode"),
        n(file.rules.size - macros, "automation"),
        n(file.places.size, "place"),
    ).joinToString(", ")
}

/** Asks before replacing everything with [file]. */
@Composable
fun RestoreConfirmDialog(file: BackupFile, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore from backup?") },
        text = {
            Text(
                "The backup has ${backupSummary(file)}. Your current macros, modes, automations and places " +
                    "will be replaced, and water and theme settings set from the backup.",
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Shows the outcome of a restore: warnings, if any, or the failure. */
@Composable
fun RestoreResultDialog(result: Result<List<String>>, onDismiss: () -> Unit) {
    val warnings = result.getOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (warnings == null) "Restore failed" else if (warnings.isEmpty()) "Restored" else "Restored, with problems") },
        text = {
            Text(
                when {
                    warnings == null -> result.exceptionOrNull()?.message ?: "Something went wrong. Nothing was changed."
                    warnings.isEmpty() -> "Everything is back."
                    else -> warnings.joinToString("\n")
                },
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** True when there is nothing of the user's yet: no rules, no places, and no modes besides the seeded Sleep. */
suspend fun isFreshInstall(container: AppContainer): Boolean =
    isFreshData(container.ruleDao.all().size, container.placeDao.places().size, container.modeDao.modes().map { it.name })

fun isFreshData(ruleCount: Int, placeCount: Int, modeNames: List<String>): Boolean =
    ruleCount == 0 && placeCount == 0 && (modeNames.isEmpty() || modeNames == listOf("Sleep"))

/** Shown once on a fresh install: bring back a backup from a folder, or start fresh. */
@Composable
fun WelcomeBackScreen(container: AppContainer, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Pair<Uri, OpenedBackup>?>(null) }
    var locked by remember { mutableStateOf<Pair<Uri, Uri>?>(null) }
    var result by remember { mutableStateOf<Result<List<String>>?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        busy = true
        message = null
        scope.launch {
            val fileUri = container.backupManager.findBackupIn(tree)
            if (fileUri == null) {
                message = "No ${BackupManager.FILE_NAME} in that folder."
            } else {
                container.backupManager.readFrom(fileUri)
                    .onSuccess { found = tree to it }
                    .onFailure {
                        if (it is PasswordNeededException) locked = tree to fileUri
                        else message = "Can't use that backup: ${it.message}"
                    }
            }
            busy = false
        }
    }

    Column(
        modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Used Routines before? Pick the folder that holds ${BackupManager.FILE_NAME} to bring back your " +
                "macros, modes, automations and places.",
            style = MaterialTheme.typography.bodyLarge,
        )
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(enabled = !busy, onClick = { pickFolder.launch(null) }, modifier = Modifier.fillMaxWidth()) {
            Text("Restore from a backup")
        }
        OutlinedButton(enabled = !busy, onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Start fresh") }
    }

    locked?.let { (tree, fileUri) ->
        UnlockBackupDialog(
            open = { container.backupManager.readFrom(fileUri, it) },
            onOpened = { locked = null; found = tree to it },
            onDismiss = { locked = null },
        )
    }
    found?.let { (tree, backup) ->
        RestoreConfirmDialog(
            backup.file,
            onConfirm = {
                found = null
                busy = true
                // App scope: the restore must finish even if this screen goes away.
                container.appScope.launch {
                    val r = try {
                        // Folder only after a successful restore: a failed one must not make the user's only
                        // backup the auto-backup target, to be overwritten by the next change.
                        container.backupManager.restore(backup).also { if (it.isSuccess) container.backupManager.setFolder(tree) }
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                    result = r
                    busy = false
                }
            },
            onDismiss = { found = null },
        )
    }
    result?.let { r ->
        RestoreResultDialog(r) {
            result = null
            if (r.isSuccess) onDone()
        }
    }
}
