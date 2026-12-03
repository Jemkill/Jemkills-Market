package com.atajosbotones.app.shh.logica

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.atajosbotones.app.R
import com.atajosbotones.app.shh.repo
import com.atajosbotones.app.shh.servicio.ReceptorModo
import com.atajosbotones.app.shh.ui.ShhDestinos
import com.atajosbotones.app.ui.MainActivity
import kotlinx.coroutines.flow.first

object Notificaciones {
    const val CANAL_ESTADO = "estado_modo"
    const val CANAL_RESUMEN = "resumen_modo"
    const val ID_PERSISTENTE = 910_001
    const val ID_RESUMEN = 910_002

    fun crearCanales(contexto: Context) {
        val nm = contexto.getSystemService(NotificationManager::class.java) ?: return
        val estado = NotificationChannel(CANAL_ESTADO, "Shh activo", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Aviso fijo mientras el modo silencio está activado"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        val resumen = NotificationChannel(CANAL_RESUMEN, "Resumen al desactivar", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Lo que se silenció mientras el modo estaba activo"
        }
        nm.createNotificationChannels(listOf(estado, resumen))
    }

    private fun puedeNotificar(contexto: Context) =
        NotificationManagerCompat.from(contexto).areNotificationsEnabled()

    private fun abrirApp(contexto: Context, destino: String?, codigo: Int): PendingIntent {
        val intent = Intent(contexto, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        intent.putExtra(MainActivity.EXTRA_ABRIR, destino ?: ShhDestinos.INICIO)
        return PendingIntent.getActivity(
            contexto, codigo, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun accion(contexto: Context, accion: String, codigo: Int): PendingIntent =
        PendingIntent.getBroadcast(
            contexto, codigo,
            Intent(contexto, ReceptorModo::class.java).setAction(accion),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun textoContactos(n: Int) = if (n == 1) "1 contacto" else "$n contactos"

    /** Publica (o actualiza) la notificación fija «Shh activo · N contactos». */
    suspend fun mostrarPersistente(contexto: Context) {
        val repo = contexto.repo
        val estado = repo.estado.first()
        if (!estado.activo) {
            quitarPersistente(contexto)
            return
        }
        if (!puedeNotificar(contexto)) return
        val perfil = repo.db.perfiles().porId(estado.perfilId)
        val n = repo.db.contactos().contar(estado.perfilId)
        val notificacion = NotificationCompat.Builder(contexto, CANAL_ESTADO)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setContentTitle("Shh activo · ${textoContactos(n)}")
            .setContentText("Perfil: ${perfil?.nombre ?: "—"}")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(abrirApp(contexto, null, 10))
            .setDeleteIntent(accion(contexto, ReceptorModo.ACCION_REPUBLICAR, 11))
            .addAction(R.drawable.ic_catapulta, "Desactivar", accion(contexto, ReceptorModo.ACCION_DESACTIVAR, 12))
            .build()
        try {
            NotificationManagerCompat.from(contexto).notify(ID_PERSISTENTE, notificacion)
        } catch (_: SecurityException) {
        }
    }

    fun quitarPersistente(contexto: Context) {
        NotificationManagerCompat.from(contexto).cancel(ID_PERSISTENTE)
    }

    fun quitarResumen(contexto: Context) {
        NotificationManagerCompat.from(contexto).cancel(ID_RESUMEN)
    }

    /** Resumen de lo silenciado desde [desde], al desactivar el modo. */
    suspend fun mostrarResumen(contexto: Context, desde: Long) {
        if (!puedeNotificar(contexto)) return
        val eventos = contexto.repo.db.eventos().desde(desde)
        val mensajes = eventos.count { it.origen != Origen.LLAMADA.name }
        val llamadas = eventos.size - mensajes
        val porContacto = eventos.groupBy { it.contacto }

        val texto: String
        val detalle: String
        if (eventos.isEmpty()) {
            texto = "No se silenció nada mientras estaba activo."
            detalle = texto
        } else {
            val partes = buildList {
                if (mensajes > 0) add(if (mensajes == 1) "1 mensaje" else "$mensajes mensajes")
                if (llamadas > 0) add(if (llamadas == 1) "1 llamada" else "$llamadas llamadas")
            }
            texto = "Se silenciaron ${partes.joinToString(" y ")} de ${textoContactos(porContacto.size)}."
            detalle = porContacto.entries.joinToString("\n") { (contacto, lista) ->
                val m = lista.count { it.origen != Origen.LLAMADA.name }
                val l = lista.size - m
                val trozos = buildList {
                    if (m > 0) add(if (m == 1) "1 mensaje" else "$m mensajes")
                    if (l > 0) add(if (l == 1) "1 llamada" else "$l llamadas")
                }
                "$contacto: ${trozos.joinToString(", ")}"
            }
        }
        val notificacion = NotificationCompat.Builder(contexto, CANAL_RESUMEN)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setContentTitle("Shh desactivado")
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (eventos.isEmpty()) texto else "$texto\n$detalle"))
            .setAutoCancel(true)
            .setContentIntent(abrirApp(contexto, ShhDestinos.BANDEJA, 20))
            .build()
        try {
            NotificationManagerCompat.from(contexto).notify(ID_RESUMEN, notificacion)
        } catch (_: SecurityException) {
        }
    }
}
