package com.atajosbotones.app.shh.servicio

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.atajosbotones.app.R
import com.atajosbotones.app.shh.logica.ControlModo
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Icono del Centro de control (ajustes rápidos) para activar o desactivar el modo. */
class ModoTileService : TileService() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onTileAdded() {
        super.onTileAdded()
        actualizar()
    }

    override fun onStartListening() {
        super.onStartListening()
        actualizar()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext
        ambito.launch {
            ControlModo.alternar(app)
            actualizar()
        }
    }

    override fun onDestroy() {
        ambito.cancel()
        super.onDestroy()
    }

    private fun actualizar() {
        val app = applicationContext
        ambito.launch {
            val repo = app.repo
            val estado = repo.estado.first()
            val perfil = repo.db.perfiles().porId(estado.perfilId)
            val tile = qsTile ?: return@launch
            tile.state = if (estado.activo) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = "Shh"
            tile.icon = Icon.createWithResource(this@ModoTileService, R.drawable.ic_catapulta)
            val textoEstado = if (estado.activo) "Activo" else "Inactivo"
            tile.subtitle = perfil?.nombre?.let { "$textoEstado · $it" } ?: textoEstado
            tile.contentDescription = "Shh, $textoEstado"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                tile.stateDescription = textoEstado
            }
            tile.updateTile()
        }
    }

    companion object {
        /** Pide al sistema que vuelva a consultar el estado del icono. */
        fun refrescar(contexto: Context) {
            try {
                TileService.requestListeningState(contexto, ComponentName(contexto, ModoTileService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
