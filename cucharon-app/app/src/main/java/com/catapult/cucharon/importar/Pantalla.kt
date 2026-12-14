package com.catapult.cucharon.importar

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.catapult.cucharon.extraer.Texto
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Lee el texto que sale escrito en el vídeo (muchos TikTok ponen ahí los ingredientes) o en una
 * foto o captura. OCR de Google ML Kit con el modelo dentro de la app: sin conexión y gratis.
 */
object Pantalla {

    private const val MAX_FOTOGRAMAS = 150

    private val marcasDeAgua = listOf("tiktok", "capcut", "instagram", "youtube", "reels", "@", "inshot", "subscribe", "suscribete", "sigueme")

    /** Texto de los fotogramas del vídeo, sin repetir, en el orden en que aparece. */
    suspend fun leerVideo(video: File, progreso: (Float) -> Unit): List<String> = withContext(Dispatchers.IO) {
        val mmr = MediaMetadataRetriever()
        val lector = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val lineas = LinkedHashMap<String, String>()
        try {
            mmr.setDataSource(video.absolutePath)
            val duracionMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (duracionMs <= 0) return@withContext emptyList()
            // Un fotograma por segundo; en vídeos largos, repartidos para no pasar de MAX_FOTOGRAMAS.
            val paso = maxOf(1000L, duracionMs / MAX_FOTOGRAMAS)
            var t = 500L
            while (t < duracionMs) {
                coroutineContext.ensureActive()
                val foto = mmr.getScaledFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1080, 1920)
                if (foto != null) {
                    leer(lector, InputImage.fromBitmap(foto, 0)).forEach { anadir(lineas, it) }
                    foto.recycle()
                }
                progreso(t.toFloat() / duracionMs)
                t += paso
            }
        } finally {
            mmr.release()
            lector.close()
        }
        lineas.values.toList()
    }

    /** Texto de una foto o captura de pantalla. */
    suspend fun leerImagen(contexto: Context, uri: Uri): List<String> = withContext(Dispatchers.IO) {
        val lector = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val lineas = LinkedHashMap<String, String>()
            leer(lector, InputImage.fromFilePath(contexto, uri)).forEach { anadir(lineas, it) }
            lineas.values.toList()
        } finally {
            lector.close()
        }
    }

    /** Un fotograma de la mitad del vídeo, para usarlo como foto de la receta. */
    fun fotograma(video: File, destino: File): Boolean {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(video.absolutePath)
            val duracion = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val foto = mmr.getScaledFrameAtTime(duracion * 1000 / 2, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 1280) ?: return false
            destino.outputStream().use { foto.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            true
        } catch (_: Exception) {
            false
        } finally {
            mmr.release()
        }
    }

    private fun leer(lector: com.google.mlkit.vision.text.TextRecognizer, imagen: InputImage): List<String> {
        val resultado = Tasks.await(lector.process(imagen))
        // Por bloques: cada bloque suele ser un rótulo («200 g harina»); sus líneas van seguidas.
        return resultado.textBlocks.flatMap { b -> b.lines.map { it.text.trim() } }
    }

    private fun anadir(lineas: LinkedHashMap<String, String>, linea: String) {
        val n = Texto.normalizar(linea)
        if (n.count { it.isLetter() } < 3) return
        if (marcasDeAgua.any { it in n }) return
        val clave = n.filter { it.isLetterOrDigit() }
        if (clave.length < 3 || lineas.containsKey(clave)) return
        // El mismo rótulo leído un poco distinto en otro fotograma (una letra de más o de menos).
        if (lineas.keys.any { parecidas(it, clave) }) return
        lineas[clave] = linea
    }

    private fun parecidas(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 2 || a.length < 8) return false
        var distintos = 0
        val corta = if (a.length <= b.length) a else b
        val larga = if (a.length <= b.length) b else a
        var i = 0; var j = 0
        while (i < corta.length && j < larga.length) {
            if (corta[i] == larga[j]) { i++; j++ } else {
                distintos++
                if (distintos > 2) return false
                if (corta.length < larga.length) j++ else { i++; j++ }
            }
        }
        return distintos + (larga.length - j) + (corta.length - i) <= 2
    }
}
