package com.hercio.app

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Qué tasa de refresco quiere el usuario en cada app.
 *
 * Una tasa es un número de hercios (60, 120…). [SISTEMA] (0) significa «no tocar»: la pantalla
 * hace lo que diga el ajuste normal del móvil.
 */
object Ajustes {
    const val SISTEMA = 0

    private const val PREFS = "ajustes"
    private const val DEFECTO = "defecto"
    private const val MANTENER = "mantener_activo"
    private const val PAUSADO = "pausado"
    private const val PREFIJO_APP = "app:"

    private val _version = MutableStateFlow(0)

    /** Cambia cada vez que se guarda algo, para que la pantalla se redibuje. */
    val version: StateFlow<Int> = _version

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun cambiado(c: Context) {
        _version.value++
        ServicioRefresco.instancia?.reaplicar()
    }

    /** Tasa para las apps que no tienen una propia. */
    fun porDefecto(c: Context): Int = prefs(c).getInt(DEFECTO, SISTEMA)

    fun ponerPorDefecto(c: Context, hz: Int) {
        prefs(c).edit().putInt(DEFECTO, hz).apply()
        cambiado(c)
    }

    /** Tasa asignada a cada app (paquete → hercios). */
    fun reglas(c: Context): Map<String, Int> =
        prefs(c).all.mapNotNull { (clave, valor) ->
            if (clave.startsWith(PREFIJO_APP) && valor is Int) clave.removePrefix(PREFIJO_APP) to valor else null
        }.toMap()

    /** null = quitar la regla (la app usa la tasa por defecto). */
    fun ponerRegla(c: Context, paquete: String, hz: Int?) {
        val editor = prefs(c).edit()
        if (hz == null) editor.remove(PREFIJO_APP + paquete) else editor.putInt(PREFIJO_APP + paquete, hz)
        editor.apply()
        cambiado(c)
    }

    fun tasaPara(c: Context, paquete: String?): Int {
        if (pausado(c)) return SISTEMA
        if (paquete != null) {
            val propia = prefs(c).getInt(PREFIJO_APP + paquete, -1)
            if (propia >= 0) return propia
        }
        return porDefecto(c)
    }

    /** Notificación fija para que HyperOS no cierre el servicio. */
    fun mantenerActivo(c: Context) = prefs(c).getBoolean(MANTENER, true)

    fun ponerMantenerActivo(c: Context, valor: Boolean) {
        prefs(c).edit().putBoolean(MANTENER, valor).apply()
        cambiado(c)
    }

    /** Pausa temporal: deja la pantalla como diga el sistema sin borrar las reglas. */
    fun pausado(c: Context) = prefs(c).getBoolean(PAUSADO, false)

    fun ponerPausado(c: Context, valor: Boolean) {
        prefs(c).edit().putBoolean(PAUSADO, valor).apply()
        cambiado(c)
    }
}
