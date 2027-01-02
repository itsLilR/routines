package dev.lilrajoo.routines.ui.blocks

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The installed apps in the shared picker, each with its icon. */
@Composable
fun AppPickerDialog(
    apps: List<Pair<String, String>>,
    loaded: Boolean,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Two apps can share a name; only those also show their package, to tell them apart.
    val repeated = remember(apps) { apps.groupingBy { it.second }.eachCount().filterValues { it > 1 }.keys }
    val names = remember(apps) { apps.toMap() }
    PickerDialog(
        title = "Choose an app",
        options = apps,
        selected = selected,
        onPick = onPick,
        onDismiss = onDismiss,
        emptyText = if (loaded) "No apps found" else "Loading apps\u2026",
        leading = { AppIcon(it) },
        detail = { pkg -> pkg.takeIf { names[pkg] in repeated } },
    )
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
