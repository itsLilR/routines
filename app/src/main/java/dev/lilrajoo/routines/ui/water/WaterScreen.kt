package dev.lilrajoo.routines.ui.water

import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import dev.lilrajoo.routines.ui.theme.Motion
import dev.lilrajoo.routines.ui.theme.motionSpring
import dev.lilrajoo.routines.ui.theme.motionTween
import dev.lilrajoo.routines.ui.theme.rememberReduceMotion
import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.ZonedDateTime
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import dev.lilrajoo.routines.ui.theme.Accent
import dev.lilrajoo.routines.ui.theme.Radii
import dev.lilrajoo.routines.ui.theme.RoutinesAccents
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.DrinkEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaterScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: WaterViewModel = viewModel(factory = WaterViewModel.Factory(container))
    val state by vm.state.collectAsState()
    val history by vm.history.collectAsState()
    var addingOn by remember { mutableStateOf<java.time.LocalDate?>(null) }
    val adding = addingOn != null
    var editing by remember { mutableStateOf<DrinkEntity?>(null) }
    if (adding) {
        DrinkDialog(
            title = "Add a drink",
            quickAmounts = state.quickAmountsMl,
            initialMl = state.quickAmountsMl.firstOrNull(),
            initialTime = addTimeFor(addingOn!!),
            onSave = { ml, at -> vm.logAt(ml, at); addingOn = null },
            onDismiss = { addingOn = null },
        )
    }
    editing?.let { drink ->
        DrinkDialog(
            title = "Edit drink",
            quickAmounts = state.quickAmountsMl,
            initialMl = drink.ml,
            initialTime = Instant.ofEpochMilli(drink.timestampMillis).atZone(ZoneId.systemDefault()),
            onSave = { ml, at -> vm.edit(drink.id, ml, at); editing = null },
            onDismiss = { editing = null },
            onDelete = { vm.undo(drink.id); editing = null },
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Water") },
                actions = {
                    StreakBadge(container)
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Water settings") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          item {
            val tones = RoutinesAccents[Accent.WATER]
            Card(
                Modifier.fillMaxWidth(),
                shape = Radii.hero,
                colors = CardDefaults.cardColors(containerColor = tones.container, contentColor = tones.onContainer),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val reduce = rememberReduceMotion()
                    val shownTotal by animateIntAsState(state.totalMl, motionTween(reduce, Motion.COUNT_UP_MS), label = "total")
                    val shownMax by animateIntAsState(displayMaxMl(state.totalMl, state.goalMl), motionTween(reduce, Motion.COUNT_UP_MS), label = "max")
                    Text(
                        "${formatLitres(shownTotal)} / ${formatLitres(shownMax)}",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    BottleView(
                        fraction = fillFraction(state.totalMl, displayMaxMl(state.totalMl, state.goalMl)),
                        modifier = Modifier.padding(vertical = 12.dp).height(220.dp).fillMaxWidth(0.4f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        state.quickAmountsMl.forEach { ml ->
                            val press = remember { MutableInteractionSource() }
                            val pressed by press.collectIsPressedAsState()
                            val scale by animateFloatAsState(
                                if (pressed) Motion.BUTTON_PRESS_SCALE else 1f,
                                motionSpring(reduce, Spring.StiffnessMedium), label = "quickScale",
                            )
                            Button(
                                onClick = { vm.log(ml) },
                                interactionSource = press,
                                modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
                                shape = Radii.chip,
                                colors = ButtonDefaults.buttonColors(containerColor = tones.onContainer, contentColor = tones.container),
                            ) { Text("+$ml ml") }
                        }
                    }
                }
            }
          }
          item {
            WaterHistoryCard(
                history,
                onShiftMonth = vm::shiftMonth,
                onEditDrink = { editing = it },
                onAddForDay = { addingOn = it },
                modifier = Modifier.padding(top = 16.dp),
            )
          }
          item {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Today",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { addingOn = java.time.LocalDate.now() }) { Text("Add earlier drink") }
            }
            if (state.drinks.isEmpty()) {
                Text("Nothing logged yet.", modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
            }
          }
          items(state.drinks.sortedByDescending { it.timestampMillis }, key = { it.id }) { drink ->
              Column(Modifier.animateItem()) {
                  DrinkRow(drink, onUndo = { vm.undo(drink.id) }, onClick = { editing = drink })
                  HorizontalDivider()
              }
          }
        }
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrinkRow(drink: DrinkEntity, onUndo: () -> Unit, onClick: () -> Unit) {
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onUndo()
    }
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("Undo", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${drink.ml} ml", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                timeFormat.format(Instant.ofEpochMilli(drink.timestampMillis).atZone(ZoneId.systemDefault())),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Half an hour ago for today; midday for an earlier day. */
private fun addTimeFor(day: java.time.LocalDate): ZonedDateTime =
    if (day == java.time.LocalDate.now()) ZonedDateTime.now().minusMinutes(30)
    else day.atTime(12, 0).atZone(ZoneId.systemDefault())
