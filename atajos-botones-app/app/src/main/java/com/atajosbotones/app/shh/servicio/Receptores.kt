package com.atajosbotones.app.shh.servicio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.atajosbotones.app.shh.enSegundoPlano
import com.atajosbotones.app.shh.logica.ControlModo
import com.atajosbotones.app.shh.logica.Notificaciones
import com.atajosbotones.app.shh.logica.Programador
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.flow.first

/** Acciones internas: botón «Desactivar», notificación descartada y alarmas del horario. */
class ReceptorModo : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACCION_DESACTIVAR -> enSegundoPlano(app) { ControlModo.desactivar(app) }
            // El usuario ha descartado la notificación fija: se vuelve a publicar mientras siga activo.
            ACCION_REPUBLICAR -> enSegundoPlano(app) {
                if (app.repo.estado.first().activo) Notificaciones.mostrarPersistente(app)
            }
            ACCION_HORARIO -> {
                val inicio = intent.getBooleanExtra(Programador.EXTRA_INICIO, false)
                val perfil = intent.getLongExtra(Programador.EXTRA_PERFIL, -1L)
                val tieneDatos = intent.hasExtra(Programador.EXTRA_INICIO)
                enSegundoPlano(app) {
                    if (tieneDatos) Programador.ejecutar(app, inicio, perfil)
                    Programador.reprogramar(app)
                }
            }
        }
    }

    companion object {
        const val ACCION_DESACTIVAR = "com.atajosbotones.app.shh.DESACTIVAR"
        const val ACCION_REPUBLICAR = "com.atajosbotones.app.REPUBLICAR"
        const val ACCION_HORARIO = "com.atajosbotones.app.shh.HORARIO"
    }
}

/** Tras reiniciar, actualizar la app o cambiar la hora: restaura la notificación fija y el horario. */
class ReceptorArranque : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        enSegundoPlano(app) {
            if (app.repo.estado.first().activo) Notificaciones.mostrarPersistente(app)
            Programador.reprogramar(app)
            ModoTileService.refrescar(app)
        }
    }
}
