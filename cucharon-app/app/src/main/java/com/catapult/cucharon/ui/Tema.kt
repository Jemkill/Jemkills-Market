package com.catapult.cucharon.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Oscuro y cálido: tomate, azafrán y fondo de sartén de hierro.
private val colores = darkColorScheme(
    primary = Color(0xFFFF8A65),
    onPrimary = Color(0xFF4A1300),
    primaryContainer = Color(0xFF8C2F12),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFFFC857),
    onSecondary = Color(0xFF3F2E00),
    secondaryContainer = Color(0xFF5C4300),
    onSecondaryContainer = Color(0xFFFFE08F),
    tertiary = Color(0xFF9CD67D),
    onTertiary = Color(0xFF0D3900),
    background = Color(0xFF15110F),
    onBackground = Color(0xFFEDE0DA),
    surface = Color(0xFF15110F),
    onSurface = Color(0xFFEDE0DA),
    surfaceVariant = Color(0xFF3A2E29),
    onSurfaceVariant = Color(0xFFD8C2BA),
    surfaceContainerLowest = Color(0xFF100C0A),
    surfaceContainerLow = Color(0xFF1D1815),
    surfaceContainer = Color(0xFF221C19),
    surfaceContainerHigh = Color(0xFF2C2622),
    surfaceContainerHighest = Color(0xFF37302C),
    outline = Color(0xFFA08D85),
    outlineVariant = Color(0xFF53433D),
    error = Color(0xFFFFB4AB),
)

@Composable
fun TemaCucharon(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colores, content = contenido)
}
