package com.catapult.espoti.reproductor

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.catapult.espoti.datos.Cancion

/** La cola que estaba sonando, para recuperarla si el sistema cierra la app. */
data class EstadoGuardado(val ids: List<Long>, val indice: Int, val posicionMs: Long) {

    companion object {
        private const val PREFS = "reproduccion"

        fun guardar(contexto: Context, jugador: Player) {
            val ids = (0 until jugador.mediaItemCount).mapNotNull { jugador.getMediaItemAt(it).mediaId.toLongOrNull() }
            contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("ids", ids.joinToString(","))
                .putInt("indice", jugador.currentMediaItemIndex)
                .putLong("posicion", jugador.currentPosition.coerceAtLeast(0))
                .apply()
        }

        fun leer(contexto: Context): EstadoGuardado? {
            val p = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val ids = p.getString("ids", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
            if (ids.isEmpty()) return null
            return EstadoGuardado(ids, p.getInt("indice", 0), p.getLong("posicion", 0))
        }
    }
}

/** Canción → elemento del reproductor. El id de MediaStore va como mediaId. */
fun Cancion.aMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(titulo)
                .setArtist(artista)
                .setAlbumTitle(album)
                .setArtworkUri(caratula)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .build()
        )
        .build()

/** Al pasar de la pantalla al servicio Media3 quita la dirección del archivo; se rehace con el id. */
fun MediaItem.conUri(): MediaItem {
    if (localConfiguration != null) return this
    val id = mediaId.toLongOrNull() ?: return this
    return buildUpon().setUri(Cancion.uriDe(id)).build()
}
