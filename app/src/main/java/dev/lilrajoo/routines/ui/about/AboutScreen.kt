package dev.lilrajoo.routines.ui.about

import androidx.compose.ui.semantics.Role
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.BuildConfig
import dev.lilrajoo.routines.ui.setup.startSafely
import dev.lilrajoo.routines.update.CheckResult
import dev.lilrajoo.routines.update.UpdateClient
import dev.lilrajoo.routines.update.UpdateInfo
import dev.lilrajoo.routines.update.UpdateScheduler
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

const val UP_TO_DATE = "You're on the latest version"
const val CHECK_FAILED = "Couldn't check for updates"
const val ALLOW_INSTALLS = "Allow Routines to install updates"
const val NO_APK = "Update found but no installable file"
const val DOWNLOAD_FAILED = "Couldn't download the update"

private val updateSaver = Saver<UpdateInfo?, String>(
    save = { info -> info?.let { Json.encodeToString(UpdateInfo.serializer(), it) } },
    restore = { Json.decodeFromString(UpdateInfo.serializer(), it) },
)

private const val REPO_URL = "https://github.com/itsLilR/routines"

private val LICENCES = listOf(
    "AndroidX, Jetpack Compose and Glance" to "Apache 2.0",
    "osmdroid" to "Apache 2.0",
    "Play Services Location" to "Android SDK licence",
    "kotlinx (coroutines, serialization)" to "Apache 2.0",
    "Material Symbols \"stacks\"" to "Apache 2.0",
    "Google Sans Flex font" to "SIL Open Font Licence 1.1",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    container: AppContainer,
    checkOnOpen: Boolean,
    onBack: () -> Unit,
    notify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auto by container.settings.autoUpdateCheck.collectAsState(initial = true)
    var checking by remember { mutableStateOf(false) }
    var update by rememberSaveable(stateSaver = updateSaver) { mutableStateOf<UpdateInfo?>(null) }
    val progress by container.updateProgress.collectAsState()
    var checkedOnOpen by rememberSaveable { mutableStateOf(false) }
    var showLicences by remember { mutableStateOf(false) }
    val icon = remember {
        try {
            context.packageManager.getApplicationIcon(context.packageName).toBitmap(192, 192).asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

    fun check() {
        if (checking) return
        checking = true
        scope.launch {
            try {
                when (val result = UpdateClient.check(BuildConfig.VERSION_NAME)) {
                    is CheckResult.Available -> update = result.info
                    CheckResult.UpToDate -> notify(UP_TO_DATE)
                    CheckResult.NoApk -> notify(NO_APK)
                    CheckResult.Failed -> notify(CHECK_FAILED)
                }
            } finally {
                checking = false
            }
        }
    }

    fun downloadAndInstall(info: UpdateInfo) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            notify(ALLOW_INSTALLS)
            startSafely(
                context,
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            )
            return
        }
        if (!container.updateProgress.compareAndSet(null, 0f)) return
        // appScope: the download keeps going if the screen is recreated (rotation).
        container.appScope.launch {
            try {
                val apk = UpdateClient.download(context.applicationContext, info) { container.updateProgress.value = it }
                UpdateClient.install(context.applicationContext, apk)
                update = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AboutScreen", "Update failed", e)
                notify(DOWNLOAD_FAILED)
            } finally {
                container.updateProgress.value = null
            }
        }
    }

    LaunchedEffect(checkOnOpen) {
        if (checkOnOpen && !checkedOnOpen) {
            checkedOnOpen = true
            check()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("About") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(96.dp)) }
                Spacer(Modifier.height(8.dp))
                Text("Routines", style = MaterialTheme.typography.headlineSmall)
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
            AboutRow("Check for updates", if (checking) "Checking..." else null, onClick = ::check)
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Check automatically", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = auto,
                    onCheckedChange = { on ->
                        scope.launch {
                            container.settings.setAutoUpdateCheck(on)
                            UpdateScheduler.apply(context, on)
                        }
                    },
                )
            }
            HorizontalDivider()
            AboutRow("What's new", null) {
                startSafely(
                    context,
                    Intent(Intent.ACTION_VIEW, Uri.parse("$REPO_URL/releases/tag/v${BuildConfig.VERSION_NAME}")),
                )
            }
            HorizontalDivider()
            AboutRow("GitHub", REPO_URL) {
                startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)))
            }
            HorizontalDivider()
            AboutRow("Open-source licences", null) { showLicences = true }
        }
    }

    update?.let { info ->
        val downloading = progress != null
        AlertDialog(
            onDismissRequest = { if (!downloading) update = null },
            title = { Text("Update available: v${info.version}") },
            text = {
                Column {
                    Text(
                        info.notes.ifBlank { "No release notes." },
                        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    )
                    TextButton(
                        onClick = {
                            startSafely(context, Intent(Intent.ACTION_VIEW, Uri.parse(dev.lilrajoo.routines.update.changelogUrl(info))))
                        },
                    ) { Text("See full changelog") }
                    progress?.let {
                        Spacer(Modifier.height(16.dp))
                        LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !downloading, onClick = { downloadAndInstall(info) }) {
                    Text("Download & install")
                }
            },
            dismissButton = {
                TextButton(enabled = !downloading, onClick = { update = null }) { Text("Later") }
            },
        )
    }

    if (showLicences) {
        AlertDialog(
            onDismissRequest = { showLicences = false },
            title = { Text("Open-source licences") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LICENCES.forEach { (name, licence) ->
                        Column {
                            Text(name, style = MaterialTheme.typography.titleSmall)
                            Text(licence, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLicences = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun AboutRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
    }
}
