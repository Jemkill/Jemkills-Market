package com.atajosbotones.app.shh.logica

import android.content.Context
import com.atajosbotones.app.shh.repo
import com.atajosbotones.app.shh.servicio.ModoTileService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Activa y desactiva el modo, y mantiene sincronizados notificación fija y Centro de control. */
object ControlModo {
    private val cerrojo = Mutex()

    suspend fun activar(contexto: Context, porHorario: Boolean = false, perfilId: Long? = null) {
        val app = contexto.applicationContext
        cerrojo.withLock {
            val repo = app.repo
            val perfil = if (perfilId != null && repo.db.perfiles().porId(perfilId) != null) perfilId else null
            repo.asegurarPerfil()
            repo.prefs.activar(porHorario, perfil)
            Notificaciones.quitarResumen(app)
            Notificaciones.mostrarPersistente(app)
        }
        ModoTileService.refrescar(app)
    }

    suspend fun desactivar(contexto: Context) {
        val app = contexto.applicationContext
        cerrojo.withLock {
            val repo = app.repo
            val estado = repo.estado.first()
            Notificaciones.quitarPersistente(app)
            if (estado.activo) {
                repo.prefs.desactivar()
                Notificaciones.mostrarResumen(app, estado.activoDesde)
            }
        }
        ModoTileService.refrescar(app)
    }

    suspend fun alternar(contexto: Context) {
        if (contexto.repo.estado.first().activo) desactivar(contexto) else activar(contexto)
    }
}
