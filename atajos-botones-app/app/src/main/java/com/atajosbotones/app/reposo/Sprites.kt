package com.atajosbotones.app.reposo

import android.graphics.Canvas
import android.graphics.Paint

/**
 * Personajes pixel art originales de la pantalla de reposo. Cada uno son dos fotogramas de texto: cada
 * letra es un color de [colores] y el punto es transparente. Se dibujan con rectángulos, así que se ven
 * nítidos a cualquier tamaño.
 */
class Sprite(
    val fotogramas: List<List<String>>,
    val colores: Map<Char, Int>,
    /** Píxeles por segundo, en unidades de píxel del dibujo. */
    val velocidad: Float,
    /** Si da saltitos (el slime) en vez de andar. */
    val bota: Boolean = false,
) {
    val ancho = fotogramas[0].maxOf { it.length }
    val alto = fotogramas[0].size

    /** Dibuja el fotograma [f] con su esquina en (x, y), cada píxel de [lado], mirando a la izquierda si [espejo]. */
    fun dibujar(c: Canvas, p: Paint, f: Int, x: Float, y: Float, lado: Float, espejo: Boolean, tinte: (Int) -> Int) {
        val filas = fotogramas[f % fotogramas.size]
        filas.forEachIndexed { fila, linea ->
            linea.forEachIndexed { col, ch ->
                val color = colores[ch] ?: return@forEachIndexed
                p.color = tinte(color)
                val cx = if (espejo) ancho - 1 - col else col
                c.drawRect(x + cx * lado, y + fila * lado, x + (cx + 1) * lado, y + (fila + 1) * lado, p)
            }
        }
    }

    companion object {
        private const val NEGRO = 0xFF111111.toInt()
        private const val BLANCO = 0xFFFFFFFF.toInt()

        val GATO = Sprite(
            listOf(
                listOf(
                    "..N.....N.....",
                    ".NON...NON....",
                    ".OOOOOOOOO....",
                    ".OBKOOOBKO....",
                    ".OOOOROOOO...O",
                    "..OOOOOOO...O.",
                    "..OOOOOOOOOO..",
                    "..OOOOOOOOOO..",
                    "..OO.OO..OO.O.",
                    "..N..N...N..N.",
                ),
                listOf(
                    "..N.....N.....",
                    ".NON...NON....",
                    ".OOOOOOOOO..O.",
                    ".OBKOOOBKO...O",
                    ".OOOOROOOO...O",
                    "..OOOOOOO...O.",
                    "..OOOOOOOOOO..",
                    "..OOOOOOOOOO..",
                    "...OO.OO.OO.O.",
                    "...N..N...N.N.",
                ),
            ),
            mapOf('O' to 0xFFF5A33A.toInt(), 'N' to 0xFFB8641E.toInt(), 'B' to BLANCO, 'K' to NEGRO, 'R' to 0xFFF48FB1.toInt()),
            velocidad = 6f,
        )

        val FANTASMA = Sprite(
            listOf(
                listOf(
                    "...WWWWW...",
                    "..WWWWWWW..",
                    ".WWWWWWWWW.",
                    ".WWKKWKKWW.",
                    ".WWKKWKKWW.",
                    ".WWWWWWWWW.",
                    ".WWWRRRWWW.",
                    ".WWWWWWWWW.",
                    ".WWWWWWWWW.",
                    ".W.WW.WW.W.",
                ),
                listOf(
                    "...WWWWW...",
                    "..WWWWWWW..",
                    ".WWWWWWWWW.",
                    ".WWKKWKKWW.",
                    ".WWKKWKKWW.",
                    ".WWWWWWWWW.",
                    ".WWWWRWWWW.",
                    ".WWWWWWWWW.",
                    ".WWWWWWWWW.",
                    "..WW.WW.WW.",
                ),
            ),
            mapOf('W' to 0xFFE8EAF6.toInt(), 'K' to 0xFF1A237E.toInt(), 'R' to 0xFFF48FB1.toInt()),
            velocidad = 4f,
        )

        val SLIME = Sprite(
            listOf(
                listOf(
                    "...........",
                    "....GGG....",
                    "..GGGGGGG..",
                    ".GGLGGGGGG.",
                    ".GLGKGGKGG.",
                    "GGGGKGGKGGG",
                    "GGGGGGGGGGG",
                    "GGGGDDDGGGG",
                    ".GGGGGGGGG.",
                ),
                listOf(
                    "...........",
                    "...........",
                    "...........",
                    "...GGGGG...",
                    ".GGLGGGGGG.",
                    "GGLGKGGKGGG",
                    "GGGGKGGKGGG",
                    "GGGGGDGGGGG",
                    "GGGGGGGGGGG",
                ),
            ),
            mapOf('G' to 0xFF66BB6A.toInt(), 'L' to 0xFFC8E6C9.toInt(), 'K' to NEGRO, 'D' to 0xFF2E7D32.toInt()),
            velocidad = 3f,
            bota = true,
        )

        val PAJARO = Sprite(
            listOf(
                listOf(
                    "....BBBB....",
                    "...BBBBBB...",
                    "..BBBKBBBY..",
                    "..BBBBBBBYY.",
                    "LLLBBBBBB...",
                    ".LLLBBBBB...",
                    "..CCCCCC....",
                    "...CCCC.....",
                    "....Y.Y.....",
                ),
                listOf(
                    "....BBBB....",
                    "...BBBBBB...",
                    "..BBBKBBBY..",
                    "..BBBBBBBYY.",
                    "...BBBBBB...",
                    "..BBBBBBB...",
                    ".LLCCCCC....",
                    "LLL.CCC.....",
                    "....Y.Y.....",
                ),
            ),
            mapOf('B' to 0xFF42A5F5.toInt(), 'L' to 0xFF1565C0.toInt(), 'C' to 0xFFBBDEFB.toInt(), 'K' to NEGRO, 'Y' to 0xFFFFB300.toInt()),
            velocidad = 9f,
        )

        val LLAMITA = Sprite(
            listOf(
                listOf(
                    ".....R....",
                    "....RR....",
                    "...RORR...",
                    "..RROORR..",
                    ".RROYYORR.",
                    ".ROYYYYOR.",
                    "ROYKYYKYOR",
                    "ROYYYYYYOR",
                    ".ROYYYYOR.",
                    "..RROORR..",
                ),
                listOf(
                    "....R.....",
                    "....RR....",
                    "...RROR...",
                    "..RROORR..",
                    ".RROYYORR.",
                    ".ROYYYYOR.",
                    "ROYKYYKYOR",
                    "ROYYYYYYOR",
                    ".ROYYYYOR.",
                    "..RROORR..",
                ),
            ),
            mapOf('R' to 0xFFE53935.toInt(), 'O' to 0xFFFB8C00.toInt(), 'Y' to 0xFFFFEB3B.toInt(), 'K' to NEGRO),
            velocidad = 5f,
        )

        fun de(m: Mascota): List<Sprite> = when (m) {
            Mascota.NINGUNA -> emptyList()
            Mascota.GATO -> listOf(GATO)
            Mascota.FANTASMA -> listOf(FANTASMA)
            Mascota.SLIME -> listOf(SLIME)
            Mascota.PAJARO -> listOf(PAJARO)
            Mascota.LLAMITA -> listOf(LLAMITA)
            Mascota.TODAS -> listOf(GATO, SLIME, FANTASMA, PAJARO, LLAMITA)
        }
    }
}

