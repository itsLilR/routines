package dev.lilrajoo.routines.ui.water

import dev.lilrajoo.routines.ui.blocks.PickerDialog
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import android.content.Intent
import android.util.Log
import kotlin.coroutines.cancellation.CancellationException
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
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
import dev.lilrajoo.routines.BuildConfig
import dev.lilrajoo.routines.ui.setup.startSafely
import dev.lilrajoo.routines.water.WaterReminders
import dev.lilrajoo.routines.water.canPostPromoted
import java.time.LocalTime
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterSettingsScreen(container: AppContainer, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Water settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            GoalSection(container)
            QuickAmountsSection(container)
            WindowSection(container)
            TimingSection(container)
            PlacesSection(container)
            LiveCardSection(container)
            TodaySection(container)
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun GoalSection(container: AppContainer) {
    val goal by container.settings.goalMl.collectAsState(initial = 2500)
    var text by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Daily goal")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text ?: goal.toString(),
                onValueChange = { text = it; error = false },
                label = { Text("Goal (ml)") },
                singleLine = true,
                isError = error,
                supportingText = { Text(if (error) "Enter $GOAL_MIN_ML to $GOAL_MAX_ML ml" else "$GOAL_MIN_ML to $GOAL_MAX_ML ml") },
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                val parsed = parseGoal(text ?: goal.toString())
                if (parsed == null) {
                    error = true
                } else {
                    scope.launch { container.settings.setGoalMl(parsed) }
                    text = null
                }
            }) { Text("Save") }
        }
    }
}

@Composable
private fun QuickAmountsSection(container: AppContainer) {
    val amounts by container.settings.quickAmountsMl.collectAsState(initial = emptyList())
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Quick amounts")
        amounts.forEach { ml ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("$ml ml", Modifier.weight(1f))
                TextButton(
                    enabled = amounts.size > 1,
                    onClick = { scope.launch { container.settings.setQuickAmountsMl(amounts - ml) } },
                ) { Text("Remove") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = false },
                label = { Text("Add amount (ml)") },
                singleLine = true,
                isError = error,
                supportingText = {
                    Text(
                        if (error) "$QUICK_MIN_ML to $QUICK_MAX_ML ml, no duplicates, up to $QUICK_MAX_COUNT"
                        else "$QUICK_MIN_ML to $QUICK_MAX_ML ml",
                    )
                },
                modifier = Modifier.weight(1f),
            )
            Button(onClick = {
                val updated = addQuickAmount(amounts, text)
                if (updated == null) {
                    error = true
                } else {
                    scope.launch { container.settings.setQuickAmountsMl(updated) }
                    text = ""
                }
            }) { Text("Add") }
        }
    }
}

