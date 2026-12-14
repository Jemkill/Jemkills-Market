package com.catapult.cucharon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.catapult.cucharon.datos.Categorias

/** Colores de todo el pixel art de la app (gato, olla e iconos). */
internal val PALETA_PIXEL: Map<Char, Color> = mapOf(
    'K' to Color(0xFF281E1C),
    'W' to Color(0xFFFFF8F0),
    'w' to Color(0xFFD6D0CA),
    'T' to Color(0xFF6E6A66),
    't' to Color(0xFF3E3A38),
    'O' to Color(0xFFC99A62),
    'o' to Color(0xFFA07040),
    'P' to Color(0xFFF496A0),
    'V' to Color(0xFFA8B84A),
    'E' to Color(0xFF1E1E28),
    'N' to Color(0xFFFAFAFA),
    'H' to Color(0xFFFFFFFF),
    'h' to Color(0xFFD6D6E2),
    'R' to Color(0xFFD6482C),
    'r' to Color(0xFFF07846),
    'Y' to Color(0xFFFFD640),
    'y' to Color(0xFFE0A020),
    'F' to Color(0xFFFF8020),
    'B' to Color(0xFFA06434),
    'b' to Color(0xFF6E4222),
    'L' to Color(0xFF6CB040),
    'l' to Color(0xFF3E7A2A),
    'A' to Color(0xFF8CC8F0),
    'a' to Color(0xFF4A88C8),
    'C' to Color(0xFFF6E2B0),
    'c' to Color(0xFFD8B070),
    'S' to Color(0xFFEBEBF0),
    'G' to Color(0xFF545C6E),
    'g' to Color(0xFF8C96AA),
    'M' to Color(0xFFE86A9A),
    'd' to Color(0xFF383E4C),
)

/** Dibuja un sprite (una cadena por fila; «.» es transparente) con píxeles cuadrados nítidos. */
@Composable
fun PixelArt(sprite: List<String>, modifier: Modifier = Modifier) {
    val ancho = sprite.maxOf { it.length }
    val alto = sprite.size
    Canvas(modifier) {
        val lado = minOf(size.width / ancho, size.height / alto)
        val x0 = (size.width - lado * ancho) / 2
        val y0 = (size.height - lado * alto) / 2
        sprite.forEachIndexed { y, fila ->
            fila.forEachIndexed { x, c ->
                val color = PALETA_PIXEL[c] ?: return@forEachIndexed
                // Un poco más grande para que no se vean rayas entre píxeles.
                drawRect(color, Offset(x0 + x * lado, y0 + y * lado), Size(lado + 0.6f, lado + 0.6f))
            }
        }
    }
}

/** La gata del usuario con gorro de cocinero (para la cabecera). */
@Composable
fun CabezaGato(modifier: Modifier = Modifier) {
    val sprite = remember { (GORRO.map { ".$it." } + CABEZA) }
    PixelArt(sprite, modifier)
}

/** Icono de una categoría: pixel art para las de serie; el emoji para las que crea el usuario. */
@Composable
fun IconoCategoria(nombre: String, tamano: Dp = 20.dp) {
    val sprite = ICONOS_CATEGORIA[nombre]
    if (sprite != null) PixelArt(sprite, Modifier.size(tamano))
    else Text(Categorias.buscar(nombre)?.emoji ?: Categorias.EMOJI_POR_DEFECTO)
}

/** Icono y nombre de una categoría en una fila. */
@Composable
fun EtiquetaCategoria(nombre: String, style: TextStyle = LocalTextStyle.current, tamano: Dp = 22.dp, sufijo: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconoCategoria(nombre, tamano)
        Text(nombre + sufijo, style = style)
    }
}

