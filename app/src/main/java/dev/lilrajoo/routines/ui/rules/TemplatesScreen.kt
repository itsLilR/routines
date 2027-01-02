package dev.lilrajoo.routines.ui.rules

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.ui.modes.ModeTemplates

enum class TemplateKind(val plural: String) { AUTOMATION("Automation"), MODE("Mode"), MACRO("Macro") }

data class TemplateItem(val id: String, val name: String, val description: String)

fun templatesOf(kind: TemplateKind): List<TemplateItem> = when (kind) {
    TemplateKind.AUTOMATION -> RuleTemplates.map { TemplateItem(it.id, it.name, it.description) }
    TemplateKind.MODE -> ModeTemplates.map { TemplateItem(it.id, it.name, it.description) }
    TemplateKind.MACRO -> MacroTemplates.map { TemplateItem(it.id, it.name, it.description) }
}

/** Items whose name or description contains every word of [query] (case ignored); a blank query keeps all. */
fun filterTemplates(items: List<TemplateItem>, query: String): List<TemplateItem> {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return items
    return items.filter { item ->
        val text = (item.name + " " + item.description).lowercase()
        words.all { it in text }
    }
}

/** A full page of templates for one kind, with a search box. Picking one hands its id to [onPick]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(kind: TemplateKind, onPick: (String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = filterTemplates(templatesOf(kind), query)
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("${kind.plural} templates") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Search templates") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear search") }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (shown.isEmpty()) {
                Text(
                    "No templates match \u201C${query.trim()}\u201D",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.id }) { t ->
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(t.id) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(t.name, style = MaterialTheme.typography.titleMedium)
                        Text(t.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
