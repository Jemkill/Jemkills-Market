package com.atajosbotones.app.reposo

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.BatteryManager
import android.provider.CalendarContract
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService
import com.atajosbotones.app.tesela.datos.AlmacenTiempo
import com.atajosbotones.app.tesela.datos.LecturaTiempo

/** Un evento de la agenda, con el color de su calendario. */
data class EventoReposo(val titulo: String, val inicio: Long, val fin: Long, val todoElDia: Boolean, val color: Int)

/** Una notificación tal como la enseña StandBy. */
data class AvisoReposo(
    val clave: String,
    val paquete: String,
    val app: String,
    val titulo: String,
    val texto: String,
    val cuando: Long,
    val abrir: PendingIntent?,
)

/** Lo que está sonando. */
data class MusicaReposo(
    val titulo: String,
    val artista: String,
    val portada: Bitmap?,
    val sonando: Boolean,
    val controlador: MediaController,
)

/** Todo lo de fuera que enseñan los widgets; se lee en segundo plano cada pocos segundos. */
data class DatosReposo(
    val alarma: Long? = null,
    val eventos: List<EventoReposo> = emptyList(),
    val tiempo: LecturaTiempo? = null,
    val lugar: String? = null,
    val musica: MusicaReposo? = null,
    val bateria: Int = -1,
    val cargando: Boolean = true,
    /** Milisegundos que faltan para cargarse del todo (-1: no se sabe). */
    val faltaCarga: Long = -1,
    val avisos: List<AvisoReposo> = emptyList(),
)

object LectorReposo {
    fun leer(c: Context, notificaciones: Boolean): DatosReposo {
        val bm = c.getSystemService(BatteryManager::class.java)
        val ahora = System.currentTimeMillis()
        return DatosReposo(
            alarma = try {
                c.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime
            } catch (_: Exception) {
                null
            },
            eventos = eventos(c, ahora),
            tiempo = try {
                AlmacenTiempo.lectura(c)
            } catch (_: Exception) {
                null
            },
            lugar = try {
                AlmacenTiempo.lugar(c)?.nombreCorto
            } catch (_: Exception) {
                null
            },
            musica = musica(c),
            bateria = Reposo.nivelBateria(c),
            cargando = Reposo.estaCargando(c),
            faltaCarga = try {
                bm?.computeChargeTimeRemaining() ?: -1
            } catch (_: Exception) {
                -1
            },
            avisos = if (notificaciones) avisos(c) else emptyList(),
        )
    }

    private fun eventos(c: Context, ahora: Long): List<EventoReposo> {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath((ahora - 12 * 3_600_000L).toString())
            .appendPath((ahora + 48 * 3_600_000L).toString())
            .build()
        return try {
            c.contentResolver.query(
                uri,
                arrayOf(
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.DISPLAY_COLOR,
                ),
                null, null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cur ->
                val lista = mutableListOf<EventoReposo>()
                while (cur.moveToNext()) {
                    val e = EventoReposo(
                        titulo = cur.getString(0)?.takeIf { it.isNotBlank() } ?: "(sin título)",
                        inicio = cur.getLong(1),
                        fin = cur.getLong(2),
                        todoElDia = cur.getInt(3) == 1,
                        color = cur.getInt(4) or 0xFF000000.toInt(),
                    )
                    // Los que ya han terminado, fuera (los de todo el día se guardan en UTC: se dejan los de hoy).
                    if (e.fin > ahora || e.todoElDia && e.fin > ahora - 24 * 3_600_000L) lista += e
                }
                lista.take(8)
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Suppress("DEPRECATION")
    /** Lo que suena (o está en pausa), de las notificaciones multimedia. También lo usa la pantalla de bloqueo. */
    fun musica(c: Context): MusicaReposo? {
        var candidatas = FiltroNotificacionesService.activas().mapNotNull { s ->
            val token = s.notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token ?: return@mapNotNull null
            try {
                MediaController(c, token)
            } catch (_: Exception) {
                null
            }
        }
        // Si el lector de notificaciones no está conectado (pasa tras actualizar Catapult), se piden las sesiones de
        // música directamente a Android: basta con tener el acceso a notificaciones concedido.
        if (candidatas.isEmpty()) {
            candidatas = try {
                c.getSystemService(android.media.session.MediaSessionManager::class.java)
                    ?.getActiveSessions(android.content.ComponentName(c, FiltroNotificacionesService::class.java))
                    .orEmpty()
                    .filter { it.packageName != c.packageName }
            } catch (_: Exception) {
                emptyList()
            }
            FiltroNotificacionesService.reconectarSiHaceFalta(c)
        }
        val mc = candidatas.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: candidatas.firstOrNull() ?: return null
        val md = mc.metadata
        val titulo = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: return null
        val artista = (md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
        val portada = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val estado = mc.playbackState?.state
        return MusicaReposo(titulo, artista, portada, estado == PlaybackState.STATE_PLAYING || estado == PlaybackState.STATE_BUFFERING, mc)
    }

    /** Las notificaciones que saldrían en la pantalla de bloqueo, de la más nueva a la más vieja. */
    private fun avisos(c: Context): List<AvisoReposo> {
        val pm = c.packageManager
        return FiltroNotificacionesService.activas().filter { s ->
            val n = s.notification
            s.isClearable && !s.isOngoing && s.packageName != c.packageName &&
                n.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
                n.flags and Notification.FLAG_FOREGROUND_SERVICE == 0 &&
                n.visibility != Notification.VISIBILITY_SECRET &&
                n.category != Notification.CATEGORY_TRANSPORT
        }.sortedByDescending { it.postTime }.take(12).map { s -> aviso(s, pm) }
    }

    private fun aviso(s: StatusBarNotification, pm: PackageManager): AvisoReposo {
        val ex = s.notification.extras
        val app = try {
            pm.getApplicationLabel(pm.getApplicationInfo(s.packageName, 0)).toString()
        } catch (_: Exception) {
            s.packageName
        }
        return AvisoReposo(
            clave = s.key,
            paquete = s.packageName,
            app = app,
            titulo = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            texto = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty(),
            cuando = s.postTime,
            abrir = s.notification.contentIntent,
        )
    }

    private val iconos = HashMap<String, Drawable?>()

    fun icono(c: Context, paquete: String): Drawable? = iconos.getOrPut(paquete) {
        try {
            c.packageManager.getApplicationIcon(paquete)
        } catch (_: Exception) {
            null
        }
    }
}
