package dev.lilrajoo.routines.ui.setup

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import kotlinx.coroutines.launch

private fun explanation(id: String): String = when (id) {
    HealthIds.NOTIFICATIONS -> "Needed for water reminders and rule alerts."
    HealthIds.POPUP ->
        "Lets the water reminder pop up on screen. Set Water reminders to Pop up on screen, then come back."
    HealthIds.FINE_LOCATION -> "Needed to detect when you arrive at or leave a place."
    HealthIds.BACKGROUND_LOCATION ->
        "Grant precise location first. On the page that opens, choose Allow all the time."
    HealthIds.EXACT_ALARMS -> "Lets reminders and time rules fire at the exact minute."
    HealthIds.BATTERY -> "Stops the system from putting the app to sleep and dropping geofences."
    HealthIds.COLOROS_AUTOSTART ->
        "Turn on Allow auto launch and Allow background activity, then come back and tick this."
    else -> ""
}

private fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Walks through every grant the app needs. [onFinished] runs after "Done" or "Skip for now" has
 * started saving setupComplete (and re-arming geofences and alarms if all required items are ok).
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

    // Ids whose runtime dialog can no longer be shown (permanently denied).
    var denied by remember { mutableStateOf(emptySet<String>()) }

    fun onPermissionResult(id: String, permission: String) {
        health.refresh()
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            denied = denied - id
            return
        }
        val activity = context.findActivity()
        if (activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
            denied = denied + id
            startSafely(context, appDetailsIntent(context))
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionResult(HealthIds.NOTIFICATIONS, Manifest.permission.POST_NOTIFICATIONS)
    }
    val fineLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionResult(HealthIds.FINE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionResult(HealthIds.BACKGROUND_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }

    fun fix(id: String) {
        when (id) {
            HealthIds.NOTIFICATIONS -> notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            HealthIds.FINE_LOCATION -> fineLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            HealthIds.BACKGROUND_LOCATION -> backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> settingsFixIntent(context, id)?.let { startSafely(context, it) }
        }
    }

    // Runs on the app scope: writing setupComplete removes this screen and cancels its own scope.
    // Re-arm first so it does not depend on that write, and do it for Skip too when all is granted.
    fun finish() {
        val rearm = allRequiredOk(items)
        container.appScope.launch {
            if (rearm) rearmEverything(context, container)
            container.settings.setSetupComplete(true)
        }
        onFinished()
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
                    if (!item.ok && item.id in denied) {
                        Text("Denied - enable it in App info > Permissions", style = MaterialTheme.typography.bodySmall)
                    }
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
            onClick = { finish() },
            enabled = allRequiredOk(items),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Done") }
        TextButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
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
