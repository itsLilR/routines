package dev.lilrajoo.routines.ui.rules

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.ui.home.SectionLabel
import dev.lilrajoo.routines.ui.modes.ModeTemplates

/** Lists the routine templates, and the mode templates too when [onPickMode] is given. */
@Composable
fun TemplatePicker(onPickRoutine: (String) -> Unit, onDismiss: () -> Unit, onPickMode: ((String) -> Unit)? = null) {
    @Composable
    fun row(name: String, description: String, onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start from a template") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onPickMode != null) SectionLabel("Routines")
                RuleTemplates.forEach { t -> row(t.name, t.description) { onPickRoutine(t.id) } }
                if (onPickMode != null) {
                    SectionLabel("Modes")
                    ModeTemplates.forEach { t -> row(t.name, t.description) { onPickMode(t.id) } }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
