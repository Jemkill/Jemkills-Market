package com.atajosbotones.app.escudo

import android.content.Context
import android.content.SharedPreferences

/** Ajustes guardados de la app. Todo vive en un único archivo de SharedPreferences. */
object Prefs {
    /** El usuario quiere el escudo encendido (se usa al reiniciar el móvil o si el sistema mata el servicio). */
    const val ACTIVADO = "activado"
    const val DNS_SALIDA = "dns_salida"
    const val BLOQUEAR_DOH = "bloquear_doh"
    const val LISTAS_ACTIVAS = "listas_activas"
    const val LISTAS_PROPIAS = "listas_propias"
    const val PERMITIDOS = "permitidos"
    const val BLOQUEADOS = "bloqueados"
    const val APPS_EXCLUIDAS = "apps_excluidas"
    const val ULTIMA_ACTUALIZACION = "ultima_actualizacion"
    const val DOMINIOS_EN_LISTAS = "dominios_en_listas"
    const val ERROR_LISTAS = "error_listas"
    const val TOTAL_BLOQUEADAS = "total_bloqueadas"
    const val TOTAL_CONSULTAS = "total_consultas"

    fun p(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("escudo", Context.MODE_PRIVATE)

    fun b(c: Context, k: String, def: Boolean = false) = p(c).getBoolean(k, def)
    fun setB(c: Context, k: String, v: Boolean) = p(c).edit().putBoolean(k, v).apply()

    fun s(c: Context, k: String, def: String = ""): String = p(c).getString(k, def) ?: def
    fun setS(c: Context, k: String, v: String) = p(c).edit().putString(k, v).apply()

    fun l(c: Context, k: String): Long = p(c).getLong(k, 0L)
    fun setL(c: Context, k: String, v: Long) = p(c).edit().putLong(k, v).apply()

    /** Conjunto de textos. Se devuelve una copia: el que da Android no se puede modificar. */
    fun set(c: Context, k: String): MutableSet<String> = HashSet(p(c).getStringSet(k, emptySet()) ?: emptySet())
    fun setSet(c: Context, k: String, v: Set<String>) = p(c).edit().putStringSet(k, HashSet(v)).apply()

    fun bloquearDoh(c: Context) = b(c, BLOQUEAR_DOH, true)
}
