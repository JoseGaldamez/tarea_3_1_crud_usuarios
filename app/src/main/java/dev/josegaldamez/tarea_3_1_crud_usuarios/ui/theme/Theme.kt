package dev.josegaldamez.tarea_3_1_crud_usuarios.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF17614E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEEE0),
    onPrimaryContainer = Color(0xFF0C372B),
    secondaryContainer = Color(0xFFDEEBE4),
    onSecondaryContainer = Color(0xFF233C33),
    background = Color(0xFFF8FAF7),
    onBackground = Color(0xFF17251F),
    surface = Color(0xFFF8FAF7),
    onSurface = Color(0xFF17251F),
    surfaceVariant = Color(0xFFE1EAE3),
    onSurfaceVariant = Color(0xFF46584E),
    surfaceContainer = Color(0xFFEAF1EB),
    surfaceContainerHigh = Color(0xFFE4EDE6),
    outline = Color(0xFF6C7D73),
    outlineVariant = Color(0xFFCBD9D0)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9AD7C2),
    onPrimary = Color(0xFF0A372B),
    primaryContainer = Color(0xFF205143),
    onPrimaryContainer = Color(0xFFCBEEE0),
    secondaryContainer = Color(0xFF2B4037),
    onSecondaryContainer = Color(0xFFD8E9DF),
    background = Color(0xFF131C18),
    onBackground = Color(0xFFE1EAE4),
    surface = Color(0xFF131C18),
    onSurface = Color(0xFFE1EAE4),
    surfaceVariant = Color(0xFF304038),
    onSurfaceVariant = Color(0xFFBDCEC3),
    surfaceContainer = Color(0xFF1C2821),
    surfaceContainerHigh = Color(0xFF253229),
    outline = Color(0xFF879B8F),
    outlineVariant = Color(0xFF3F5047)
)

@Composable
fun Tarea_3_1_crud_usuariosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
