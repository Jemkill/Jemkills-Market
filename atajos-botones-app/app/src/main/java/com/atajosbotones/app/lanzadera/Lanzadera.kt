package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.Haptica
import com.atajosbotones.app.logica.golpe
import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import com.atajosbotones.app.buscador.EnlacesBuscador

/**
 * La pantalla de inicio (antes la app Lanzadera) dentro de Catapult. [AtajosApp] la arranca al abrirse la
 * app: así hay un solo proceso para todo (launcher, servicio de accesibilidad, Shh…), que en un móvil de
 * 4 GB es memoria que se ahorra.
 */
object Lanzadera {
    fun iniciar(app: Application) {
        // «Añadir a la pantalla de inicio» del Buscador va directo a esta pantalla de inicio.
        EnlacesBuscador.anadirAInicio = { c, cn ->
            if (Escritorio.anadir(c, Elemento.App(cn)) >= 0) {
                Ajustes.cambios++
                Apps.avisar()
            }
        }
        // Lo que el Buscador hace con Shizuku (buscar en todo el móvil, espacio, extraer APK…).
        EnlacesBuscador.shizukuListo = { Consola.estado(app) == Consola.Estado.LISTO }
        EnlacesBuscador.golpe = { v, fuerte ->
            v.golpe(if (fuerte) Haptica.Golpe.MEDIO else Haptica.Golpe.LIGERO)
        }
        EnlacesBuscador.shell = { orden ->
            try {
                Consola.ejecutar(orden)
            } catch (_: Throwable) {
                null
            }
        }
        Escritorio.prepararPrimeraVez(app)
        Iconos.iniciar(app)
        Apps.iniciar(app)

        // Si la app se cierra por un error con el panel del sistema bloqueado, se desbloquea antes.
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            Bloqueo.alFallar()
            anterior?.uncaughtException(hilo, error)
        }
        // En cuanto Shizuku conecta: fuera un bloqueo que se quedara puesto (proceso cerrado de golpe) y a
        // revisar permisos. El vigilante se programa cada vez (no duplica: la alarma es la misma).
        Consola.alConectar {
            // Recién conectado: si se está viendo la pantalla de inicio, se pone ahora el bloqueo (al volver a
            // ella Shizuku aún no estaba listo); si no, se quita por si quedó puesto de antes.
            if (Bloqueo.enInicio) Bloqueo.reponer(app) else Bloqueo.quitar(app, forzar = true)
            Guardian.revisar(app)
        }
        Guardian.programar(app)
    }

    fun recortar(level: Int) {
        // Los iconos de la pantalla de inicio se quedan (sin ellos tardaría en volver); lo demás se suelta.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) PaqueteIconos.soltarOtros()
    }
}

/**
 * Recibe «Añadir a la pantalla de inicio» de otras apps (Chrome, Iconos de Catapult, WhatsApp…) y lo
 * pone en el primer hueco libre. No enseña nada: acepta y se cierra.
 */
class FijarActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val peticion = Apps.la(this).getPinItemRequest(intent)
            if (peticion != null && peticion.isValid && peticion.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                val si = peticion.shortcutInfo
                if (si != null && peticion.accept()) {
                    val e = Elemento.Atajo(si.`package`, si.id)
                    val pagina = Escritorio.anadir(this, e)
                    if (pagina >= 0) {
                        Ajustes.cambios++
                        Apps.avisar()
                        val donde = if (pagina > 0) " (página ${pagina + 1})" else ""
                        Toast.makeText(this, "Añadido a la pantalla de inicio$donde", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Ya está en la pantalla de inicio", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (_: Exception) {
        }
        finish()
    }
}
