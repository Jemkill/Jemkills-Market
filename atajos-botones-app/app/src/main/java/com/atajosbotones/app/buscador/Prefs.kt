package com.atajosbotones.app.buscador

import android.content.Context
import android.content.SharedPreferences

/** Preferencias del usuario (pantalla de Ajustes). */
object Prefs {
    const val ARCHIVO = "ajustes"

    // Gesto
    const val ZONA_GESTO = "zona_gesto"
    const val ZONA_POSICION = "zona_posicion" // % del alto de la pantalla
    const val ZONA_ALTO = "zona_alto" // dp
    const val ZONA_ANCHO = "zona_ancho" // % del ancho de la pantalla
    const val ZONA_VISIBLE = "zona_visible"
    const val SUSTITUIR_BUSQUEDA = "sustituir_busqueda"

    // Fuentes de búsqueda
    const val BUSCAR_CONTACTOS = "buscar_contactos"
    const val BUSCAR_DOCUMENTOS = "buscar_documentos"
    const val BUSCAR_AJUSTES = "buscar_ajustes"
    const val BUSCAR_WEB = "buscar_web"
    const val CALCULADORA = "calculadora"

    // Apariencia: 0 automático, 1 claro, 2 oscuro
    const val TEMA = "tema"
    const val DESENFOQUE = "desenfoque"

    const val AVISO_CONFIGURAR_OCULTO = "aviso_configurar_oculto"

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    private val porDefecto = mapOf(
        ZONA_GESTO to true,
        ZONA_VISIBLE to false,
        SUSTITUIR_BUSQUEDA to true,
        BUSCAR_CONTACTOS to true,
        BUSCAR_DOCUMENTOS to true,
        BUSCAR_AJUSTES to true,
        BUSCAR_WEB to true,
        CALCULADORA to true,
        DESENFOQUE to true,
        AVISO_CONFIGURAR_OCULTO to false,
    )

    private val enterosPorDefecto = mapOf(
        ZONA_POSICION to 40,
        ZONA_ALTO to 64,
        ZONA_ANCHO to 60,
        TEMA to 0,
    )

    fun b(c: Context, clave: String): Boolean = sp(c).getBoolean(clave, porDefecto[clave] ?: false)
    fun i(c: Context, clave: String): Int = sp(c).getInt(clave, enterosPorDefecto[clave] ?: 0)
    fun set(c: Context, clave: String, v: Boolean) = sp(c).edit().putBoolean(clave, v).apply()
    fun set(c: Context, clave: String, v: Int) = sp(c).edit().putInt(clave, v).apply()
}
