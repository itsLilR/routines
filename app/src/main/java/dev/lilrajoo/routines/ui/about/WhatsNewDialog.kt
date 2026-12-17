package dev.lilrajoo.routines.ui.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.ui.setup.startSafely
import dev.lilrajoo.routines.update.plainNotes

/**
 * Shown once after an update, in the middle of the screen: that version's release notes, or a short note when
 * they couldn't be loaded ([notes] null). OK closes it.
 */
@Composable
fun WhatsNewDialog(version: String, notes: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What's new in v$version") },
        text = {
            Text(
                notes?.let(::plainNotes)?.ifBlank { null } ?: "Routines was updated. See the changelog for what changed.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        dismissButton = {
            TextButton(onClick = {
                startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lilrajoo/routines/releases/tag/v$version")))
            }) { Text("Changelog") }
        },
    )
}
