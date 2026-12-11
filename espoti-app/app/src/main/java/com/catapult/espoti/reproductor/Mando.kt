package com.catapult.espoti.reproductor

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.catapult.espoti.datos.Cancion
import com.google.common.util.concurrent.ListenableFuture

/**
 * El «mando a distancia» de la pantalla: habla con [ServicioMusica] a través de Media3.
 * Si el servicio aún no está conectado, las órdenes se guardan y se ejecutan al conectar.
 */
class Mando(contexto: Context) {

    private val app = contexto.applicationContext
    private var futuro: ListenableFuture<MediaController>? = null
    private var controlador: MediaController? = null
    private val pendientes = ArrayList<(MediaController) -> Unit>()

    var actual by mutableStateOf<MediaItem?>(null); private set
    var sonando by mutableStateOf(false); private set
    var posicionMs by mutableLongStateOf(0L); private set
    var duracionMs by mutableLongStateOf(0L); private set
    var aleatorio by mutableStateOf(false); private set
    var repetir by mutableIntStateOf(Player.REPEAT_MODE_OFF); private set
    var cola by mutableStateOf<List<MediaItem>>(emptyList()); private set
    var indiceCola by mutableIntStateOf(0); private set

    private val oyente = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refrescar(player)
    }

    fun conectar() {
        if (futuro != null) return
        val token = SessionToken(app, ComponentName(app, ServicioMusica::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        futuro = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: run { futuro = null; return@addListener }
            controlador = c
            c.addListener(oyente)
            refrescar(c)
            pendientes.forEach { it(c) }
            pendientes.clear()
        }, ContextCompat.getMainExecutor(app))
    }

    fun desconectar() {
        controlador?.removeListener(oyente)
        futuro?.let { MediaController.releaseFuture(it) }
        futuro = null
        controlador = null
    }

    private fun conControlador(accion: (MediaController) -> Unit) {
        val c = controlador
        if (c != null) accion(c) else {
            pendientes += accion
            conectar()
        }
    }

    private fun refrescar(p: Player) {
        actual = p.currentMediaItem
        sonando = p.isPlaying
        posicionMs = p.currentPosition.coerceAtLeast(0)
        duracionMs = p.duration.takeIf { it > 0 } ?: 0
        aleatorio = p.shuffleModeEnabled
        repetir = p.repeatMode
        indiceCola = p.currentMediaItemIndex
        if (cola.size != p.mediaItemCount || cola.firstOrNull()?.mediaId != p.getMediaItemAtOrNull(0)?.mediaId) {
            cola = (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
        }
    }

    /** Lo llama la pantalla cada medio segundo mientras suena, para la barra de progreso. */
    fun actualizarPosicion() {
        controlador?.let {
            posicionMs = it.currentPosition.coerceAtLeast(0)
            duracionMs = it.duration.takeIf { d -> d > 0 } ?: 0
        }
    }

    fun reproducir(canciones: List<Cancion>, desde: Int = 0, mezclar: Boolean = false) {
        if (canciones.isEmpty()) return
        conControlador { c ->
            c.shuffleModeEnabled = mezclar
            val inicio = if (mezclar) canciones.indices.random() else desde.coerceIn(canciones.indices)
            c.setMediaItems(canciones.map { it.aMediaItem() }, inicio, 0)
            c.prepare()
            c.play()
            cola = canciones.map { it.aMediaItem() }
        }
    }

    fun siguienteEnCola(cancion: Cancion) = conControlador { c ->
        if (c.mediaItemCount == 0) reproducir(listOf(cancion))
        else c.addMediaItem(c.currentMediaItemIndex + 1, cancion.aMediaItem())
    }

    fun alFinalDeLaCola(cancion: Cancion) = conControlador { c ->
        if (c.mediaItemCount == 0) reproducir(listOf(cancion)) else c.addMediaItem(cancion.aMediaItem())
    }

    fun irA(indice: Int) = conControlador { c ->
        if (indice in 0 until c.mediaItemCount) {
            c.seekTo(indice, 0)
            c.play()
        }
    }

    fun playPausa() = conControlador { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(c.currentMediaItemIndex, 0)
            c.play()
        }
    }

    fun siguiente() = conControlador { it.seekToNext() }
    fun anterior() = conControlador { it.seekToPrevious() }
    fun buscar(ms: Long) = conControlador { it.seekTo(ms); posicionMs = ms }
    fun cambiarAleatorio() = conControlador { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cambiarRepetir() = conControlador {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
}

private fun Player.getMediaItemAtOrNull(i: Int): MediaItem? = if (i in 0 until mediaItemCount) getMediaItemAt(i) else null
