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

    /**
     * Para las rutinas: enciende ([encender] true), apaga (false) o alterna (null) el modo [perfilId]. Si ese id ya no es el
     * de [nombre] (rutina importada de otro móvil), se busca por el nombre. Con [perfilId] 0, el que esté encendido.
     * Devuelve qué ha fallado, o null.
     */
    suspend fun aplicar(contexto: Context, encender: Boolean?, perfilId: Long, nombre: String): String? {
        val repo = contexto.repo
        val estado = repo.estado.first()
        if (perfilId == 0L) {
            if (encender == null) alternar(contexto) else if (encender) activar(contexto) else if (estado.activo) desactivar(contexto)
            return null
        }
        val lista = repo.db.perfiles().lista()
        val modo = lista.firstOrNull { it.id == perfilId && it.nombre == nombre }
            ?: lista.firstOrNull { it.nombre.equals(nombre, ignoreCase = true) }
            ?: lista.firstOrNull { it.id == perfilId }
            ?: return "ese modo ya no existe en Shh."
        val puesto = estado.activo && estado.perfilId == modo.id
        if (encender ?: !puesto) {
            if (!puesto) activar(contexto, perfilId = modo.id)
        } else if (puesto) {
            desactivar(contexto)
        }
        return null
    }

    suspend fun alternar(contexto: Context) {
        if (contexto.repo.estado.first().activo) desactivar(contexto) else activar(contexto)
    }
}
