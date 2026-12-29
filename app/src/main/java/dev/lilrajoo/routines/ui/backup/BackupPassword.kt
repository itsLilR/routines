package dev.lilrajoo.routines.ui.backup

import android.app.Activity
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialException
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.backup.OpenedBackup
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

const val MIN_PASSWORD_LENGTH = 8

/** Why this new password can't be used, or null if it is fine. */
fun passwordProblem(password: String, again: String): String? = when {
    password.length < MIN_PASSWORD_LENGTH -> "Use at least $MIN_PASSWORD_LENGTH characters"
    password != again -> "The two passwords don't match"
    else -> null
}

/** The phone's password manager (Google Password Manager, unless the user picked another one). */
private object PasswordManager {
    private const val TAG = "BackupPassword"
    private const val ACCOUNT = "Routines backup"

    /** Shows the system's "Save password?" sheet; true when it was saved. */
    suspend fun save(activity: Activity, password: String): Boolean = try {
        CredentialManager.create(activity).createCredential(activity, CreatePasswordRequest(ACCOUNT, password))
        true
    } catch (e: CreateCredentialException) {
        Log.w(TAG, "Password not saved: ${e.type}")
        false
    }

    /** The saved password; null when there is none or the user closed the sheet. */
    suspend fun find(activity: Activity): String? = try {
        val request = GetCredentialRequest(listOf(GetPasswordOption(isAutoSelectAllowed = true)))
        (CredentialManager.create(activity).getCredential(activity, request).credential as? PasswordCredential)?.password
    } catch (e: GetCredentialException) {
        Log.w(TAG, "No saved password: ${e.type}")
        null
    }
}

/** Sets or changes the backup password, then offers to save it in the phone's password manager. */
@Composable
fun SetBackupPasswordDialog(
    container: AppContainer,
    change: Boolean,
    onDone: (message: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    // Setting the password flips the caller's value while the save sheet is still up; keep the wording steady.
    val changing = remember { change }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        error = passwordProblem(password, again)
        if (error != null) return
        busy = true
        scope.launch {
            try {
                // App scope: re-encrypting the file must finish even if this dialog goes away.
                container.appScope.async { container.backupManager.setPassword(password) }.await().getOrThrow()
                val saved = activity != null && PasswordManager.save(activity, password)
                onDone(
                    if (saved) "Backup password set and saved"
                    else "Backup password set, but not saved to your password manager. Write it down",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Couldn't set the password: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (changing) "Change backup password" else "Set a backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Your backup is locked with this password. This phone remembers it, so you only need it to restore " +
                        "after a reinstall or on another phone. Without it the backup can't be opened, so let your " +
                        "password manager save it when asked.",
                )
                if (changing) Text("Copies you exported earlier keep their old password.")
                PasswordField("Password", password, !busy) { password = it }
                PasswordField("Password again", again, !busy) { again = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = ::submit) { Text(if (busy) "Saving…" else "Set password") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(if (changing) "Cancel" else "Not now") } },
    )
}

/** Asks for the password of a backup this phone can't open yet, trying the password manager first. */
@Composable
fun UnlockBackupDialog(
    open: suspend (password: String) -> Result<OpenedBackup>,
    onOpened: (OpenedBackup) -> Unit,
    onDismiss: () -> Unit,
) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun tryOpen(candidate: String) {
        busy = true
        open(candidate).onSuccess(onOpened).onFailure { error = it.message }
        busy = false
    }

    suspend fun useSaved() {
        val saved = activity?.let { PasswordManager.find(it) }
        if (saved == null) error = "No saved password was used. Type it instead." else tryOpen(saved)
    }

    LaunchedEffect(Unit) { useSaved() }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This backup is locked. Enter the password you set for it.")
                PasswordField("Password", password, !busy) { password = it }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton(enabled = !busy, onClick = { error = null; scope.launch { useSaved() } }) { Text("Use saved password") }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && password.isNotEmpty(), onClick = { error = null; scope.launch { tryOpen(password) } }) {
                Text(if (busy) "Opening…" else "Open")
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { TextButton(onClick = { shown = !shown }) { Text(if (shown) "Hide" else "Show") } },
        modifier = Modifier.fillMaxWidth(),
    )
}
