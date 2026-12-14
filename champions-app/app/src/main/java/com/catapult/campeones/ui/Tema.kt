package com.catapult.campeones.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CatchingPokemon
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Las partes de la app. Cada una tiene su color para que se distingan de un vistazo
 * (como las pestañas de P*** TUS o las secciones de Mi dieta).
 */
enum class Parte(val titulo: String, val icono: ImageVector, val color: Color) {
    POKEDEX("Pokédex", Icons.Rounded.CatchingPokemon, Color(0xFF0E9C8A)),
    FAVORITOS("Favoritos", Icons.Rounded.Star, Color(0xFFD18A00)),
    EQUIPOS("Equipos", Icons.Rounded.Groups, Color(0xFFC62828)),
    CALCULADORA("Daño", Icons.Rounded.Calculate, Color(0xFF5E4BB8)),
}

/** Tema general: el de la Pokédex. */
@Composable
fun TemaCampeones(contenido: @Composable () -> Unit) = TemaParte(Parte.POKEDEX, contenido)

/** Tema con el color de una parte de la app. */
@Composable
fun TemaParte(parte: Parte, contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquemaDesde(parte.color, isSystemInDarkTheme()), typography = tipografia, content = contenido)
}

/** Esquema de colores a partir de un solo color, mezclándolo con blanco o negro (igual que en P*** TUS). */
fun esquemaDesde(base: Color, oscuro: Boolean): ColorScheme {
    fun mezcla(otro: Color, t: Float) = lerp(base, otro, t)
    return if (!oscuro) {
        lightColorScheme(
            primary = base,
            onPrimary = if (base.luminance() > 0.5f) Color.Black else Color.White,
            primaryContainer = mezcla(Color.White, 0.80f),
            onPrimaryContainer = mezcla(Color.Black, 0.6f),
            secondary = mezcla(Color.Gray, 0.4f),
            secondaryContainer = mezcla(Color.White, 0.88f),
            onSecondaryContainer = mezcla(Color.Black, 0.65f),
            tertiary = Color(0xFFB45309),
            tertiaryContainer = Color(0xFFFDE7C2),
            onTertiaryContainer = Color(0xFF5A2A00),
            background = mezcla(Color.White, 0.96f),
            surface = mezcla(Color.White, 0.96f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = mezcla(Color.White, 0.94f),
            surfaceContainer = mezcla(Color.White, 0.92f),
            surfaceContainerHigh = mezcla(Color.White, 0.89f),
            surfaceContainerHighest = mezcla(Color.White, 0.86f),
            surfaceVariant = mezcla(Color.White, 0.90f),
            outlineVariant = mezcla(Color(0xFFD9DEDB), 0.85f),
        )
    } else {
        val claro = mezcla(Color.White, 0.40f)
        darkColorScheme(
            primary = claro,
            onPrimary = mezcla(Color.Black, 0.7f),
            primaryContainer = mezcla(Color.Black, 0.6f),
            onPrimaryContainer = mezcla(Color.White, 0.8f),
            secondary = mezcla(Color.LightGray, 0.5f),
            secondaryContainer = mezcla(Color.Black, 0.72f),
            onSecondaryContainer = mezcla(Color.White, 0.8f),
            tertiary = Color(0xFFFFB74D),
            tertiaryContainer = Color(0xFF4A2E00),
            onTertiaryContainer = Color(0xFFFFDDB0),
            background = mezcla(Color.Black, 0.92f),
            surface = mezcla(Color.Black, 0.92f),
            surfaceContainerLowest = mezcla(Color.Black, 0.88f),
            surfaceContainerLow = mezcla(Color.Black, 0.90f),
            surfaceContainer = mezcla(Color.Black, 0.86f),
            surfaceContainerHigh = mezcla(Color.Black, 0.83f),
            surfaceContainerHighest = mezcla(Color.Black, 0.79f),
            surfaceVariant = mezcla(Color.Black, 0.82f),
            outlineVariant = mezcla(Color(0xFF2D3A33), 0.85f),
        )
    }
}

private val tipografia = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    )
}
