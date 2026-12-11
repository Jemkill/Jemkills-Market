package com.catapult.espoti.datos

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Una canción dentro de una lista. Se guarda por título y artista (no por id) para que sobreviva a
 *  que el móvil vuelva a indexar la música, y para las listas de Spotify con canciones que aún no tienes. */
data class Entrada(val titulo: String, val artista: String, val album: String = "", val duracionMs: Long = 0, val idLocal: Long? = null)

data class Lista(val id: String, val nombre: String, val origen: String, val entradas: List<Entrada>)

/**
 * Listas guardadas en `files/listas.json`. Se escribe en un archivo temporal y luego se renombra:
 * si el móvil corta a mitad de escritura, el archivo bueno sigue intacto (un JSON roto al arrancar
 * es otra causa clásica de cierres en bucle).
 */
object Listas {

    private val _listas = MutableStateFlow<List<Lista>>(emptyList())
    val listas: StateFlow<List<Lista>> = _listas
    private val candado = Mutex()
    private var cargadas = false

    private fun archivo(contexto: Context) = File(contexto.filesDir, "listas.json")

    suspend fun cargar(contexto: Context) = candado.withLock {
        if (cargadas) return@withLock
        _listas.value = withContext(Dispatchers.IO) {
            val f = archivo(contexto)
            if (!f.exists()) return@withContext emptyList()
            try {
                leerJson(f.readText())
            } catch (e: Exception) {
                // Archivo dañado: se aparta (por si se puede rescatar) y se empieza de cero en vez de cerrarse.
                f.renameTo(File(f.parentFile, "listas-danado-${System.currentTimeMillis()}.json"))
                emptyList()
            }
        }
        cargadas = true
    }

    suspend fun guardarLista(contexto: Context, lista: Lista) = modificar(contexto) { actuales ->
        if (actuales.any { it.id == lista.id }) actuales.map { if (it.id == lista.id) lista else it } else actuales + lista
    }

    suspend fun crear(contexto: Context, nombre: String, origen: String = "Espoti", entradas: List<Entrada> = emptyList()): Lista {
        val nueva = Lista(UUID.randomUUID().toString(), nombre, origen, entradas)
        guardarLista(contexto, nueva)
        return nueva
    }

    suspend fun borrar(contexto: Context, id: String) = modificar(contexto) { it.filterNot { l -> l.id == id } }

    suspend fun anadir(contexto: Context, id: String, canciones: List<Cancion>) = modificar(contexto) { actuales ->
        actuales.map { l ->
            if (l.id != id) l else l.copy(entradas = l.entradas + canciones.map { it.comoEntrada() })
        }
    }

    suspend fun quitar(contexto: Context, id: String, posicion: Int) = modificar(contexto) { actuales ->
        actuales.map { l ->
            if (l.id != id) l else l.copy(entradas = l.entradas.filterIndexed { i, _ -> i != posicion })
        }
    }

    private suspend fun modificar(contexto: Context, cambio: (List<Lista>) -> List<Lista>) {
        cargar(contexto)
        candado.withLock {
            val nuevas = cambio(_listas.value)
            _listas.value = nuevas
            withContext(Dispatchers.IO) { escribir(contexto, nuevas) }
        }
    }

    private fun escribir(contexto: Context, listas: List<Lista>) {
        val f = archivo(contexto)
        val tmp = File(f.parentFile, "listas.json.tmp")
        tmp.writeText(aJson(listas))
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    private fun aJson(listas: List<Lista>): String = JSONArray().apply {
        listas.forEach { l ->
            put(JSONObject().apply {
                put("id", l.id)
                put("nombre", l.nombre)
                put("origen", l.origen)
                put("entradas", JSONArray().apply {
                    l.entradas.forEach { e ->
                        put(JSONObject().apply {
                            put("titulo", e.titulo)
                            put("artista", e.artista)
                            put("album", e.album)
                            put("duracion", e.duracionMs)
                            e.idLocal?.let { put("id", it) }
                        })
                    }
                })
            })
        }
    }.toString()

    private fun leerJson(texto: String): List<Lista> {
        val arr = JSONArray(texto)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ent = o.optJSONArray("entradas") ?: JSONArray()
            Lista(
                id = o.getString("id"),
                nombre = o.optString("nombre", "Lista"),
                origen = o.optString("origen", "Espoti"),
                entradas = (0 until ent.length()).map { j ->
                    val e = ent.getJSONObject(j)
                    Entrada(
                        titulo = e.optString("titulo"),
                        artista = e.optString("artista"),
                        album = e.optString("album"),
                        duracionMs = e.optLong("duracion"),
                        idLocal = if (e.has("id")) e.optLong("id") else null,
                    )
                },
            )
        }
    }
}

fun Cancion.comoEntrada() = Entrada(titulo, artista, album, duracionMs, id)