@Composable
private fun WindowSection(container: AppContainer) {
    val context = LocalContext.current
    val savedStart by container.settings.windowStart.collectAsState(initial = LocalTime.of(9, 0))
    val savedEnd by container.settings.windowEnd.collectAsState(initial = LocalTime.of(22, 0))
    var pendingStart by remember { mutableStateOf<Int?>(null) }
    var pendingEnd by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val startHour = pendingStart ?: savedStart.hour
    val endHour = pendingEnd ?: savedEnd.hour

    fun apply(newStart: Int, newEnd: Int) {
        if (!isValidWindow(newStart, newEnd)) {
            pendingStart = newStart
            pendingEnd = newEnd
            error = true
            return
        }
        pendingStart = null
        pendingEnd = null
        error = false
        // appScope, not the composable scope: leaving the screen must not cancel a half-done save.
        container.appScope.launch {
            try {
                container.settings.setWindow(LocalTime.of(newStart, 0), LocalTime.of(newEnd, 0))
                WaterReminders.scheduleNext(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("WaterSettings", "Saving the reminder window failed", e)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Reminder window")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("From")
            HourPicker(startHour) { apply(it, endHour) }
            Text("to")
            HourPicker(endHour) { apply(startHour, it) }
        }
        if (error) {
            Text("The end must be later than the start.", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun TimingSection(container: AppContainer) {
    val context = LocalContext.current
    val savedGap by container.settings.reminderMinGapMin.collectAsState(initial = 45)
    val savedExtra by container.settings.reminderExtraMin.collectAsState(initial = 30)
    var gap by remember(savedGap) { mutableStateOf(savedGap.toFloat()) }
    var extra by remember(savedExtra) { mutableStateOf(savedExtra.toFloat()) }

    fun save() {
        val g = gap.toInt()
        val e = extra.toInt()
        container.appScope.launch {
            try {
                container.settings.setReminderTiming(g, e)
                WaterReminders.scheduleNext(context)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Log.e("WaterSettings", "Saving the reminder timing failed", ex)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("Reminder timing")
        Text("Minimum time between reminders: ${timingLabel(gap.toInt())}")
        Slider(value = gap, onValueChange = { gap = Math.round(it / 5f) * 5f }, onValueChangeFinished = { save() }, valueRange = 15f..240f)
        Text("Random extra on top: up to ${timingLabel(extra.toInt())}")
        Slider(value = extra, onValueChange = { extra = Math.round(it / 5f) * 5f }, onValueChangeFinished = { save() }, valueRange = 0f..120f)
        Text(
            "Next reminder comes ${timingLabel(gap.toInt())} to ${timingLabel(gap.toInt() + extra.toInt())} after your last drink or reminder.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** 45 -> "45 min", 90 -> "1 h 30 min", 120 -> "2 h". */
fun timingLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

@Composable
private fun HourPicker(hour: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }) { Text("%02d:00".format(hour)) }
    if (open) {
        PickerDialog(
            title = "Time",
            options = (0..23).map { it.toString() to "%02d:00".format(it) },
            selected = hour.toString(),
            onPick = { open = false; onPick(it.toInt()) },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun PlacesSection(container: AppContainer) {
    val context = LocalContext.current
    val places by container.placeDao.observePlaces().collectAsState(initial = emptyList())
    val selected by container.settings.waterPlaceIds.collectAsState(initial = emptySet())
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("Remind me only at")
        Text(
            if (selected.isEmpty()) "No place selected: reminders everywhere." else "Reminders only inside the selected places.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (places.isEmpty()) Text("No places defined yet.")
        places.forEach { place ->
            Row(
                // The whole row ticks the box, and a screen reader reads the name with it.
                Modifier.fillMaxWidth().toggleable(
                    value = place.id in selected,
                    role = Role.Checkbox,
                    onValueChange = { checked ->
                        scope.launch {
                            container.settings.updateWaterPlaceIds { if (checked) it + place.id else it - place.id }
                            WaterReminders.scheduleNext(context)
                        }
                    },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = place.id in selected, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                Text(place.name)
            }
        }
    }
}

@Composable
private fun LiveCardSection(container: AppContainer) {
    val context = LocalContext.current
    val enabled by container.settings.liveCardEnabled.collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    var supported by remember { mutableStateOf(canPostPromoted(context)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) supported = canPostPromoted(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("Lock screen")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Maps-style live card")
                Text("Only works if your phone supports it", style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = enabled && supported,
                onCheckedChange = { scope.launch { container.settings.setLiveCardEnabled(it) } },
                enabled = supported,
            )
        }
        if (!supported) {
            Text(
                "Turn on Live updates for Routines in your phone's notification settings.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = {
                startSafely(
                    context,
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }) { Text("Open notification settings") }
        }
    }
}

@Composable
private fun TodaySection(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Today")
        OutlinedButton(onClick = { scope.launch { WaterReminders.fireNow(context, test = true) } }, modifier = Modifier.fillMaxWidth()) {
            Text("Send test notification")
        }
        OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Reset today's water")
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset today's water?") },
            text = { Text("Every drink logged today is deleted and the bottle goes back to empty.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        container.waterRepository.resetToday()
                        container.logEvent("Water reset", "Today's drinks cleared")
                    }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}
