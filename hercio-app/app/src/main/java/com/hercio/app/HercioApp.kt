package com.hercio.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class HercioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Sistema.crearCanales(this)
        Sistema.programarVigilante(this)
    }
}

/**
 * Al encender el móvil o actualizar la app: volver a programar la comprobación periódica.
 * No se comprueba aquí mismo porque Android tarda unos segundos en arrancar el servicio.
 */
class ReceptorArranque : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) = Sistema.programarVigilante(contexto)
}

/** Comprobación periódica del servicio. */
class ReceptorVigilante : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) = Sistema.comprobar(contexto)
}
