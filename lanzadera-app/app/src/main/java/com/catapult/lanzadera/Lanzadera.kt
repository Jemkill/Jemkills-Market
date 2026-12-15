package com.catapult.lanzadera

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import com.atajosbotones.app.buscador.EnlacesBuscador
import com.atajosbotones.app.buscador.ErroresBuscador
import com.atajosbotones.app.buscador.Prefs

class Lanzadera : Application() {
    override fun onCreate() {
        super.onCreate()
        ErroresBuscador.instalar(this)

        // El Buscador va dentro: sin gesto ni accesibilidad, y «Añadir a la pantalla de inicio» va directo.
        EnlacesBuscador.enLauncher = true
        EnlacesBuscador.anadirAInicio = { c, cn ->
            if (Escritorio.anadir(c, Elemento.App(cn))) {
                Ajustes.cambios++
                Apps.avisar()
            }
        }

        if (!Ajustes.b(this, Ajustes.CONFIGURADO)) {
            // Primera vez: sin desenfoque en el buscador (es lo que más cuesta en un móvil modesto).
            Prefs.set(this, Prefs.DESENFOQUE, false)
            Prefs.set(this, Prefs.AVISO_CONFIGURAR_OCULTO, true)
        }
        Escritorio.prepararPrimeraVez(this)
        Iconos.iniciar(this)
        Apps.iniciar(this)

        // Si la app se cierra por un error con el panel del sistema bloqueado, se desbloquea antes.
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            Bloqueo.alFallar()
            anterior?.uncaughtException(hilo, error)
        }
        // En cuanto Shizuku conecta: fuera un bloqueo que se quedara puesto (proceso cerrado de golpe) y a
        // revisar permisos. El vigilante se programa cada vez (no duplica: la alarma es la misma).
        Consola.alConectar {
            if (!Bloqueo.enInicio) Bloqueo.quitar(this, forzar = true)
            Guardian.revisar(this)
        }
        Guardian.programar(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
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
                    if (Escritorio.anadir(this, e)) {
                        Ajustes.cambios++
                        Apps.avisar()
                        Toast.makeText(this, "Añadido a la pantalla de inicio", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "No queda sitio en la pantalla de inicio", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (_: Exception) {
        }
        finish()
    }
}
