package com.atajosbotones.app.tesela.datos

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import com.atajosbotones.app.tesela.widgets.TipoWidget

/**
 * Lo único editable de cada widget: colores de fondo, texto y acento, y la opacidad del fondo.
 * Los colores se guardan opacos (ARGB con alfa FF); la transparencia va aparte, en [opacidad] (0–100 %).
 */
data class Paleta(
    val fondo: Int,
    val texto: Int,
    val acento: Int,
    val opacidad: Int,
    /** Material You: los colores salen del fondo de pantalla ([MY_AUTO], [MY_CLARO], [MY_OSCURO]); 0 = no. */
    val dinamico: Int = 0,
) {
    fun serializar(): String = "$fondo;$texto;$acento;$opacidad" + if (dinamico != 0) ";$dinamico" else ""

    /**
     * Los colores que hay que pintar: con Material You, los del sistema en este momento (Android 12+; en
     * Android 10 y 11 no hay colores del fondo y se quedan los guardados). La opacidad es siempre la elegida.
     */
    fun resuelta(c: Context): Paleta {
        if (dinamico == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
        val oscuro = when (dinamico) {
            MY_OSCURO -> true
            MY_CLARO -> false
            else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        fun col(id: Int) = opaco(c.getColor(id))
        return if (oscuro) {
            copy(
                fondo = col(android.R.color.system_neutral2_800),
                texto = col(android.R.color.system_neutral1_50),
                acento = col(android.R.color.system_accent1_200),
            )
        } else {
            copy(
                fondo = col(android.R.color.system_accent2_50),
                texto = col(android.R.color.system_neutral1_900),
                acento = col(android.R.color.system_accent1_600),
            )
        }
    }

    /** Texto atenuado (fechas secundarias, días de otro mes…), derivado del color de texto. */
    fun textoSecundario(factor: Float = 0.7f): Int = conAlfa(texto, factor)

    /** Color legible encima del acento (el número de hoy dentro del círculo). */
    fun sobreAcento(): Int = if (ColorUtils.calculateLuminance(acento) > 0.5) NEGRO else BLANCO

    companion object {
        const val BLANCO = -0x1 // 0xFFFFFFFF
        const val NEGRO = -0x1000000 // 0xFF000000

        const val MY_AUTO = 1
        const val MY_CLARO = 2
        const val MY_OSCURO = 3

        fun leer(texto: String?): Paleta? {
            val partes = texto?.split(';') ?: return null
            if (partes.size != 4 && partes.size != 5) return null
            return runCatching {
                Paleta(
                    partes[0].toInt(), partes[1].toInt(), partes[2].toInt(), partes[3].toInt().coerceIn(0, 100),
                    partes.getOrNull(4)?.toInt() ?: 0,
                )
            }.getOrNull()
        }

        // Literales directos (sin c()): así la clase Paleta no depende de la inicialización de
        // PaletaKt (TEMAS_RAPIDOS), que a su vez usa esta constante. Evita un ciclo de <clinit>.
        val ACTIVIDAD = Paleta(NEGRO, BLANCO, 0xFFFF3D85.toInt(), 100)
        val PREDETERMINADA = Paleta(0xFF1C1B1F.toInt(), 0xFFFFFFFF.toInt(), 0xFF8AB4F8.toInt(), 75)
    }
}

data class TemaRapido(val nombre: String, val paleta: Paleta)

/** Paletas listas para usar con un toque. */
val TEMAS_RAPIDOS = listOf(
    // Material You: los colores de aquí solo se ven en Android 10 y 11; en el resto salen del fondo de pantalla.
    TemaRapido("Material You", Paleta(c(0xFF2B2930), c(0xFFF4EFF4), c(0xFFD0BCFF), 100, Paleta.MY_AUTO)),
    TemaRapido("You claro", Paleta(c(0xFFF3EDF7), c(0xFF1C1B1F), c(0xFF6750A4), 100, Paleta.MY_CLARO)),
    TemaRapido("You oscuro", Paleta(c(0xFF2B2930), c(0xFFF4EFF4), c(0xFFD0BCFF), 100, Paleta.MY_OSCURO)),
    TemaRapido("Noche", Paleta(c(0xFF1C1B1F), c(0xFFFFFFFF), c(0xFF8AB4F8), 75)),
    TemaRapido("Día", Paleta(c(0xFFFFFFFF), c(0xFF1C1B1F), c(0xFF1A73E8), 90)),
    TemaRapido("Cristal", Paleta(c(0xFF000000), c(0xFFFFFFFF), c(0xFFFFFFFF), 0)),
    TemaRapido("Ahumado", Paleta(c(0xFF000000), c(0xFFFFFFFF), c(0xFFFFD54F), 35)),
    TemaRapido("Menta", Paleta(c(0xFFE0F2F1), c(0xFF004D40), c(0xFF00897B), 95)),
    TemaRapido("Océano", Paleta(c(0xFF0D47A1), c(0xFFE3F2FD), c(0xFF80DEEA), 85)),
    TemaRapido("Atardecer", Paleta(c(0xFF3E2723), c(0xFFFFF3E0), c(0xFFFF8A65), 85)),
    TemaRapido("Lavanda", Paleta(c(0xFFEDE7F6), c(0xFF311B92), c(0xFF7E57C2), 95)),
    TemaRapido("Bosque", Paleta(c(0xFF1B5E20), c(0xFFF1F8E9), c(0xFFC5E1A5), 85)),
    TemaRapido("Arena", Paleta(c(0xFFFFF8E1), c(0xFF4E342E), c(0xFFFF6F00), 95)),
    TemaRapido("Contraste", Paleta(c(0xFF000000), c(0xFFFFFFFF), c(0xFFFFEB3B), 100)),
)

/** Colores sugeridos en el selector. */
val COLORES_SUGERIDOS: List<Int> = listOf(
    0xFFFFFFFF, 0xFFE0E0E0, 0xFF9E9E9E, 0xFF424242, 0xFF1C1B1F, 0xFF000000,
    0xFFF44336, 0xFFE91E63, 0xFFFF8A65, 0xFFFF9800, 0xFFFFC107, 0xFFFFEB3B,
    0xFF8BC34A, 0xFF4CAF50, 0xFF009688, 0xFF00BCD4, 0xFF8AB4F8, 0xFF2196F3,
    0xFF3F51B5, 0xFF673AB7, 0xFF9C27B0, 0xFF795548, 0xFFFFF8E1, 0xFFE3F2FD,
).map { c(it) }

fun c(argb: Long): Int = argb.toInt()

fun conAlfa(color: Int, factor: Float): Int =
    ColorUtils.setAlphaComponent(color, (255 * factor.coerceIn(0f, 1f)).toInt())

fun opaco(color: Int): Int = ColorUtils.setAlphaComponent(color, 255)

/** Paletas guardadas: una por widget colocado, más la predeterminada para los nuevos. */
object Paletas {
    private const val ARCHIVO = "tesela_paletas"
    private const val CLAVE_PREDETERMINADA = "predeterminada"

    private fun prefs(contexto: Context) = contexto.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    fun predeterminada(contexto: Context): Paleta =
        Paleta.leer(prefs(contexto).getString(CLAVE_PREDETERMINADA, null)) ?: Paleta.PREDETERMINADA

    fun guardarPredeterminada(contexto: Context, paleta: Paleta) =
        prefs(contexto).edit { putString(CLAVE_PREDETERMINADA, paleta.serializar()) }

    /** Paleta del widget; si aún no tiene una propia, la predeterminada. */
    fun de(contexto: Context, widgetId: Int): Paleta =
        propia(contexto, widgetId) ?: predeterminada(contexto)

    /** Los de actividad son negros mientras no se les pongan otros colores; el resto, la predeterminada. */
    fun de(contexto: Context, widgetId: Int, tipo: TipoWidget): Paleta =
        propia(contexto, widgetId) ?: deTipo(contexto, tipo)

    fun deTipo(contexto: Context, tipo: TipoWidget): Paleta =
        if (tipo.usaActividad) Paleta.ACTIVIDAD else predeterminada(contexto)

    fun propia(contexto: Context, widgetId: Int): Paleta? =
        Paleta.leer(prefs(contexto).getString("w_$widgetId", null))

    fun guardar(contexto: Context, widgetId: Int, paleta: Paleta) =
        prefs(contexto).edit { putString("w_$widgetId", paleta.serializar()) }

    fun borrar(contexto: Context, widgetId: Int) = prefs(contexto).edit { remove("w_$widgetId") }
}
