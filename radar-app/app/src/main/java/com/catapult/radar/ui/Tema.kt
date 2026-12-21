package com.catapult.radar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Paleta {
    val noche = Color(0xFF0B1020)
    val cristal = Color(0xEB0F172A)         // superficies flotantes sobre el mapa
    val cristalClaro = Color(0x1AFFFFFF)
    val borde = Color(0x1FFFFFFF)
    val acento = Color(0xFF22D3EE)          // cian
    val acento2 = Color(0xFF818CF8)         // índigo
    val texto = Color(0xFFF1F5F9)
    val textoSuave = Color(0xFF94A3B8)
    val peligro = Color(0xFFF43F5E)
    val oro = Color(0xFFFBBF24)
}

private val colores = darkColorScheme(
    primary = Paleta.acento,
    onPrimary = Color(0xFF042F36),
    secondary = Paleta.acento2,
    background = Paleta.noche,
    onBackground = Paleta.texto,
    surface = Color(0xFF111827),
    onSurface = Paleta.texto,
    surfaceVariant = Color(0xFF1E293B),
    onSurfaceVariant = Paleta.textoSuave,
    outline = Color(0xFF334155),
    error = Paleta.peligro,
)

private val tipos = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)

@Composable
fun TemaRadar(contenido: @Composable () -> Unit) =
    MaterialTheme(colorScheme = colores, typography = tipos, content = contenido)

/** Superficie translúcida con borde fino, el estilo de todo lo que flota sobre el mapa. */
fun Modifier.cristal(forma: Shape = RoundedCornerShape(24.dp), fondo: Color = Paleta.cristal): Modifier =
    this.background(fondo, forma).border(1.dp, Paleta.borde, forma)

@Composable
fun Cristal(
    modifier: Modifier = Modifier,
    radio: Dp = 24.dp,
    contenido: @Composable BoxScope.() -> Unit,
) = Box(modifier.cristal(RoundedCornerShape(radio)), content = contenido)
