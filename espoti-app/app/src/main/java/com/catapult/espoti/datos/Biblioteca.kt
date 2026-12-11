package com.catapult.espoti.datos

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Cancion(
    val id: Long,
    val titulo: String,
    val artista: String,
    val album: String,
    val albumId: Long,
    val duracionMs: Long,
    val pista: Int,
) {
    val uri: Uri get() = uriDe(id)
    val caratula: Uri get() = caratulaDe(albumId)

    companion object {
        fun uriDe(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        fun caratulaDe(albumId: Long): Uri =
            ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
    }
}

data class Album(val id: Long, val nombre: String, val artista: String, val canciones: List<Cancion>)
data class Artista(val nombre: String, val canciones: List<Cancion>)

/**
 * La música del móvil, leída de MediaStore. Se lee siempre fuera del hilo principal: con miles de
 * canciones, leerla en el hilo de la pantalla es una causa típica de «no responde».
 */
object Biblioteca {

    private val _canciones = MutableStateFlow<List<Cancion>>(emptyList())
    val canciones: StateFlow<List<Cancion>> = _canciones

    private val _cargando = MutableStateFlow(false)
    val cargando: StateFlow<Boolean> = _cargando

    private val candado = Mutex()

    suspend fun cargar(contexto: Context) = candado.withLock {
        _cargando.value = true
        try {
            _canciones.value = withContext(Dispatchers.IO) { leer(contexto.applicationContext, null) }
        } catch (_: SecurityException) {
            // Sin permiso todavía: la pantalla lo pedirá.
        } finally {
            _cargando.value = false
        }
    }

    /** Busca canciones concretas por id (lo usa el servicio para recuperar la cola tras un cierre). */
    suspend fun porIds(contexto: Context, ids: List<Long>): List<Cancion> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val enMemoria = _canciones.value.associateBy { it.id }
        if (ids.all { it in enMemoria }) return@withContext ids.mapNotNull { enMemoria[it] }
        val todas = runCatching { leer(contexto.applicationContext, null) }.getOrDefault(emptyList()).associateBy { it.id }
        ids.mapNotNull { todas[it] }
    }

    private fun leer(contexto: Context, filtro: String?): List<Cancion> {
        val columnas = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
        )
        val seleccion = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            if (filtro != null) append(" AND $filtro")
        }
        val lista = ArrayList<Cancion>()
        contexto.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columnas, seleccion, null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitulo = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDuracion = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iPista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            while (c.moveToNext()) {
                val duracion = c.getLong(iDuracion)
                if (duracion in 1 until 20_000) continue // tonos y notas de voz cortas
                lista += Cancion(
                    id = c.getLong(iId),
                    titulo = c.getString(iTitulo)?.takeIf { it.isNotBlank() } ?: "Sin título",
                    artista = c.getString(iArtista)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Artista desconocido",
                    album = c.getString(iAlbum)?.takeIf { it.isNotBlank() } ?: "Álbum desconocido",
                    albumId = c.getLong(iAlbumId),
                    duracionMs = duracion,
                    pista = c.getInt(iPista) % 1000,
                )
            }
        }
        return lista
    }

    fun albumes(canciones: List<Cancion>): List<Album> =
        canciones.groupBy { it.albumId }.map { (id, lista) ->
            val ordenadas = lista.sortedWith(compareBy({ it.pista }, { it.titulo.lowercase() }))
            val artista = lista.groupingBy { it.artista }.eachCount().maxByOrNull { it.value }?.key ?: ""
            Album(id, lista.first().album, artista, ordenadas)
        }.sortedBy { it.nombre.lowercase() }

    fun artistas(canciones: List<Cancion>): List<Artista> =
        canciones.groupBy { it.artista }.map { (nombre, lista) ->
            Artista(nombre, lista.sortedWith(compareBy({ it.album.lowercase() }, { it.pista })))
        }.sortedBy { it.nombre.lowercase() }
}
