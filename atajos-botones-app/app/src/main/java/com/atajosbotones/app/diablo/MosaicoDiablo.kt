package com.atajosbotones.app.diablo

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.atajosbotones.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Mosaico 😈 del centro de control. Con el juego abierto, se baja el panel y se toca: el juego se
 * queda con todo. Otro toque lo deja como estaba. Si falta Shizuku, abre la sección de Catapult.
 */
class MosaicoDiablo : TileService() {
    private var alcance: CoroutineScope? = null

    override fun onStartListening() {
        val a = CoroutineScope(Job() + Dispatchers.Main.immediate)
        alcance = a
        a.launch { ModoDiablo.estado.collect { pintar(it) } }
    }

    override fun onStopListening() {
        alcance?.cancel()
        alcance = null
    }

    override fun onClick() {
        val e = ModoDiablo.estado.value
        if (e.trabajando) return
        // Para apagar se intenta siempre (el aviso dice qué falta); para encender hace falta Shizuku.
        if (!e.activo && !Consola.listo(this)) {
            abrirCatapult()
            return
        }
        ModoDiablo.alternar(applicationContext)
    }

    private fun abrirCatapult() {
        val i = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ABRIR, ModoDiablo.DESTINO)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(i)
        }
    }

    private fun pintar(e: EstadoDiablo) {
        val t = qsTile ?: return
        t.state = if (e.activo) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.subtitle = when {
            e.trabajando -> "Un momento…"
            e.activo -> e.nombreJuego ?: "Activo"
            !Consola.listo(this) -> "Falta Shizuku"
            else -> "Apagado"
        }
        t.updateTile()
    }
}