/** Cifras de 3×5 cuadraditos para el diseño «Píxel». */
object CifrasPixel {
    private val CIFRAS = mapOf(
        '0' to listOf("111", "101", "101", "101", "111"),
        '1' to listOf("010", "110", "010", "010", "111"),
        '2' to listOf("111", "001", "111", "100", "111"),
        '3' to listOf("111", "001", "111", "001", "111"),
        '4' to listOf("101", "101", "111", "001", "001"),
        '5' to listOf("111", "100", "111", "001", "111"),
        '6' to listOf("111", "100", "111", "101", "111"),
        '7' to listOf("111", "001", "001", "001", "001"),
        '8' to listOf("111", "101", "111", "101", "111"),
        '9' to listOf("111", "101", "111", "001", "111"),
        ':' to listOf("0", "1", "0", "1", "0"),
    )

    /** Ancho en cuadraditos de [texto] (una columna de hueco entre caracteres). */
    fun ancho(texto: String) = texto.sumOf { (CIFRAS[it]?.get(0)?.length ?: 3) + 1 } - 1

    fun dibujar(c: Canvas, p: Paint, texto: String, x: Float, y: Float, lado: Float) {
        var cx = x
        texto.forEach { ch ->
            val filas = CIFRAS[ch] ?: return@forEach
            filas.forEachIndexed { f, linea ->
                linea.forEachIndexed { k, b ->
                    if (b == '1') {
                        // Un pelo de separación entre cuadraditos, para que se note que son píxeles.
                        val hueco = lado * 0.08f
                        c.drawRect(cx + k * lado + hueco, y + f * lado + hueco, cx + (k + 1) * lado - hueco, y + (f + 1) * lado - hueco, p)
                    }
                }
            }
            cx += (filas[0].length + 1) * lado
        }
    }
}
