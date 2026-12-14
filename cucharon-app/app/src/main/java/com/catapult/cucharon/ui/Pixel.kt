package com.catapult.cucharon.ui

import android.graphics.Bitmap
import android.graphics.Paint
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

/** Icono de una categoría: su dibujo pixel art o, si no tiene, su emoji dibujado en pixel art. */
@Composable
fun IconoCategoria(nombre: String, tamano: Dp = 20.dp) {
    val c = Categorias.buscar(nombre)
    IconoPixel(c?.icono.orEmpty(), c?.emoji ?: Categorias.EMOJI_POR_DEFECTO, tamano)
}

/** El dibujo [icono] de `ICONOS` o, si no existe, el [emoji] pixelado. */
@Composable
fun IconoPixel(icono: String, emoji: String, tamano: Dp = 20.dp) {
    val sprite = ICONOS[icono]
    if (sprite != null) PixelArt(sprite, Modifier.size(tamano))
    else EmojiPixel(emoji, Modifier.size(tamano))
}

/** Icono y nombre de una categoría en una fila. */
@Composable
fun EtiquetaCategoria(nombre: String, style: TextStyle = LocalTextStyle.current, tamano: Dp = 22.dp, sufijo: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconoCategoria(nombre, tamano)
        Text(nombre + sufijo, style = style)
    }
}

/**
 * Un emoji dibujado a 16×16 píxeles con borde oscuro, para que las categorías sin dibujo propio vayan a
 * juego con los demás iconos.
 */
@Composable
fun EmojiPixel(emoji: String, modifier: Modifier = Modifier) {
    val pixeles = remember(emoji) { pixelarEmoji(emoji.ifBlank { Categorias.EMOJI_POR_DEFECTO }) }
    Canvas(modifier) {
        val lado = minOf(size.width, size.height) / LADO_EMOJI
        val x0 = (size.width - lado * LADO_EMOJI) / 2
        val y0 = (size.height - lado * LADO_EMOJI) / 2
        for (y in 0 until LADO_EMOJI) for (x in 0 until LADO_EMOJI) {
            val color = pixeles[y * LADO_EMOJI + x] ?: continue
            drawRect(color, Offset(x0 + x * lado, y0 + y * lado), Size(lado + 0.6f, lado + 0.6f))
        }
    }
}

private const val LADO_EMOJI = 16
private val emojisPixelados = HashMap<String, Array<Color?>>()

/** Pinta el emoji grande, lo recorta, lo reduce a 14×14 (con 1 px de margen) y le pone el borde. */
private fun pixelarEmoji(emoji: String): Array<Color?> = emojisPixelados.getOrPut(emoji) {
    val grande = 96
    val bmp = Bitmap.createBitmap(grande, grande, Bitmap.Config.ARGB_8888)
    val lienzo = android.graphics.Canvas(bmp)
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 80f; textAlign = Paint.Align.CENTER }
    val fm = pincel.fontMetrics
    lienzo.drawText(emoji, grande / 2f, grande / 2f - (fm.ascent + fm.descent) / 2, pincel)
    // Recorte cuadrado alrededor de lo pintado.
    var minX = grande; var minY = grande; var maxX = -1; var maxY = -1
    for (y in 0 until grande) for (x in 0 until grande) {
        if (Color(bmp.getPixel(x, y)).alpha > 0.05f) {
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
        }
    }
    val res = arrayOfNulls<Color>(LADO_EMOJI * LADO_EMOJI)
    if (maxX < 0) return@getOrPut res
    val lado = maxOf(maxX - minX, maxY - minY) + 1
    val cx = (minX + maxX) / 2 - lado / 2
    val cy = (minY + maxY) / 2 - lado / 2
    val cuadrado = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(cuadrado).drawBitmap(bmp, -cx.toFloat(), -cy.toFloat(), null)
    val util = LADO_EMOJI - 2
    val chico = Bitmap.createScaledBitmap(cuadrado, util, util, true)
    for (y in 0 until util) for (x in 0 until util) {
        val c = Color(chico.getPixel(x, y))
        if (c.alpha >= 0.45f) res[(y + 1) * LADO_EMOJI + (x + 1)] = c.copy(alpha = 1f)
    }
    // Borde: cada hueco que toca un píxel pintado se vuelve oscuro, como en los dibujos hechos a mano.
    val borde = PALETA_PIXEL.getValue('K')
    val lleno = res.map { it != null }
    for (y in 0 until LADO_EMOJI) for (x in 0 until LADO_EMOJI) {
        if (lleno[y * LADO_EMOJI + x]) continue
        val toca = listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { (a, b) ->
            a in 0 until LADO_EMOJI && b in 0 until LADO_EMOJI && lleno[b * LADO_EMOJI + a]
        }
        if (toca) res[y * LADO_EMOJI + x] = borde
    }
    bmp.recycle(); cuadrado.recycle(); chico.recycle()
    res
}

