package dev.lilrajoo.routines.ui.blocks

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.drawable.toBitmap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The (package, name) pairs whose name or package contains [query], ignoring case. */
fun filterApps(apps: List<Pair<String, String>>, query: String): List<Pair<String, String>> {
    val q = query.trim()
    return if (q.isEmpty()) apps else apps.filter { (pkg, name) -> name.contains(q, ignoreCase = true) || pkg.contains(q, ignoreCase = true) }
}

/** A centred, searchable list of the installed apps, each with its icon. */
@Composable
fun AppPickerDialog(
    apps: List<Pair<String, String>>,
    loaded: Boolean,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, query) { filterApps(apps, query) }
    // Two apps can share a name; only those also show their package, to tell them apart.
    val repeated = remember(apps) { apps.groupingBy { it.second }.eachCount().filterValues { it > 1 }.keys }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f)) {
            Column(Modifier.padding(top = 20.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Choose an app", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text("Search apps") },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    if (shown.isEmpty()) {
                        item {
                            val message = when {
                                !loaded -> "Loading apps\u2026"
                                query.isBlank() -> "No apps found"
                                else -> "Nothing matches \"${query.trim()}\""
                            }
                            Text(message, Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center)
                        }
                    }
                    items(shown, key = { it.first }) { (pkg, name) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(pkg) }.padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(pkg)
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyLarge)
                                if (name in repeated) {
                                    Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (pkg == selected) Icon(Icons.Filled.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    }
}

/** Loaded off the main thread; the space stays empty until then, or for good if the icon can't be read. */
@Composable
private fun AppIcon(pkg: String) {
    val packages = LocalContext.current.packageManager
    val icon by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            try {
                packages.getApplicationIcon(pkg).toBitmap(ICON_PX, ICON_PX).asImageBitmap()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }
    Box(Modifier.size(40.dp)) { icon?.let { Image(it, contentDescription = null, Modifier.size(40.dp)) } }
}

private const val ICON_PX = 128
