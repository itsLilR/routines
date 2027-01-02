package dev.lilrajoo.routines.ui.blocks

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** The 8 tile gradients; an entity stores the first colour of its gradient as an ARGB int. */
val PaletteGradients: List<Pair<Color, Color>> = listOf(
    Color(0xFF5C6BC0) to Color(0xFF3949AB),
    Color(0xFF26A69A) to Color(0xFF00897B),
    Color(0xFFEF5350) to Color(0xFFE53935),
    Color(0xFFFFA726) to Color(0xFFFB8C00),
    Color(0xFF66BB6A) to Color(0xFF43A047),
    Color(0xFFAB47BC) to Color(0xFF8E24AA),
    Color(0xFF29B6F6) to Color(0xFF039BE5),
    Color(0xFF78909C) to Color(0xFF546E7A),
)

/** Gradient for a stored colour; unknown or unset (0) falls back to the first. */
fun gradientFor(color: Int): Pair<Color, Color> =
    PaletteGradients.firstOrNull { it.first.toArgb() == color } ?: PaletteGradients.first()

/** What a screen reader calls each gradient, in the same order. */
private val ColourNames = listOf("Indigo", "Teal", "Red", "Orange", "Green", "Purple", "Blue", "Grey")

/** What a screen reader calls an icon; some keys are kept from older icons. */
private fun iconName(key: String): String = when (key) {
    "bedtime" -> "Lock"
    "work" -> "Tool"
    else -> choiceLabel(key)
}

/** Icon keys stored on macros and modes, mapped to the icons the app ships. */
val PaletteIcons: List<Pair<String, ImageVector>> = listOf(
    "star" to Icons.Filled.Star,
    "home" to Icons.Filled.Home,
    "bedtime" to Icons.Filled.Lock,
    "favorite" to Icons.Filled.Favorite,
    "notifications" to Icons.Filled.Notifications,
    "play" to Icons.Filled.PlayArrow,
    "place" to Icons.Filled.Place,
    "phone" to Icons.Filled.Phone,
    "call" to Icons.Filled.Call,
    "email" to Icons.Filled.Email,
    "work" to Icons.Filled.Build,
    "person" to Icons.Filled.Person,
    "face" to Icons.Filled.Face,
    "calendar" to Icons.Filled.DateRange,
    "thumb_up" to Icons.Filled.ThumbUp,
    "settings" to Icons.Filled.Settings,
)

fun iconFor(key: String): ImageVector = PaletteIcons.firstOrNull { it.first == key }?.second ?: Icons.Filled.Star

@Composable
fun ColorPicker(selected: Int, onPick: (Int) -> Unit) {
    val current = gradientFor(selected).first.toArgb()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaletteGradients.forEachIndexed { i, (a, b) ->
            val argb = a.toArgb()
            Box(
                Modifier.size(48.dp)
                    .semantics { contentDescription = ColourNames[i] }
                    .selectable(selected = argb == current, role = Role.RadioButton) { onPick(argb) }
                    .background(Brush.linearGradient(listOf(a, b)), CircleShape)
                    .then(if (argb == current) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
            )
        }
    }
}

@Composable
fun IconPicker(selected: String, color: Int, onPick: (String) -> Unit) {
    val (a, b) = gradientFor(color)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaletteIcons.forEach { (key, vector) ->
            val chosen = key == selected || (selected.isEmpty() && key == PaletteIcons.first().first)
            Box(
                Modifier.size(48.dp)
                    .selectable(selected = chosen, role = Role.RadioButton) { onPick(key) }
                    .background(
                        if (chosen) Brush.linearGradient(listOf(a, b)) else Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant),
                        ),
                        RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(vector, contentDescription = iconName(key), tint = if (chosen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
