package com.atajosbotones.app.tesela.widgets

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.util.Log

/**
 * Redibuja los widgets que enseñan eventos en cuanto cambia el calendario del móvil (evento nuevo, editado o borrado,
 * también los que llegan sincronizados de Google). Vive mientras viva el proceso de la app: en Catapult, siempre (es la pantalla de inicio y
 * tiene el servicio de accesibilidad), así que no depende del trabajo `CalendarioWorker`, que en el Redmi no saltaba.
 * El aviso se agrupa: muchos cambios seguidos (una sincronización) son un solo redibujado a los 2 s.
 */
object SeguirCalendario {
    private var observador: ContentObserver? = null

    fun iniciar(contexto: Context) {
        if (observador != null) return
        val app = contexto.applicationContext
        val principal = Handler(Looper.getMainLooper())
        val redibujar = Runnable {
            if (Actualizador.hayWidgetsDeAgenda(app)) Actualizador.actualizarTodosEnSegundoPlano(app) { it.usaAgenda }
        }
        val o = object : ContentObserver(principal) {
            override fun onChange(selfChange: Boolean) {
                principal.removeCallbacks(redibujar)
                principal.postDelayed(redibujar, 2_000)
            }
        }
        try {
            app.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, o)
            observador = o
        } catch (e: Exception) {
            Log.w("Tesela", "No se puede seguir el calendario", e)
        }
    }
}
