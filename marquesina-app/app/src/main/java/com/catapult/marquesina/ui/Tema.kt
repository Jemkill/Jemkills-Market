package com.catapult.marquesina.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.ModoTema

@Composable
fun esOscuro(ajustes: Ajustes): Boolean = when (ajustes.tema) {
    ModoTema.SISTEMA -> isSystemInDarkTheme()
    ModoTema.CLARO -> false
    ModoTema.OSCURO -> true
}

@Composable
fun TemaMarquesina(ajustes: Ajustes, contenido: @Composable () -> Unit) {
    val oscuro = esOscuro(ajustes)
    val context = LocalContext.current
    var esquema = if (ajustes.colorDinamico && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (oscuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        esquemaDesde(Color(ajustes.colorPropio.toInt()), oscuro)
    }
    if (oscuro && ajustes.negroPuro) {
        esquema = esquema.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0B0B0B),
            surfaceContainer = Color(0xFF121212),
        )
    }
    MaterialTheme(colorScheme = esquema, typography = tipografia, content = contenido)
}

/** Esquema de colores a partir de un solo color, mezclándolo con blanco o negro. */
fun esquemaDesde(base: Color, oscuro: Boolean): ColorScheme {
    fun mezcla(otro: Color, t: Float) = lerp(base, otro, t)
    return if (!oscuro) {
        lightColorScheme(
            primary = base,
            onPrimary = if (base.luminance() > 0.5f) Color.Black else Color.White,
            primaryContainer = mezcla(Color.White, 0.78f),
            onPrimaryContainer = mezcla(Color.Black, 0.6f),
            secondary = mezcla(Color.Gray, 0.4f),
            secondaryContainer = mezcla(Color.White, 0.86f),
            onSecondaryContainer = mezcla(Color.Black, 0.65f),
            tertiary = lerp(base, Color(0xFFE65100), 0.6f),
            tertiaryContainer = lerp(Color(0xFFFFE0B2), base, 0.1f),
            background = mezcla(Color.White, 0.97f),
            surface = mezcla(Color.White, 0.97f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = mezcla(Color.White, 0.95f),
            surfaceContainer = mezcla(Color.White, 0.92f),
            surfaceContainerHigh = mezcla(Color.White, 0.89f),
            surfaceContainerHighest = mezcla(Color.White, 0.86f),
        )
    } else {
        val claro = mezcla(Color.White, 0.45f)
        darkColorScheme(
            primary = claro,
            onPrimary = mezcla(Color.Black, 0.7f),
            primaryContainer = mezcla(Color.Black, 0.55f),
            onPrimaryContainer = mezcla(Color.White, 0.8f),
            secondary = mezcla(Color.LightGray, 0.5f),
            secondaryContainer = mezcla(Color.Black, 0.7f),
            onSecondaryContainer = mezcla(Color.White, 0.8f),
            tertiary = Color(0xFFFFB74D),
            tertiaryContainer = Color(0xFF5D3A00),
            background = mezcla(Color.Black, 0.92f),
            surface = mezcla(Color.Black, 0.92f),
            surfaceContainerLowest = mezcla(Color.Black, 0.95f),
            surfaceContainerLow = mezcla(Color.Black, 0.9f),
            surfaceContainer = mezcla(Color.Black, 0.87f),
            surfaceContainerHigh = mezcla(Color.Black, 0.84f),
            surfaceContainerHighest = mezcla(Color.Black, 0.8f),
        )
    }
}

private val tipografia = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    )
}

/** Colores con los que se pintan las líneas (no son los oficiales: solo sirven para distinguirlas de un vistazo). */
private val coloresLineas = listOf(
    0xFFE53935, 0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFF00ACC1,
    0xFFD81B60, 0xFF3949AB, 0xFF7CB342, 0xFFF4511E, 0xFF00897B, 0xFF6D4C41,
    0xFF5E35B1, 0xFFC0CA33, 0xFF039BE5, 0xFFE91E63,
)

fun colorLinea(etiqueta: String): Color {
    val e = etiqueta.uppercase()
    return when {
        e.startsWith("N") -> Color(0xFF283593) // nocturnas
        e.startsWith("E") || e == "SE" -> Color(0xFFF9A825) // especiales y escolares
        e == "LC" -> Color(0xFF00838F)
        else -> {
            // Las variantes C1/C2 de una misma línea comparten color.
            val base = Regex("^\\d+").find(e)?.value ?: e
            Color(coloresLineas[(base.hashCode() and 0x7fffffff) % coloresLineas.size])
        }
    }
}

fun textoSobre(color: Color): Color = if (color.luminance() > 0.55f) Color(0xFF1A1A1A) else Color.White
