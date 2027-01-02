package dev.lilrajoo.routines.ui.blocks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/** Lists longer than this get a search box. */
private const val SEARCH_ABOVE = 6

/** The (key, label) pairs whose label or key contains [query], ignoring case. */
fun filterOptions(options: List<Pair<String, String>>, query: String): List<Pair<String, String>> {
    val q = query.trim()
    return if (q.isEmpty()) options else options.filter { (key, label) -> label.contains(q, ignoreCase = true) || key.contains(q, ignoreCase = true) }
}

/**
 * The app's one way of choosing from a list: a centred window with a title, a search box when the list is long,
 * and a tick on the current choice. [options] are (key, label); [leading] draws something before a label.
 */
@Composable
fun PickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    emptyText: String = "Nothing to choose yet",
    leading: (@Composable (key: String) -> Unit)? = null,
    detail: (key: String) -> String? = { null },
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(options, query) { filterOptions(options, query) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(top = 20.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
                )
                if (options.size > SEARCH_ABOVE) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        placeholder = { Text("Search") },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    )
                }
                // Takes only the height it needs; long lists scroll and leave room for Cancel.
                LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().padding(top = 12.dp)) {
                    if (shown.isEmpty()) {
                        item {
                            Text(
                                if (query.isBlank()) emptyText else "Nothing matches \"${query.trim()}\"",
                                Modifier.fillMaxWidth().padding(16.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    items(shown, key = { it.first }) { (key, label) ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(selected = key == selected, role = Role.RadioButton) { onPick(key) }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading?.invoke(key)
                            Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                                detail(key)?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (key == selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    }
}
