package com.atajosbotones.app.shh.servicio

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.atajosbotones.app.led.Led
import com.atajosbotones.app.shh.datos.ContactoSilenciado
import com.atajosbotones.app.shh.datos.EventoSilenciado
import com.atajosbotones.app.shh.datos.listaNumeros
import com.atajosbotones.app.shh.logica.Apps
import com.atajosbotones.app.shh.logica.Coincidencia
import com.atajosbotones.app.shh.logica.ModoSolo
import com.atajosbotones.app.shh.logica.ExtractorRemitente
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Mientras el modo está activo, cancela al instante las notificaciones de WhatsApp,
 * WhatsApp Business, Telegram y la app de SMS por defecto cuyo remitente sea un contacto
 * silenciado, y las guarda en la bandeja interna.
 *
 * También avisa al módulo LED ([Led]) de las notificaciones que llegan y se van (las que Shh quita, no).
 */
class FiltroNotificacionesService : NotificationListenerService() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var vigilancia: Job? = null

    @Volatile private var activo = false
    @Volatile private var contactos: List<ContactoSilenciado> = emptyList()
    @Volatile private var conectado = false

    /** Evita apuntar varias veces el mismo mensaje cuando la app reenvía la notificación. */
    private val recientes = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 200
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        conectado = true
        instancia = this
        Led.alConectar(this)
        avisar()
        vigilancia?.cancel()
        val repo = applicationContext.repo
        vigilancia = ambito.launch {
            combine(
                repo.estado.map { it.activo to it.perfilId }.distinctUntilChanged(),
                repo.contactosActuales,
            ) { a, c -> a to c }.collectLatest { (a, c) ->
                contactos = c
                activo = a.first
                perfilId = a.second
                solo = ModoSolo.activo(this@FiltroNotificacionesService, perfilId)
                // Al activar el modo (o cambiar la lista) se limpian también las que ya estaban.
                if (activo) revisarActivas()
            }
        }
    }

    override fun onListenerDisconnected() {
        conectado = false
        if (instancia === this) instancia = null
        Led.alDesconectar(this)
        vigilancia?.cancel()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (instancia === this) instancia = null
        ambito.cancel()
        super.onDestroy()
    }

    companion object {
        private var ultimoIntento = 0L

        /** Pide a Android que vuelva a conectar el lector si está desconectado (como mucho cada 30 s). */
        fun reconectarSiHaceFalta(c: android.content.Context) {
            if (instancia?.conectado == true) return
            val ahora = android.os.SystemClock.elapsedRealtime()
            if (ahora - ultimoIntento < 30_000) return
            ultimoIntento = ahora
            try {
                requestRebind(android.content.ComponentName(c, FiltroNotificacionesService::class.java))
            } catch (_: Exception) {
            }
        }

        /** El lector conectado, para que otras partes (la pantalla de Reposo) lean las notificaciones. */
        @Volatile
        var instancia: FiltroNotificacionesService? = null
            private set

        /** Notificaciones que hay ahora en el panel, o lista vacía si el lector no está conectado. */
        fun activas(): List<StatusBarNotification> = try {
            instancia?.activeNotifications?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }

        /** Avisos de que algo ha cambiado (panel de notificaciones y globos de la pantalla de inicio). */
        val oyentes = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

        private fun avisar() {
            for (o in oyentes) try {
                o()
            } catch (_: Exception) {
            }
        }

        /** Quita una notificación (como deslizarla en el panel del sistema). */
        fun descartar(key: String) {
            try {
                instancia?.cancelNotification(key)
            } catch (_: Exception) {
            }
        }

        fun descartarTodas() {
            try {
                instancia?.cancelAllNotifications()
            } catch (_: Exception) {
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val silenciada = activo && procesar(sbn)
        if (!silenciada) Led.alPublicar(this, sbn)
        try {
            com.atajosbotones.app.servicio.ServicioAtajos.instancia?.alNotificacion(sbn)
        } catch (_: Exception) {
        }
        avisar()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null) Led.alQuitar(this, sbn)
        avisar()
    }

    private fun revisarActivas() {
        if (!conectado) return
        val activas = try {
            activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        activas.forEach { procesar(it) }
    }

    @Volatile private var perfilId = 0L

    /** Perfil en modo «solo estos»: se quita todo lo que NO sea de los contactos de la lista. */
    @Volatile private var solo = false

    fun alCambiarModoSolo() {
        solo = ModoSolo.activo(this, perfilId)
        if (activo) revisarActivas()
    }

    /** Devuelve true si la ha quitado (era de un contacto silenciado, o de otro en modo «solo estos»). */
    private fun procesar(sbn: StatusBarNotification): Boolean {
        // Nunca tocar las notificaciones de esta misma app (la fija del modo, el resumen…).
        if (sbn.packageName == packageName) return false
        val origen = Apps.origenDe(this, sbn.packageName) ?: return false
        val n = sbn.notification ?: return false
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (sbn.isOngoing) return false

        val datos = ExtractorRemitente.extraer(sbn)
        val contacto = Coincidencia.buscar(contactos, datos.nombres, datos.numeros)
        if (solo) {
            if (contacto != null) return false
        } else if (contacto == null) {
            return false
        }
        val nombre = contacto?.nombre ?: datos.remitente.ifBlank { "Desconocido" }

        try {
            cancelNotification(sbn.key)
        } catch (_: Exception) {
        }
        limpiarResumenHuerfano(sbn)

        val clave = "${sbn.packageName}|${contacto?.id ?: nombre}|${datos.texto}"
        val ahora = System.currentTimeMillis()
        synchronized(recientes) {
            val previo = recientes[clave]
            if (previo != null && ahora - previo < 2 * 60_000) return true
            recientes[clave] = ahora
        }

        val evento = EventoSilenciado(
            origen = origen.name,
            paquete = sbn.packageName,
            remitente = datos.remitente.ifBlank { nombre },
            contacto = nombre,
            numero = datos.numeros.firstOrNull() ?: contacto?.listaNumeros()?.firstOrNull(),
            texto = datos.texto,
            hora = sbn.postTime.takeIf { it > 0 } ?: ahora,
        )
        val repo = applicationContext.repo
        ambito.launch(Dispatchers.IO) { repo.registrarEvento(evento) }
        return true
    }

    /** Si solo queda la notificación resumen del grupo (p. ej. «3 mensajes de 2 chats»), se quita también. */
    private fun limpiarResumenHuerfano(sbn: StatusBarNotification) {
        val grupo = sbn.notification?.group ?: return
        val activas = try {
            activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        val mismoGrupo = activas.filter {
            it.packageName == sbn.packageName && it.key != sbn.key && it.notification?.group == grupo
        }
        val hijas = mismoGrupo.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
        if (hijas.isEmpty()) {
            mismoGrupo.forEach {
                try {
                    cancelNotification(it.key)
                } catch (_: Exception) {
                }
            }
        }
    }
}
