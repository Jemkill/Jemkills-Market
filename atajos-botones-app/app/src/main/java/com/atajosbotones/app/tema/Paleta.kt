package com.atajosbotones.app.tema

import androidx.core.graphics.ColorUtils

/**
 * Colores de un widget (traído de Tesela): fondo, texto y acento, y la opacidad del fondo.
 * Los colores se guardan opacos; la transparencia va aparte, en [opacidad] (0–100 %).
 */
data class Paleta(
    val fondo: Int,
    val texto: Int,
    val acento: Int,
    val opacidad: Int,
) {
    fun serializar(): String = "$fondo;$texto;$acento;$opacidad"

    fun textoSecundario(factor: Float = 0.7f): Int = conAlfa(texto, factor)

    companion object {
        fun leer(texto: String?): Paleta? {
            val partes = texto?.split(';') ?: return null
            if (partes.size != 4) return null
            return runCatching {
                Paleta(partes[0].toInt(), partes[1].toInt(), partes[2].toInt(), partes[3].toInt().coerceIn(0, 100))
            }.getOrNull()
        }

        // Como el widget de baterías de iOS: gris muy oscuro, texto blanco y anillos verdes.
        val PREDETERMINADA = Paleta(0xFF1C1C1E.toInt(), 0xFFFFFFFF.toInt(), 0xFF30D158.toInt(), 100)
    }
}

data class TemaRapido(val nombre: String, val paleta: Paleta)

/** Paletas listas para usar con un toque. */
val TEMAS_RAPIDOS = listOf(
    TemaRapido("iOS oscuro", Paleta(c(0xFF1C1C1E), c(0xFFFFFFFF), c(0xFF30D158), 100)),
    TemaRapido("iOS claro", Paleta(c(0xFFFFFFFF), c(0xFF1C1C1E), c(0xFF34C759), 100)),
    TemaRapido("Cristal", Paleta(c(0xFF000000), c(0xFFFFFFFF), c(0xFFFFFFFF), 0)),
    TemaRapido("Ahumado", Paleta(c(0xFF000000), c(0xFFFFFFFF), c(0xFF30D158), 40)),
    TemaRapido("Catapult", Paleta(c(0xFF2B1A0B), c(0xFFFFF3E0), c(0xFFF57C00), 95)),
    TemaRapido("Noche", Paleta(c(0xFF1C1B1F), c(0xFFFFFFFF), c(0xFF8AB4F8), 80)),
    TemaRapido("Menta", Paleta(c(0xFFE0F2F1), c(0xFF004D40), c(0xFF00897B), 95)),
    TemaRapido("Océano", Paleta(c(0xFF0D47A1), c(0xFFE3F2FD), c(0xFF80DEEA), 85)),
    TemaRapido("Lavanda", Paleta(c(0xFFEDE7F6), c(0xFF311B92), c(0xFF7E57C2), 95)),
    TemaRapido("Contraste", Paleta(c(0xFF000000), c(0xFFFFFFFF), c(0xFFFFEB3B), 100)),
)

/** Colores sugeridos en el selector. */
val COLORES_SUGERIDOS: List<Int> = listOf(
    0xFFFFFFFF, 0xFFE0E0E0, 0xFF9E9E9E, 0xFF424242, 0xFF1C1C1E, 0xFF000000,
    0xFFF44336, 0xFFE91E63, 0xFFFF8A65, 0xFFF57C00, 0xFFFFC107, 0xFFFFEB3B,
    0xFF8BC34A, 0xFF30D158, 0xFF009688, 0xFF00BCD4, 0xFF8AB4F8, 0xFF2196F3,
    0xFF3F51B5, 0xFF673AB7, 0xFF9C27B0, 0xFF795548, 0xFFFFF8E1, 0xFFE3F2FD,
).map { c(it) }

fun c(argb: Long): Int = argb.toInt()

fun conAlfa(color: Int, factor: Float): Int =
    ColorUtils.setAlphaComponent(color, (255 * factor.coerceIn(0f, 1f)).toInt())

fun opaco(color: Int): Int = ColorUtils.setAlphaComponent(color, 255)
