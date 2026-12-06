package com.atajosbotones.app.auriculares

import android.content.Context
import androidx.core.content.edit

/** Opciones del apartado Auriculares (SharedPreferences: se leen al instante desde los receptores). */
data class AjustesAuriculares(
    val ecualizador: Boolean = false,
    val ganancias: List<Float> = Ecualizador.PLANO,
    val preajuste: String = "Plano",
)

object PrefsAuriculares {
    private const val ARCHIVO = "auriculares"

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    fun leer(c: Context): AjustesAuriculares {
        val p = p(c)
        val g = p.getString("ganancias", null)?.split(';')?.mapNotNull { it.toFloatOrNull() }
        return AjustesAuriculares(
            ecualizador = p.getBoolean("ecualizador", false),
            ganancias = g?.takeIf { it.size == Ecualizador.FRECUENCIAS.size } ?: Ecualizador.PLANO,
            preajuste = p.getString("preajuste", "Plano") ?: "Plano",
        )
    }

    fun guardar(c: Context, a: AjustesAuriculares) = p(c).edit {
        putBoolean("ecualizador", a.ecualizador)
        putString("ganancias", a.ganancias.joinToString(";"))
        putString("preajuste", a.preajuste)
    }

    /** Quita las opciones de la batería, el widget y la pausa (ya no existen). */
    fun limpiarAntiguas(c: Context) = p(c).edit {
        listOf("activo", "notificacion_fija", "aviso_estuche", "pausa_oreja", "aviso_bateria", "paleta_widget", "ultimo")
            .forEach { remove(it) }
    }
}
