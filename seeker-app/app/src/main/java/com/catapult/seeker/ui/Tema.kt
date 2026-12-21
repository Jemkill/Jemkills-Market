package com.catapult.seeker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val colores = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF00332D),
    primaryContainer = Color(0xFF0F766E),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF3B2500),
    tertiary = Color(0xFF93C5FD),
    background = Color(0xFF0E1416),
    onBackground = Color(0xFFE1E7E8),
    surface = Color(0xFF0E1416),
    onSurface = Color(0xFFE1E7E8),
    surfaceVariant = Color(0xFF26302F),
    onSurfaceVariant = Color(0xFFBAC7C5),
    surfaceContainer = Color(0xFF182022),
    surfaceContainerHigh = Color(0xFF212A2C),
    surfaceContainerHighest = Color(0xFF2B3537),
    outline = Color(0xFF85928F),
    error = Color(0xFFFF8A80),
)

/** Colores de las bajadas y subidas. */
val Baja = Color(0xFF4ADE80)
val Sube = Color(0xFFF87171)

@Composable
fun TemaSeeker(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colores, content = contenido)
}
