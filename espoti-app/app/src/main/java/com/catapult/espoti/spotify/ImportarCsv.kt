package com.catapult.espoti.spotify

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.catapult.espoti.datos.Entrada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Importa una lista exportada a CSV (Exportify, TuneMyMusic, Soundiiz…). Sirve sin cuenta de
 * desarrollador de Spotify: exportas la lista en el navegador y abres aquí el archivo.
 */
object ImportarCsv {

    data class Resultado(val nombre: String, val entradas: List<Entrada>)

    suspend fun leer(c: Context, uri: Uri): Resultado = withContext(Dispatchers.IO) {
        val texto = c.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IOException("No se pudo abrir el archivo.")
        val filas = analizar(texto.removePrefix("﻿"))
        if (filas.size < 2) throw IOException("El archivo está vacío.")
        val cabecera = filas.first().map { it.trim().lowercase() }

        fun columna(vararg nombres: String): Int =
            nombres.firstNotNullOfOrNull { n -> cabecera.indexOfFirst { it == n }.takeIf { it >= 0 } }
                ?: nombres.firstNotNullOfOrNull { n -> cabecera.indexOfFirst { it.contains(n) }.takeIf { it >= 0 } }
                ?: -1

        val iTitulo = columna("track name", "title", "name", "título", "titulo", "canción", "cancion")
        val iArtista = columna("artist name(s)", "artist name", "artist", "artista")
        val iAlbum = columna("album name", "album", "álbum")
        val iDuracion = columna("duration (ms)", "track duration (ms)", "duration_ms")
        if (iTitulo < 0) throw IOException("No encuentro la columna del título de la canción en el CSV.")

        val entradas = filas.drop(1).mapNotNull { f ->
            val titulo = f.getOrNull(iTitulo)?.trim().orEmpty()
            if (titulo.isEmpty()) return@mapNotNull null
            Entrada(
                titulo = titulo,
                artista = f.getOrNull(iArtista)?.trim().orEmpty(),
                album = f.getOrNull(iAlbum)?.trim().orEmpty(),
                duracionMs = f.getOrNull(iDuracion)?.trim()?.toLongOrNull() ?: 0,
            )
        }
        Resultado(nombreArchivo(c, uri), entradas)
    }

    private fun nombreArchivo(c: Context, uri: Uri): String {
        val nombre = runCatching {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        return nombre?.substringBeforeLast('.')?.replace('_', ' ')?.takeIf { it.isNotBlank() } ?: "Lista importada"
    }

    /** CSV con comillas, comas y saltos de línea dentro de los campos. Detecta «;» como separador. */
    fun analizar(texto: String): List<List<String>> {
        val primeraLinea = texto.lineSequence().firstOrNull().orEmpty()
        val sep = if (primeraLinea.count { it == ';' } > primeraLinea.count { it == ',' }) ';' else ','
        val filas = ArrayList<List<String>>()
        var fila = ArrayList<String>()
        val campo = StringBuilder()
        var entreComillas = false
        var i = 0
        while (i < texto.length) {
            val ch = texto[i]
            if (entreComillas) {
                if (ch == '"') {
                    if (i + 1 < texto.length && texto[i + 1] == '"') { campo.append('"'); i++ } else entreComillas = false
                } else campo.append(ch)
            } else when (ch) {
                '"' -> entreComillas = true
                sep -> { fila.add(campo.toString()); campo.clear() }
                '\r' -> {}
                '\n' -> {
                    fila.add(campo.toString()); campo.clear()
                    if (fila.any { it.isNotEmpty() }) filas.add(fila)
                    fila = ArrayList()
                }
                else -> campo.append(ch)
            }
            i++
        }
        if (campo.isNotEmpty() || fila.isNotEmpty()) {
            fila.add(campo.toString())
            if (fila.any { it.isNotEmpty() }) filas.add(fila)
        }
        return filas
    }
}
