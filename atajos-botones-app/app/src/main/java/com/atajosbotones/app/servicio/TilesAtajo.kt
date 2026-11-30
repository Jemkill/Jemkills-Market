package com.atajosbotones.app.servicio

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Ajustes
import com.atajosbotones.app.ui.EjecutarActivity
import com.atajosbotones.app.ui.MainActivity
import kotlinx.coroutines.launch

/** Botón de Ajustes rápidos que ejecuta el atajo que se le asigne en la app. */
abstract class TileAtajo(private val indice: Int) : TileService() {
    private var asignado: Long? = null

    override fun onStartListening() {
        super.onStartListening()
        app.alcance.launch {
            val id = app.preferencias.tileAsignado(indice)
            val mapeo = id?.let { app.repo.obtener(it) }
            asignado = mapeo?.id
            val tile = qsTile ?: return@launch
            tile.label = mapeo?.nombre ?: "Atajo ${indice + 1}"
            tile.subtitle = if (mapeo == null) "Sin asignar" else null
            tile.state = Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val id = asignado
        val intent = if (id != null) {
            EjecutarActivity.intent(this, id)
        } else {
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_ABRIR, MainActivity.DESTINO_AJUSTES)
        }
        abrirYCerrarPanel(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun abrirYCerrarPanel(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendiente = PendingIntent.getActivity(
                this,
                100 + indice,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pendiente)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private val clases = listOf(TileAtajo1::class.java, TileAtajo2::class.java, TileAtajo3::class.java)

        /** Pide al sistema que refresque el nombre de los botones tras un cambio. */
        fun refrescar(contexto: Context) {
            repeat(Ajustes.NUM_TILES) { i ->
                try {
                    requestListeningState(contexto, ComponentName(contexto, clases[i]))
                } catch (_: Exception) {
                }
            }
        }
    }
}

class TileAtajo1 : TileAtajo(0)
class TileAtajo2 : TileAtajo(1)
class TileAtajo3 : TileAtajo(2)
