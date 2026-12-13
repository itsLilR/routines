package dev.lilrajoo.routines.ui.places

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dev.lilrajoo.routines.AppContainer
import dev.lilrajoo.routines.BuildConfig
import dev.lilrajoo.routines.data.AreaEntity
import dev.lilrajoo.routines.data.PlaceEntity
import java.io.File
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Polygon

private const val TAG = "PlaceEditor"
private const val DEFAULT_RADIUS_M = 150f
private const val MIN_RADIUS_M = 100f
private const val MAX_RADIUS_M = 1000f

/** An area being edited. [id] is 0 until saved. */
private class DraftArea(val id: Long, lat: Double, lng: Double, radiusM: Float) {
    var lat by mutableStateOf(lat)
    var lng by mutableStateOf(lng)
    var radiusM by mutableStateOf(radiusM)
}

@Composable
fun PlaceEditorScreen(
    container: AppContainer,
    placeId: Long,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    val areas = remember { mutableStateListOf<DraftArea>() }
    var selected by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(placeId == 0L) }
    var message by remember { mutableStateOf<String?>(null) }
    val originalAreaIds = remember { mutableStateListOf<Long>() }

    LaunchedEffect(placeId) {
        if (placeId != 0L) {
            val existing = container.placeDao.areasOf(placeId)
            name = container.placeDao.places().firstOrNull { it.id == placeId }?.name.orEmpty()
            areas.clear()
            areas.addAll(existing.map { DraftArea(it.id, it.lat, it.lng, it.radiusM) })
            originalAreaIds.clear()
            originalAreaIds.addAll(existing.map { it.id })
            loaded = true
        }
    }

    fun setPin(lat: Double, lng: Double) {
        if (areas.isEmpty()) {
            areas.add(DraftArea(0, lat, lng, DEFAULT_RADIUS_M))
            selected = 0
        } else {
            val area = areas[selected.coerceIn(areas.indices)]
            area.lat = lat
            area.lng = lng
        }
    }

    fun fetchLocation() {
        try {
            @SuppressLint("MissingPermission")
            val task = LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            task.addOnSuccessListener { loc ->
                if (loc != null) setPin(loc.latitude, loc.longitude)
                else message = "Could not get a location fix."
            }
            task.addOnFailureListener { message = "Could not get a location fix." }
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission missing: ${e.message}")
            message = "Location permission is needed."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) fetchLocation() else message = "Location permission denied."
    }

    fun useCurrentLocation() {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) fetchLocation() else permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    if (!loaded) return

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        PlaceMap(
            areas = areas,
            selected = selected,
            onTap = ::setPin,
            modifier = Modifier.fillMaxWidth().height(380.dp),
        )
        Text("Tap the map to move the selected area's pin.", style = MaterialTheme.typography.bodySmall)

        Text("Areas")
        areas.forEachIndexed { index, area ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = index == selected, onClick = { selected = index }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = index == selected, onClick = { selected = index })
                Text(
                    "Area ${index + 1}: %.5f, %.5f, %d m".format(area.lat, area.lng, area.radiusM.toInt()),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    areas.removeAt(index)
                    selected = selected.coerceIn(0, (areas.size - 1).coerceAtLeast(0))
                }) { Text("Remove") }
            }
        }

        areas.getOrNull(selected)?.let { area ->
            Text("Radius: ${area.radiusM.toInt()} m")
            Slider(
                value = area.radiusM,
                onValueChange = { area.radiusM = it },
                valueRange = MIN_RADIUS_M..MAX_RADIUS_M,
            )
        }


        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = ::useCurrentLocation) { Text("Use my current location") }
            OutlinedButton(onClick = {
                val (lat, lng) = areas.lastOrNull()?.let { it.lat to it.lng } ?: (0.0 to 0.0)
                areas.add(DraftArea(0, lat, lng, DEFAULT_RADIUS_M))
                selected = areas.lastIndex
            }) { Text("Add area") }
        }

        message?.let { Text(it) }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = name.isNotBlank() && areas.isNotEmpty(),
                onClick = {
                    scope.launch {
                        savePlace(container, placeId, name.trim(), areas.toList(), originalAreaIds.toList())
                        onDone()
                    }
                },
            ) { Text("Save") }
            TextButton(onClick = onDone) { Text("Cancel") }
        }
    }
}

private suspend fun savePlace(
    container: AppContainer,
    placeId: Long,
    name: String,
    areas: List<DraftArea>,
    originalAreaIds: List<Long>,
) {
    val dao = container.placeDao
    val id = if (placeId == 0L) {
        dao.insertPlace(PlaceEntity(name = name))
    } else {
        dao.updatePlace(PlaceEntity(id = placeId, name = name))
        placeId
    }
    val keptIds = areas.map { it.id }.toSet()
    for (removed in originalAreaIds.filter { it !in keptIds }) {
        dao.deleteArea(AreaEntity(id = removed, placeId = id, lat = 0.0, lng = 0.0, radiusM = 0f))
    }
    for (area in areas) {
        val entity = AreaEntity(id = area.id, placeId = id, lat = area.lat, lng = area.lng, radiusM = area.radiusM)
        if (area.id == 0L) dao.insertArea(entity) else dao.updateArea(entity)
    }
    container.geofenceManager.registerAll()
}

@Composable
private fun PlaceMap(
    areas: List<DraftArea>,
    selected: Int,
    onTap: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnTap by rememberUpdatedState(onTap)
    // Recentre only when the pin or selection moves, never while the radius slider drags.
    val lastCentre = remember { arrayOfNulls<GeoPoint>(1) }
    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            // Keep the page's scroll from stealing pans and pinches on the map.
            setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
            controller.setZoom(16.0)
            val first = areas.firstOrNull()
            controller.setCenter(if (first != null) GeoPoint(first.lat, first.lng) else GeoPoint(51.5074, -0.1278))
            overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                        currentOnTap(p.latitude, p.longitude)
                        return true
                    }

                    override fun longPressHelper(p: GeoPoint): Boolean = false
                }),
            )
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose { mapView.onPause(); mapView.onDetach() }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
        update = { map ->
            map.overlays.removeAll { it is Polygon }
            areas.forEachIndexed { index, area ->
                val circle = Polygon(map).apply {
                    points = Polygon.pointsAsCircle(GeoPoint(area.lat, area.lng), area.radiusM.toDouble())
                    fillPaint.color = if (index == selected) 0x552196F3 else 0x33888888
                    outlinePaint.color = if (index == selected) 0xFF2196F3.toInt() else 0xFF888888.toInt()
                    outlinePaint.strokeWidth = 3f
                }
                map.overlays.add(circle)
            }
            areas.getOrNull(selected)?.let {
                val centre = GeoPoint(it.lat, it.lng)
                if (lastCentre[0] != centre) {
                    lastCentre[0] = centre
                    map.controller.animateTo(centre)
                }
            }
            map.invalidate()
        },
    )
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    config.userAgentValue = BuildConfig.APPLICATION_ID
    val base = File(context.cacheDir, "osmdroid").apply { mkdirs() }
    config.osmdroidBasePath = base
    config.osmdroidTileCache = File(base, "tiles").apply { mkdirs() }
}