internal val ICONOS_CATEGORIA: Map<String, List<String>> = mapOf(
    "Desayunos" to listOf(
        "................",
        "....S..S........",
        ".....S..S.......",
        "....S..S........",
        "................",
        "..KKKKKKKKK.....",
        "..KHHHHHHHKKK...",
        "..KbbbbbbbK.K...",
        "..KHHHHHHHK.K...",
        "..KHHHHHHHKKK...",
        "..KHHHHHHhK.....",
        "...KHHHHhK......",
        ".KKKKKKKKKKK....",
        ".KhhhhhhhhhK....",
        "..KKKKKKKKK.....",
        "................",
    ),
    "Entrantes y tapas" to listOf(
        "........K.......",
        ".......KBK......",
        "......KLLLK.....",
        "......KLlLK.....",
        ".......KKK......",
        "........B.......",
        "........B.......",
        "...KKKKKBKKKK...",
        "..KRRrRRBRRrRK..",
        "..KRrRRRBRRRRK..",
        "..KCCCCCCCCCCK..",
        ".KCCcCCCCCCcCCK.",
        ".KCCCCCcCCCCCCK.",
        ".KcCCCCCCCCCCcK.",
        "..KKKKKKKKKKKK..",
        "................",
    ),
    "Ensaladas" to listOf(
        "................",
        "................",
        "......KK..KK....",
        "...KKKLLKKllK...",
        "..KLLlLRRLLLLK..",
        ".KLlLLRrRLlLLLK.",
        ".KLLLLLRLLLRRlK.",
        "KKKKKKKKKKKKKKKK",
        "KHHHHHHHHHHHHHHK",
        ".KHHHHHHHHHHHhK.",
        ".KHHHHHHHHHHHhK.",
        "..KHHHHHHHHHhK..",
        "...KhHHHHHHhK...",
        "....KKKKKKKK....",
        "................",
        "................",
    ),
    "Sopas y cremas" to listOf(
        "................",
        "....S...S...S...",
        ".....S...S...S..",
        "....S...S...S...",
        ".....S...S...S..",
        "................",
        "................",
        "KKKKKKKKKKKKKKKK",
        "KFFFyFFFFFFyFFFK",
        "KHHHHHHHHHHHHHHK",
        ".KHHHHHHHHHHHhK.",
        ".KHHHHHHHHHHHhK.",
        "..KHHHHHHHHHhK..",
        "...KhHHHHHHhK...",
        "....KKKKKKKK....",
        "................",
    ),
    "Pasta y arroz" to listOf(
        "................",
        "................",
        ".......KKK......",
        ".....KKYyYKK....",
        "....KYyRRYyYK...",
        "...KYyRrRRYyYK..",
        "...KyYRRRYyYyK..",
        "..KYyYyYyYyYyYK.",
        ".KKKKKKKKKKKKKKK",
        "KSSSSSSSSSSSSSSK",
        "KHHHHHHHHHHHHHHK",
        ".KhHHHHHHHHHHhK.",
        "..KKKKKKKKKKKK..",
        "................",
        "................",
        "................",
    ),
    "Carnes" to listOf(
        "................",
        "....KKKK........",
        "...KcBBBKK......",
        "..KcBBBBBBK.....",
        ".KcBBBBBBBbK....",
        ".KBBBBBBBBbK....",
        ".KBBBBBBBbbK....",
        ".KBBBBBBbbK.....",
        "..KbBBbbbK......",
        "...KKbbKK.......",
        ".....KCCK.......",
        "......KCCKK.....",
        ".......KCCCK....",
        "......KCCKCK....",
        ".......KKKK.....",
        "................",
    ),
    "Pescados y marisco" to listOf(
        "................",
        "................",
        "................",
        ".....KKKKKK.....",
        "...KKAAAAAAKK.KK",
        "..KAAAAAAaAAAKAK",
        ".KANAAAAAaAAAAAK",
        ".KAEAAAAAaAAAAK.",
        ".KAAAAAAAaAAAAAK",
        "..KaAAAAAaAAAKAK",
        "...KKaaaaaaKK.KK",
        ".....KKKKKK.....",
        "................",
        "................",
        "................",
        "................",
    ),
    "Verduras y legumbres" to listOf(
        "..........K.K...",
        ".........KLKLK..",
        "..........KLLK..",
        ".........KLlK...",
        "........KFFK....",
        ".......KFFFK....",
        "......KFyFFK....",
        ".....KFFFFK.....",
        "....KFFFyK......",
        "....KFFFFK......",
        "...KFyFFK.......",
        "...KFFFK........",
        "..KFFFK.........",
        "..KFFK..........",
        "..KKK...........",
        "................",
    ),
    "Huevos" to listOf(
        "................",
        "................",
        "....KKKKK.......",
        "...KHHHHHKK.....",
        "..KHHHHHHHHK....",
        ".KHHHHKKKHHHK...",
        ".KHHHKYYyKHHHK..",
        ".KHHHKYNyKHHHK..",
        ".KHHHKyyyKHHHK..",
        "..KHHHKKKHHHHK..",
        "..KHHHHHHHHHhK..",
        "...KhHHHHHHhK...",
        "....KKhhhhKK....",
        "......KKKK......",
        "................",
        "................",
    ),
    "Masas y panes" to listOf(
        "................",
        "................",
        "................",
        "....KKKKKKKK....",
        "..KKcccccccCKK..",
        ".KccKcccKcccCCK.",
        ".KcccKcccKcccCK.",
        "KcccccKcccKcccCK",
        "KcccccccccccccCK",
        "KbcccccccccccccK",
        "KbbcccccccccccbK",
        ".KbbbbbbbbbbbbK.",
        "..KKKKKKKKKKKK..",
        "................",
        "................",
        "................",
    ),
    "Postres" to listOf(
        "................",
        "..........KK....",
        ".........KRRK...",
        "........KRrRRK..",
        ".......KKRRRKK..",
        "......KHHKKKHHK.",
        ".....KHHHHHHHHK.",
        "....KMMMMMMMMMK.",
        "...KCCCCCCCCCCK.",
        "..KCCCCCCCCCCCK.",
        "..KMMMMMMMMMMMK.",
        "..KCCCCCCCCCCCK.",
        "..KcccccccccccK.",
        "..KKKKKKKKKKKKK.",
        "................",
        "................",
    ),
    "Bebidas" to listOf(
        "..........KK....",
        ".........KRK....",
        "........KRK.....",
        "....KKKKRKKK....",
        "....KAAARAAK....",
        "....KANARAAK....",
        "....KAAARAAK....",
        "....KMMMRMMK....",
        "....KMMMMMMK....",
        ".....KMMMMK.....",
        ".....KMMMMK.....",
        ".....KMMMMK.....",
        ".....KMMMMK.....",
        ".....KKKKKK.....",
        "................",
        "................",
    ),
    "Salsas" to listOf(
        "................",
        ".....KKKKKK.....",
        ".....KRRRRK.....",
        ".....KRrRRK.....",
        "....KKKKKKKK....",
        "....KHHHHHHK....",
        "...KHRRRRRRHK...",
        "...KHRRrRRRHK...",
        "...KHRCCCCRHK...",
        "...KHRCRRCRHK...",
        "...KHRCCCCRHK...",
        "...KHRRRRRRHK...",
        "...KhRRRRRRhK...",
        "....KKKKKKKK....",
        "................",
        "................",
    ),
)
