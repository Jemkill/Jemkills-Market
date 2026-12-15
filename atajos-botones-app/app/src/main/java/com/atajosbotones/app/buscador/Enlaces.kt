package com.atajosbotones.app.buscador

import android.content.ComponentName
import android.content.Context

/**
 * Lo que cambia cuando el Buscador va dentro de otra app. Esta carpeta se compila tal cual en
 * Lanzadera (el launcher, `lanzadera-app/`), así que no puede importar nada de Catapult: lo que
 * necesite de fuera pasa por aquí.
 */
object EnlacesBuscador {
    /**
     * true dentro de Lanzadera: el buscador se abre desde la pantalla de inicio, así que no hace falta
     * el gesto ni el servicio de accesibilidad, y los ajustes no los enseñan.
     */
    @Volatile
    var enLauncher = false

    /** Si no es null, «Añadir a la pantalla de inicio» lo hace directamente el launcher. */
    @Volatile
    var anadirAInicio: ((Context, ComponentName) -> Unit)? = null

    /** Nombre de la app que lleva el buscador (para los textos de ayuda). */
    fun nombreApp(c: Context): String = try {
        c.applicationInfo.loadLabel(c.packageManager).toString()
    } catch (_: Exception) {
        "la app"
    }
}
