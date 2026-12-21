package com.example.centralitabridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Arranca el servicio al encender el móvil y al actualizar la app, si «Arrancar al encender» está activado. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Prefs.autoStart(context)) return
        try {
            context.startForegroundService(Intent(context, BridgeService::class.java))
        } catch (e: Exception) {
            Log.w("CentralitaBridge", "No se pudo arrancar el servicio: ${e.message}")
        }
    }
}
