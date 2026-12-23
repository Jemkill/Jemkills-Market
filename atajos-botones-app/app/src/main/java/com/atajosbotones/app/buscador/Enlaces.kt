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

    /** La vibración de Catapult (`fuerte`: al mantener pulsado). Sin ella, la del sistema. */
    @Volatile
    var golpe: ((android.view.View, Boolean) -> Unit)? = null

    fun vibrar(v: android.view.View, fuerte: Boolean) {
        golpe?.invoke(v, fuerte) ?: v.performHapticFeedback(
            if (fuerte) android.view.HapticFeedbackConstants.LONG_PRESS else android.view.HapticFeedbackConstants.VIRTUAL_KEY,
        )
    }

    /** Si Shizuku está listo para ejecutar órdenes (lo rellena Catapult). */
    @Volatile
    var shizukuListo: (() -> Boolean)? = null

    /** Ejecuta una orden como usuario shell con Shizuku y devuelve la salida, o null si no se puede. */
    @Volatile
    var shell: ((String) -> String?)? = null

    fun conShizuku(): Boolean = try {
        shell != null && shizukuListo?.invoke() == true
    } catch (_: Throwable) {
        false
    }

    /** Bloquea: llamar fuera del hilo principal. */
    fun ejecutar(orden: String): String? = if (conShizuku()) shell?.invoke(orden) else null

    /** Pone [s] entre comillas simples para la shell. */
    fun comillas(s: String) = "'" + s.replace("'", "'\\''") + "'"

    /**
     * Algo que se ejecuta desde el Buscador escribiendo su nombre: una función («linterna», «wifi»…), una rutina o
     * un atajo. [claves] son otras palabras con las que se encuentra (sin tildes, en minúsculas).
     */
    class Comando(
        val titulo: String,
        val subtitulo: String,
        val claves: String,
        val icono: android.graphics.drawable.Drawable?,
        val ejecutar: () -> Unit,
    )

    /** Los comandos que ofrece la app (lo rellena Catapult). Bloquea: se llama fuera del hilo principal. */
    @Volatile
    var comandos: ((Context) -> List<Comando>)? = null

    /** Nombre de la app que lleva el buscador (para los textos de ayuda). */
    fun nombreApp(c: Context): String = try {
        c.applicationInfo.loadLabel(c.packageManager).toString()
    } catch (_: Exception) {
        "la app"
    }
}
