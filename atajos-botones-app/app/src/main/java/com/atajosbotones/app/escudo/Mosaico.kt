package com.atajosbotones.app.escudo

import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Mosaico de ajustes rápidos para encender y apagar el escudo. */
class Mosaico : TileService() {

    override fun onStartListening() {
        pintar()
    }

    override fun onClick() {
        if (EscudoVpn.activo) {
            EscudoVpn.parar(this)
        } else if (VpnService.prepare(this) != null) {
            abrirApp() // hay que conceder el permiso de VPN desde una pantalla
            return
        } else {
            try {
                EscudoVpn.iniciar(this)
            } catch (e: Exception) {
                abrirApp()
                return
            }
        }
        // El servicio tarda un momento en crear la VPN.
        Handler(Looper.getMainLooper()).postDelayed({ pintar() }, 600)
        pintar()
    }

    private fun abrirApp() {
        val i = Intent(this, EscudoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(i)
        }
    }

    private fun pintar() {
        val t = qsTile ?: return
        val on = EscudoVpn.activo
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        val n = Registro.bloqueadas.get()
        t.subtitle = if (on) (if (n == 1L) "1 bloqueado" else "$n bloqueados") else "Apagado"
        t.updateTile()
    }
}
