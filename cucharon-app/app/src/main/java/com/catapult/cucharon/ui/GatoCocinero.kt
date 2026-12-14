package com.catapult.cucharon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.abs

/**
 * Gato cocinero en pixel art (dibujo original, con los colores de la gata del usuario: blanca, mancha
 * atigrada gris oscuro sobre un ojo y una oreja, la otra oreja marrón clara, ojos verdes) removiendo una olla, para mientras se saca la receta.
 * Se dibuja píxel a píxel: 12 fotogramas calculados una vez (cuchara girando, parpadeo, burbujas,
 * vapor y fuego).
 */
@Composable
fun GatoCocinero(modifier: Modifier = Modifier, etapa: String = "", conFrases: Boolean = true) {
    val fotogramas = remember { List(N) { fotograma(it) } }
    var t by remember { mutableIntStateOf(0) }
    var frase by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var i = 0
        while (true) {
            delay(110)
            t = (t + 1) % N
            if (++i % 30 == 0) frase++
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size((ANCHO * 4).dp, (ALTO * 4).dp)) {
            val lado = minOf(size.width / ANCHO, size.height / ALTO).toInt().coerceAtLeast(1).toFloat()
            val x0 = (size.width - lado * ANCHO) / 2
            val y0 = (size.height - lado * ALTO) / 2
            for ((pos, c) in fotogramas[t]) {
                val x = pos % ANCHO
                val y = pos / ANCHO
                drawRect(PALETA_PIXEL.getValue(c), Offset(x0 + x * lado, y0 + y * lado), Size(lado, lado))
            }
        }
        if (conFrases) {
            val (paso, frases) = pasoDe(etapa)
            Text(
                frases[frase % frases.size], style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Paso $paso de ${PASOS.size}" + if (paso < PASOS.size) " · quedan ${PASOS.size - paso}" else "",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val N = 12
private const val ANCHO = 44
private const val ALTO = 42

/** Los pasos de la importación contados como una receta: frases que van cambiando en cada uno. */
private val PASOS = listOf(
    listOf("Encendiendo los fogones…", "Atándose el delantal…", "Lavándose las patitas…"),
    listOf("Leyendo el recetario del autor…", "Buscando la libreta de recetas…", "Mirando qué ha escrito el chef…"),
    listOf("Haciendo la compra…", "Trayendo los ingredientes…", "Eligiendo los tomates más rojos…"),
    listOf("Echando los ingredientes a la olla…", "Picando la cebolla (sin llorar)…"),
    listOf(
        "Cocinando a fuego lento…", "Probando la salsa…", "Removiendo sin parar…", "Apuntando las cantidades…",
        "Quitando las muletillas del creador…", "Afilando los bigotes…",
    ),
    listOf("Emplatando…", "Poniendo la guinda…"),
)

/** En qué paso va según la etapa que enseña el importador (por palabras clave). */
private fun pasoDe(etapa: String): Pair<Int, List<String>> {
    val e = etapa.lowercase()
    val i = when {
        "emplatando" in e -> 5
        "subiendo" in e -> 3
        "descargando" in e || "preparando" in e || "copiando" in e -> 2
        "comentarios" in e || "enlaces" in e || "en la web" in e -> 1
        "viendo" in e || "mirando la imagen" in e || "transcribiendo" in e || "escuchando" in e ||
            "ia está" in e || "texto que sale" in e || "en internet" in e -> 4
        else -> 0
    }
    return (i + 1) to PASOS[i]
}

internal val GORRO = listOf(
    "....KKKK..KKKK....",
    "...KHHHHKKHHHHK...",
    "..KHHHHHHHHHHHhK..",
    "..KHHHHHHHHHHHhK..",
    "..KHHHHHHHHHHhhK..",
    "...KHHHHHHHHhhK...",
    "....KHHHHHHHhK....",
    "....KhhhhhhhhK....",
    "....KKKKKKKKKK....",
)

internal val CABEZA = listOf(
    "..KK............KK..",
    ".KOPK..........KTtK.",
    ".KOOOKKKKKKKKKKTtTK.",
    "KOOWWWWWWWWWTTtTTTTK",
    "KOWWWWWWWWWWTTTtTTTK",
    "KWWWWVVWWWWWTVVTTtTK",
    "KWWWWVEWWWWWWVETTTTK",
    "KWWWWWWWWWWWWWTTtTWK",
    "KWWWWWWWWPPWWWWWWWWK",
    "KwWWWWWWKWWKWWWWWWwK",
    ".KwWWWWWWKKWWWWWWwK.",
    "..KKwWWWWWWWWWWwKK..",
    "....KKKKKKKKKKKK....",
)

private val OJOS_CERRADOS = listOf(
    5 to "KWWWWWWWWWWWTTTTTtTK",
    6 to "KWWWWKKWWWWWWKKTTTTK",
    7 to "KWWWWWWWWWWWWWTTtTWK",
)

private val CUERPO = listOf(
    "...KKWWWWWWWWWWKK...",
    "..KWWWRRRRRRRRWWWK..",
    ".KWWWWWKRRRRKWWTTWK.",
    ".KwWWWWWKRRKWWWTTwK.",
    ".KWWWWWWWKKWWWWWWWK.",
)

private val OLLA = listOf(
    "..KKKKKKKKKKKKKKKKKKKKKK..",
    ".KggggggggggggggggggggggK.",
    "KKKKKKKKKKKKKKKKKKKKKKKKKK",
    "KdKGGgGGGGGGGGGGGGGGGGKdK.",
    "KdKGgGGGGGGGGGGGGGGGGGKdK.",
    ".KKGgGGGGGGGGGGGGGGGGGKK..",
    "..KGGGGGGGGGGGGGGGGGGGK...",
    "..KGGGGGGGGGGGGGGGGGGdK...",
    "..KdGGGGGGGGGGGGGGGGddK...",
    "...KddddddddddddddddK.....",
    "....KKKKKKKKKKKKKKKK......",
)

private val PATITA = listOf(".KKK.", "KWWWK", "KPWPK", ".KKK.")

/** Un fotograma: posición (y·ANCHO + x) → color. Se pinta en orden, lo último encima. */
private fun fotograma(t: Int): Map<Int, Char> {
    val img = LinkedHashMap<Int, Char>()
    fun pon(x: Int, y: Int, c: Char) { if (x in 0 until ANCHO && y in 0 until ALTO) img[y * ANCHO + x] = c }
    fun pegar(sprite: List<String>, x0: Int, y0: Int) =
        sprite.forEachIndexed { y, fila -> fila.forEachIndexed { x, c -> if (c != '.') pon(x0 + x, y0 + y, c) } }
    fun linea(x0: Int, y0: Int, x1: Int, y1: Int, c: Char, grosor: Int = 1) {
        val n = max(max(abs(x1 - x0), abs(y1 - y0)), 1)
        for (i in 0..n) {
            val x = (x0 + (x1 - x0) * i / n.toDouble()).roundToInt()
            val y = (y0 + (y1 - y0) * i / n.toDouble()).roundToInt()
            for (dx in 0 until grosor) pon(x + dx, y, c)
        }
    }
    fun trazo(x0: Int, y0: Int, x1: Int, y1: Int, c: Char, radio: Int) {
        val n = max(max(abs(x1 - x0), abs(y1 - y0)), 1)
        for (i in 0..n) {
            val x = (x0 + (x1 - x0) * i / n.toDouble()).roundToInt()
            val y = (y0 + (y1 - y0) * i / n.toDouble()).roundToInt()
            for (dx in -2..2) for (dy in -2..2) if (dx * dx + dy * dy <= radio * radio) pon(x + dx, y + dy, c)
        }
    }

    val a = 2 * PI * t / N
    val cx = 10
    pegar(CUERPO, cx, 24)
    pegar(CABEZA, cx, 11)
    pegar(GORRO, cx + 1, 3)
    if (t == N - 3) OJOS_CERRADOS.forEach { (fila, texto) -> pegar(listOf(texto), cx, 11 + fila) }

    // Cuchara: la punta remueve en círculo dentro de la olla; el mango asoma por la derecha.
    val px = 20 + (6 * cos(a)).roundToInt()
    val py = 30 + sin(a).roundToInt()
    val topeX = 35 + (1.5 * cos(a)).roundToInt()
    val topeY = 15 + (0.8 * sin(a)).roundToInt()
    linea(px, py, topeX, topeY, 'b', 2)
    linea(px, py, topeX, topeY, 'B', 1)
    // Brazo desde el hombro hasta la patita, que agarra el mango a 2/3.
    val mx = (px + (topeX - px) * 0.62).roundToInt()
    val my = (py + (topeY - py) * 0.62).roundToInt()
    trazo(cx + 17, 26, mx, my, 'K', 2)
    trazo(cx + 17, 26, mx, my, 'W', 1)
    pegar(PATITA, mx - 2, my - 2)

    // Olla y sopa.
    val oy = 29
    pegar(OLLA, 7, oy)
    for (x in 9 until 31) pon(x, oy + 1, if ((x + t) % 5 != 0) 'R' else 'r')
    // Burbujas.
    listOf(12 to 0, 19 to 3, 26 to 6).forEach { (bx, fase) ->
        val k = (t + fase) % 8
        if (k < 3) { pon(bx, oy, 'r'); if (k == 1) pon(bx, oy - 1, 'r') }
    }
    // Vapor que sube ondulando.
    listOf(9 to 0, 30 to 5, 14 to 10).forEachIndexed { i, (sx, fase) ->
        val k = (t * 2 + fase * 3) % 16
        val y = oy - 2 - k
        if (y >= 1 && k < 12) {
            val x = sx + (1.5 * sin((k + i) / 2.5)).roundToInt()
            listOf(0 to 0, 1 to 0, 0 to -1).forEach { (dx, dy) ->
                val pos = (y + dy) * ANCHO + x + dx
                if (pos !in img && x + dx in 0 until ANCHO && y + dy in 0 until ALTO) img[pos] = 'S'
            }
        }
    }
    // Fuego.
    (10 until 30 step 3).forEachIndexed { i, x ->
        pon(x, oy + 11, 'F'); pon(x + 1, oy + 11, 'F')
        pon(x, oy + 12, 'Y'); pon(x + 1, oy + 12, 'F')
        if ((t + i * 2) % 3 == 0) pon(x, oy + 10, 'Y')
    }
    return img
}
