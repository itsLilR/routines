package dev.lilrajoo.routines.ui.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.data.PlaceEntity
import kotlinx.coroutines.launch

/** Id of the place being edited; [NEW_PLACE] for a new one; null while showing the list. */
private const val NEW_PLACE = 0L

@Composable
fun PlacesScreen(container: AppContainer, modifier: Modifier = Modifier) {
    var editing by remember { mutableStateOf<Long?>(null) }
    val current = editing
    if (current != null) {
        PlaceEditorScreen(
            container = container,
            placeId = current,
            onDone = { editing = null },
            modifier = modifier,
        )
        return
    }

    val places by container.placeDao.observePlaces().collectAsState(initial = emptyList())
    val areas by container.placeDao.observeAreas().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Places", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Button(onClick = { editing = NEW_PLACE }) { Text("Add place") }
        }
        if (places.isEmpty()) {
            Text("No places yet.", modifier = Modifier.padding(top = 16.dp))
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(places, key = { it.id }) { place ->
                PlaceRow(
                    place = place,
                    areaCount = areas.count { it.placeId == place.id },
                    onOpen = { editing = place.id },
                    onDelete = {
                        scope.launch {
                            container.placeDao.deletePlace(place)
                            container.geofenceManager.registerAll()
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun PlaceRow(place: PlaceEntity, areaCount: Int, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(place.name, style = MaterialTheme.typography.titleMedium)
            Text(
                if (areaCount == 1) "1 area" else "$areaCount areas",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(onClick = onDelete) { Text("Delete") }
    }
}
