package com.catapult.espoti.reproductor

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.catapult.espoti.R
import com.catapult.espoti.datos.Biblioteca
import com.catapult.espoti.ui.MainActivity
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * El servicio de reproducción. Las decisiones que evitan los cierres típicos de los reproductores:
 *
 * - **Nunca** se llama a mano a `startForegroundService` ni a `startForeground`: lo hace Media3, que
 *   cumple los plazos de Android (si no se cumplen, Android cierra la app con
 *   «did not then call startForeground»).
 * - Un archivo que no se puede leer (borrado, dañado) no para nada: se salta al siguiente.
 * - La cola y la posición se guardan; si el sistema mata la app, al volver (o al pulsar play en los
 *   auriculares) sigue donde estaba.
 * - Sin gestores de errores propios en el hilo principal: tragarse un error ahí congela la app.
 */
class ServicioMusica : MediaSessionService() {

    private var sesion: MediaSession? = null
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var guardadoPeriodico: Job? = null
    private var fallosSeguidos = 0

    override fun onCreate() {
        super.onCreate()
        val jugador = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pausa al quitar los auriculares
            .setWakeMode(C.WAKE_MODE_LOCAL)     // la CPU no se duerme a mitad de canción
            .build()
        jugador.addListener(Oyente(jugador))

        val abrirApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        sesion = MediaSession.Builder(this, jugador)
            .setSessionActivity(abrirApp)
            .setCallback(Llamadas())
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_nota) }
        )

        // Si había algo sonando cuando se cerró la app, se deja preparado (en pausa).
        ambito.launch {
            if (jugador.mediaItemCount == 0) {
                val guardado = EstadoGuardado.leer(this@ServicioMusica)
                if (guardado != null) {
                    val canciones = Biblioteca.porIds(this@ServicioMusica, guardado.ids)
                    if (canciones.isNotEmpty() && jugador.mediaItemCount == 0) {
                        val indice = guardado.indice.coerceIn(0, canciones.size - 1)
                        jugador.setMediaItems(canciones.map { it.aMediaItem() }, indice, guardado.posicionMs)
                        jugador.prepare()
                    }
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    /** Al quitar la app de recientes: si no suena nada, se cierra del todo; si suena, sigue. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val jugador = sesion?.player
        if (jugador == null || !jugador.playWhenReady || jugador.mediaItemCount == 0) {
            guardar()
            stopSelf()
        }
    }

    override fun onDestroy() {
        guardar()
        ambito.cancel()
        sesion?.run {
            player.release()
            release()
        }
        sesion = null
        super.onDestroy()
    }

    private fun guardar() {
        val jugador = sesion?.player ?: return
        runCatching { EstadoGuardado.guardar(this, jugador) }
            .onFailure { Log.w(TAG, "No se pudo guardar la cola", it) }
    }

    private inner class Oyente(private val jugador: ExoPlayer) : Player.Listener {

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                fallosSeguidos = 0
                guardadoPeriodico?.cancel()
                guardadoPeriodico = ambito.launch {
                    while (isActive) {
                        delay(15_000)
                        guardar()
                    }
                }
            } else {
                guardadoPeriodico?.cancel()
                guardar()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = guardar()

        /** Archivo que no se puede reproducir: se salta en vez de dejar el reproductor atascado. */
        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Error al reproducir: ${error.errorCodeName}", error)
            fallosSeguidos++
            // Si fallan muchas seguidas (p. ej., se ha quitado la tarjeta SD), se para para no dar vueltas sin fin.
            if (fallosSeguidos <= 5 && jugador.hasNextMediaItem()) {
                jugador.seekToNextMediaItem()
                jugador.prepare()
                jugador.play()
            } else {
                jugador.pause()
                jugador.prepare()
            }
        }
    }

    private inner class Llamadas : MediaSession.Callback {

        /** Las canciones llegan desde la pantalla solo con su id: aquí se les pone la dirección del archivo. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { it.conUri() }.toMutableList())

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(mediaItems.map { it.conUri() }, startIndex, startPositionMs)
            )

        /** Play en los auriculares o en el coche con la app cerrada: se recupera la última cola. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = ambito.future {
            val guardado = EstadoGuardado.leer(this@ServicioMusica)
                ?: throw UnsupportedOperationException("No hay nada que reanudar")
            val canciones = Biblioteca.porIds(this@ServicioMusica, guardado.ids)
            if (canciones.isEmpty()) throw UnsupportedOperationException("Las canciones ya no están")
            MediaSession.MediaItemsWithStartPosition(
                canciones.map { it.aMediaItem() },
                guardado.indice.coerceIn(0, canciones.size - 1),
                guardado.posicionMs,
            )
        }
    }

    companion object {
        private const val TAG = "Espoti"
    }
}
