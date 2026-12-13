package dev.lilrajoo.routines

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.lilrajoo.routines.ui.places.PlacesScreen
import dev.lilrajoo.routines.ui.water.WaterScreen
import dev.lilrajoo.routines.ui.water.WaterSettingsScreen

/** Temporary navigation until Task 10 adds the bottom nav. */
private enum class Screen { Water, Places, WaterSettings }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RoutinesApp).container
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    var screen by rememberSaveable { mutableStateOf(Screen.Water) }
                    BackHandler(enabled = screen != Screen.Water) { screen = Screen.Water }
                    val modifier = Modifier.safeDrawingPadding()
                    when (screen) {
                        Screen.Water -> WaterScreen(
                            container,
                            onOpenPlaces = { screen = Screen.Places },
                            onOpenSettings = { screen = Screen.WaterSettings },
                            modifier = modifier,
                        )
                        Screen.Places -> PlacesScreen(container, modifier)
                        Screen.WaterSettings -> WaterSettingsScreen(container, onBack = { screen = Screen.Water }, modifier = modifier)
                    }
                }
            }
        }
    }
}
