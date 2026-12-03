package com.atajosbotones.app.escudo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService

/** Botón «Pausar» de la notificación. No exportado: otras apps no pueden apagar el escudo. */
class Pausa : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        EscudoVpn.parar(c)
    }
}

/** Arranque del móvil y actualización de la app: vuelve a encender el escudo si estaba encendido. */
class Receptor : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Actualizador.programar(c)
                if (Prefs.b(c, Prefs.ACTIVADO) && VpnService.prepare(c) == null) {
                    try {
                        EscudoVpn.iniciar(c)
                    } catch (e: Exception) {
                        EscudoVpn.error = "No se pudo encender al arrancar: ${e.message}. Activa «VPN siempre activa»."
                    }
                }
            }
        }
    }
}