/** Dibujos pixel art de 16×16 para las categorías, en el orden en que se ofrecen al elegir. */
internal val ICONOS: Map<String, List<String>> = linkedMapOf(
    "cafe" to listOf(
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
    "tapa" to listOf(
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
    "ensalada" to listOf(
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
    "sopa" to listOf(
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
    "pasta" to listOf(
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
    "carne" to listOf(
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
    "pescado" to listOf(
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
    "verdura" to listOf(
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
    "huevo" to listOf(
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
    "pan" to listOf(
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
    "tarta" to listOf(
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
    "bebida" to listOf(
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
    "salsa" to listOf(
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
    "pizza" to listOf(
        "................",
        ".KKKKKKKKKKKKKK.",
        "KbbbbbbbbbbbbbbK",
        "KcYYYYYYYYYYYYcK",
        ".KYYRRYYYYYRRYK.",
        ".KYRRRYYYYRRRYK.",
        "..KYRYYYYYYRYK..",
        "..KYYYYRRYYYYK..",
        "...KYYRRRRYYK...",
        "...KYYYRRYYYK...",
        "....KYYYYYYK....",
        ".....KYYYYK.....",
        ".....KYYYYK.....",
        "......KYYK......",
        ".......KK.......",
        "................",
    ),
    "hamburguesa" to listOf(
        "................",
        "................",
        "....KKKKKKKK....",
        "..KKcCcccCccKK..",
        ".KccccCcccccCcK.",
        ".KcCcccccCccccK.",
        "KKKKKKKKKKKKKKKK",
        "KLLlLLLlLLLLlLLK",
        "KRRRRRRRRRRRRRRK",
        "KbbbbbbbbbbbbbbK",
        "KYYYYYYYYYYYYYYK",
        ".KccccccccccccK.",
        ".KccccccccccccK.",
        "..KKKKKKKKKKKK..",
        "................",
        "................",
    ),
    "galleta" to listOf(
        "................",
        ".....KKKKKK.....",
        "...KKccccccKK...",
        "..KccCCCcccccK..",
        ".KcccbccccccccK.",
        ".KccccccccbcccK.",
        "KcccbccccccccccK",
        "KccccccccccccccK",
        "KccbccccbccccccK",
        "KcccccccccccbccK",
        ".KccccccccccccK.",
        ".KccccbcccccccK.",
        "..KcccccccbccK..",
        "...KKccccccKK...",
        ".....KKKKKK.....",
        "................",
    ),
    "helado" to listOf(
        "......KKKK......",
        "....KKMMMMKK....",
        "...KMMHMMMMMK...",
        "...KMHMMMMMMK...",
        "..KMMMMMMMMMMK..",
        "..KMMMMMMMMMMK..",
        "..KKKMMKKMKKKK..",
        "...KcbcbcbcbK...",
        "...KbcbcbcbcK...",
        "....KcbcbcbK....",
        "....KbcbcbcK....",
        ".....KcbcbK.....",
        ".....KbcbcK.....",
        "......KcbK......",
        "......KbcK......",
        ".......KK.......",
    ),
    "olla" to listOf(
        "................",
        "......KKKK......",
        ".....KggggK.....",
        "...KKKKKKKKKK...",
        "..KggggggggggK..",
        ".KKKKKKKKKKKKKK.",
        "KKGgGGGGGGGGGGKK",
        "K.KGGGGGGGGGGK.K",
        ".KKGGGGGGGGGGKK.",
        "..KGGGGGGGGGGK..",
        "..KGGGGGGGGGGK..",
        "..KdGGGGGGGGdK..",
        "...KKKKKKKKKK...",
        "....F..F..F.....",
        "...FYF.FYF.FY...",
        "................",
    ),
    "sarten" to listOf(
        "................",
        "................",
        "...KKKKKK.......",
        "..KggggggK......",
        ".KgGGGGGGgK.....",
        "KgGGHHHGGGgK....",
        "KgGHHYYHGGgKKKKK",
        "KgGHHYYHHGgbbbbK",
        "KgGGHHHHGGgKKKKK",
        "KgGGGGGGGGgK....",
        ".KgGGGGGGgK.....",
        "..KggggggK......",
        "...KKKKKK.......",
        "................",
        "................",
        "................",
    ),
    "hoja" to listOf(
        "................",
        "...........KKK..",
        ".........KKLLK..",
        ".......KKLLLLK..",
        ".....KKLLLLlLK..",
        "....KLLLLLlLLK..",
        "...KLLLLLlLLLK..",
        "...KLLLLlLLLK...",
        "..KLLLLlLLLLK...",
        "..KLLLlLLLLK....",
        "..KLLlLLLKK.....",
        "..KLlLLKK.......",
        "..KlKKK.........",
        ".Kl.............",
        "Kl..............",
        "................",
    ),
    "picante" to listOf(
        "................",
        "..........K.....",
        ".........KlK....",
        "........KLLLK...",
        ".......KRRRRK...",
        "......KRrRRRK...",
        ".....KRrRRRK....",
        "....KRrRRRK.....",
        "...KRrRRRK......",
        "..KRRRRRK.......",
        "..KRRRRK........",
        ".KRRRK..........",
        ".KRRK...........",
        ".KKK............",
        "................",
        "................",
    ),
    "cumple" to listOf(
        ".......Y........",
        "......YFY.......",
        ".......K........",
        "......KHK.......",
        "......KMK.......",
        "..KKKKKHKKKKKK..",
        "..KHHHHHHHHHHK..",
        "..KMHMMHMMHMMK..",
        "..KMMMMMMMMMMK..",
        "..KMMMMMMMMMMK..",
        ".KKKKKKKKKKKKKK.",
        ".KCCCCCCCCCCCCK.",
        ".KCCCCCCCCCCCCK.",
        ".KccccccccccccK.",
        "KKKKKKKKKKKKKKKK",
        "KhhhhhhhhhhhhhhK",
    ),
    "taper" to listOf(
        "................",
        "................",
        "..KKKKKKKKKKKK..",
        ".KaaAaaaaaaAaaK.",
        ".KKKKKKKKKKKKKK.",
        ".KSSSSSSSSSSSSK.",
        ".KSLLRRYYLLRRSK.",
        ".KSLRRYYYLLRSSK.",
        ".KSSLLLLRRYYSSK.",
        ".KSSSSSSSSSSSSK.",
        ".KhSSSSSSSSSShK.",
        "..KKKKKKKKKKKK..",
        "................",
        "................",
        "................",
        "................",
    ),
)
