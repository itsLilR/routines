package dev.lilrajoo.routines.ui.about

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.ui.setup.startSafely
import dev.lilrajoo.routines.update.plainNotes

/** Shown once after an update: that version's release notes, or a link when they couldn't be loaded ([notes] null). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewSheet(version: String, notes: String?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("What's new in v$version", style = MaterialTheme.typography.headlineSmall)
            Text(
                notes?.let(::plainNotes)?.ifBlank { null } ?: "Routines was updated. See the changelog for what changed.",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 12.dp).heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)) {
                TextButton(onClick = {
                    startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/lilrajoo/routines/releases/tag/v$version")))
                }) { Text("Full changelog") }
                Button(onClick = onDismiss) { Text("Got it") }
            }
        }
    }
}
