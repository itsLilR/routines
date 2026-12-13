package dev.lilrajoo.routines

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import dev.lilrajoo.routines.ui.places.PlacesScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RoutinesApp).container
        // No navigation yet (Task 10): show the places screen directly.
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    PlacesScreen(container, Modifier.safeDrawingPadding())
                }
            }
        }
    }
}
