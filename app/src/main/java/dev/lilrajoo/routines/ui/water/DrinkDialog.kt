package dev.lilrajoo.routines.ui.water

import dev.lilrajoo.routines.ui.blocks.PickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** "Today", "Yesterday", then "Mon 14 Dec". */
fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> DateTimeFormatter.ofPattern("EEE d MMM").format(day)
}

/** Why a drink can't be saved, or null when it can. */
fun drinkProblem(ml: Int?, at: ZonedDateTime, now: ZonedDateTime): String? = when {
    ml == null || ml !in 1..5000 -> "Enter an amount from 1 to 5000 ml."
    at.isAfter(now) -> "That time hasn't happened yet."
    else -> null
}

/**
 * Add a drink at an earlier time, or edit one. [onDelete] is shown only when editing.
 * The day can be any of the last 7 days.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrinkDialog(
    title: String,
    quickAmounts: List<Int>,
    initialMl: Int?,
    initialTime: ZonedDateTime,
    onSave: (ml: Int, at: ZonedDateTime) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    var amount by remember { mutableStateOf(initialMl?.toString() ?: "") }
    var day by remember { mutableStateOf(initialTime.toLocalDate()) }
    var time by remember { mutableStateOf(initialTime.toLocalTime().withSecond(0).withNano(0)) }
    var dayMenu by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }

    val at = ZonedDateTime.of(day, time, zone)
    val problem = drinkProblem(amount.toIntOrNull(), at, ZonedDateTime.now(zone))

    if (picking) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { time = LocalTime.of(state.hour, state.minute); picking = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    quickAmounts.take(3).forEach { ml ->
                        FilterChip(selected = amount == ml.toString(), onClick = { amount = ml.toString() }, label = { Text("$ml ml") })
                    }
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { v -> amount = v.filter(Char::isDigit).take(4) },
                    label = { Text("Amount (ml)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dayMenu = true }) { Text(dayLabel(day, today)) }
                    if (dayMenu) {
                        PickerDialog(
                            title = "Day",
                            options = (0L..6L).map { today.minusDays(it) }.map { it.toString() to dayLabel(it, today) },
                            selected = day.toString(),
                            onPick = { day = LocalDate.parse(it); dayMenu = false },
                            onDismiss = { dayMenu = false },
                        )
                    }
                    OutlinedButton(onClick = { picking = true }) { Text("%02d:%02d".format(time.hour, time.minute)) }
                }
                if (problem != null && amount.isNotEmpty()) {
                    Text(problem, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = problem == null, onClick = { onSave(amount.toInt(), at) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
