package com.catapult.dexteca.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CatchingPokemon
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.SportsEsports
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
import com.catapult.dexteca.datos.Seccion

/**
 * Las partes de la app, cada una con su color (como en Pokimon Shampions).
 */
enum class Parte(val titulo: String, val icono: ImageVector, val color: Color) {
    POKEDEX("Pokédex", Icons.Rounded.CatchingPokemon, Color(0xFF0E9C8A)),
    DATOS("Datos", Icons.AutoMirrored.Rounded.MenuBook, Color(0xFFD18A00)),
    JUEGOS("Juegos", Icons.Rounded.SportsEsports, Color(0xFFC62828)),
    DESCARGA("Descarga", Icons.Rounded.CloudDownload, Color(0xFF3949AB)),
}

/** Parte a la que pertenece cada sección de la wiki. */
fun parteDe(s: Seccion): Parte = when (s) {
    Seccion.POKEMON -> Parte.POKEDEX
    Seccion.MOVIMIENTOS, Seccion.HABILIDADES, Seccion.OBJETOS, Seccion.MECANICA -> Parte.DATOS
    Seccion.JUEGOS, Seccion.GUIAS, Seccion.LUGARES -> Parte.JUEGOS
    Seccion.OTRAS -> Parte.DATOS
}

/** Tema con el color de una parte de la app. */
@Composable
fun TemaParte(parte: Parte, contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = esquemaDesde(parte.color, isSystemInDarkTheme()), typography = tipografia, content = contenido)
}

private val coloresTipo = mapOf(
    "normal" to 0xFFA8A77A, "fuego" to 0xFFEE8130, "agua" to 0xFF6390F0, "planta" to 0xFF7AC74C,
    "electrico" to 0xFFE6B800, "hielo" to 0xFF5FC9C4, "lucha" to 0xFFC22E28, "veneno" to 0xFFA33EA1,
    "tierra" to 0xFFD4A940, "volador" to 0xFF8F78E8, "psiquico" to 0xFFF95587, "bicho" to 0xFF9AAD12,
    "roca" to 0xFFB6A136, "fantasma" to 0xFF735797, "dragon" to 0xFF6F35FC, "siniestro" to 0xFF705746,
    "acero" to 0xFF8E8EAE, "hada" to 0xFFD685AD,
)

private val nombresTipo = mapOf(
    "electrico" to "Eléctrico", "psiquico" to "Psíquico", "dragon" to "Dragón",
)

fun colorTipo(clave: String) = Color(coloresTipo[clave] ?: 0xFF888888)
fun nombreTipo(clave: String) = nombresTipo[clave] ?: clave.replaceFirstChar { it.uppercase() }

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
