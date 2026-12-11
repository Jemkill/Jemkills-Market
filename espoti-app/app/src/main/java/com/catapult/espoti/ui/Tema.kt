package com.catapult.espoti.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val colores = darkColorScheme(
    primary = Color(0xFFB69CFF),
    onPrimary = Color(0xFF1E0B4A),
    primaryContainer = Color(0xFF4A2F9E),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = Color(0xFFFF8FB1),
    onSecondary = Color(0xFF3E0019),
    background = Color(0xFF121016),
    onBackground = Color(0xFFE8E1EC),
    surface = Color(0xFF121016),
    onSurface = Color(0xFFE8E1EC),
    surfaceVariant = Color(0xFF2B2633),
    onSurfaceVariant = Color(0xFFCBC3D4),
    surfaceContainer = Color(0xFF1D1A23),
    surfaceContainerHigh = Color(0xFF27232E),
    surfaceContainerHighest = Color(0xFF322D39),
    outline = Color(0xFF948E9E),
)

@Composable
fun TemaEspoti(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colores, content = contenido)
}
