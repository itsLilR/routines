package dev.lilrajoo.routines.ui.blocks

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.engine.BlockSpec
import dev.lilrajoo.routines.engine.Kind

/** Specs whose label or description contains [query] (case-insensitive), grouped in registration order. */
fun filterSpecs(specs: List<BlockSpec>, query: String): List<Pair<String, List<BlockSpec>>> {
    val q = query.trim()
    val matching = if (q.isEmpty()) specs else specs.filter {
        it.label.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
    }
    return matching.groupBy { it.group.ifEmpty { "Other" } }.toList()
}

/** Container / content colours for a block kind: trigger tertiary, action primary, condition secondary. */
@Composable
fun kindColors(kind: Kind): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (kind) {
        Kind.TRIGGER -> tertiaryContainer to onTertiaryContainer
        Kind.ACTION -> primaryContainer to onPrimaryContainer
        Kind.CONDITION -> secondaryContainer to onSecondaryContainer
    }
}

fun kindNoun(kind: Kind) = when (kind) {
    Kind.TRIGGER -> "trigger"
    Kind.ACTION -> "action"
    Kind.CONDITION -> "condition"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockPickerSheet(kind: Kind, specs: List<BlockSpec>, onPick: (BlockSpec) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(specs, query) { filterSpecs(specs, query) }
    val (container, content) = kindColors(kind)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("Search ${kindNoun(kind)}s") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (groups.isEmpty()) item { Text("Nothing matches \"$query\"", Modifier.padding(16.dp)) }
                groups.forEach { (group, list) ->
                    item(key = "g:$group") {
                        Text(
                            group,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                        )
                    }
                    items(list, key = { it.id }) { spec ->
                        Surface(
                            color = container,
                            contentColor = content,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(spec) },
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(spec.label, style = MaterialTheme.typography.titleSmall)
                                    if (spec.description.isNotEmpty()) Text(spec.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
