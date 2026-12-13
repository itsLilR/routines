package dev.lilrajoo.routines.ui.setup

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import kotlinx.coroutines.launch

private fun explanation(id: String): String = when (id) {
    HealthIds.NOTIFICATIONS -> "Needed for water reminders and rule alerts."
    HealthIds.FINE_LOCATION -> "Needed to detect when you arrive at or leave a place."
    HealthIds.BACKGROUND_LOCATION ->
        "Grant precise location first. On the page that opens, choose Allow all the time."
    HealthIds.EXACT_ALARMS -> "Lets reminders and time rules fire at the exact minute."
    HealthIds.BATTERY -> "Stops the system from putting the app to sleep and dropping geofences."
    HealthIds.COLOROS_AUTOSTART ->
        "Turn on Allow auto launch and Allow background activity, then come back and tick this."
    else -> ""
}

/**
 * Walks through every grant the app needs. [onFinished] runs after "Done" or "Skip for now" has
 * saved setupComplete (and, for Done, re-armed geofences and alarms).
 */
@Composable
fun SetupScreen(
    container: AppContainer,
    health: HealthState,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = health.items
    val fineOk = items.first { it.id == HealthIds.FINE_LOCATION }.ok

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { health.refresh() }
    val fineLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { health.refresh() }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { health.refresh() }

    fun fix(id: String) {
        when (id) {
            HealthIds.NOTIFICATIONS -> notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            HealthIds.FINE_LOCATION -> fineLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            HealthIds.BACKGROUND_LOCATION -> backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> settingsFixIntent(context, id)?.let { startSafely(context, it) }
        }
    }

    fun finish(rearm: Boolean) {
        scope.launch {
            container.settings.setSetupComplete(true)
            if (rearm) rearmEverything(context, container)
            onFinished()
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Set up Routines", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Each item below keeps geofences and reminders alive on this phone. Fix them in order.",
            style = MaterialTheme.typography.bodyMedium,
        )
        items.forEach { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val suffix = if (item.required) "" else " (recommended)"
                    Text(
                        (if (item.ok) "Done: " else "To do: ") + item.label + suffix,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(explanation(item.id), style = MaterialTheme.typography.bodySmall)
                    if (item.id == HealthIds.COLOROS_AUTOSTART) {
                        OutlinedButton(onClick = { fix(item.id) }) { Text("Open app settings") }
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                scope.launch { container.settings.setColorOsAutostartConfirmed(!item.ok) }
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.ok,
                                onCheckedChange = { checked ->
                                    scope.launch { container.settings.setColorOsAutostartConfirmed(checked) }
                                },
                            )
                            Text("I turned these on")
                        }
                    } else {
                        val enabled = !item.ok && (item.id != HealthIds.BACKGROUND_LOCATION || fineOk)
                        Button(onClick = { fix(item.id) }, enabled = enabled) { Text("Fix") }
                    }
                }
            }
        }
        Button(
            onClick = { finish(rearm = true) },
            enabled = allRequiredOk(items),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Done") }
        TextButton(onClick = { finish(rearm = false) }, modifier = Modifier.fillMaxWidth()) {
            Text("Skip for now")
        }
    }
}

/** Shown on the Routines tab while any required item is missing; tap to reopen setup. */
@Composable
fun HealthCard(items: List<HealthStatus>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val missing = missingRequired(items)
    if (missing.isEmpty()) return
    Card(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Text("Reminders may not work", style = MaterialTheme.typography.titleMedium)
            Text("Missing: " + missing.joinToString { it.label }, style = MaterialTheme.typography.bodySmall)
            Text("Tap to fix", style = MaterialTheme.typography.labelMedium)
        }
    }
}
