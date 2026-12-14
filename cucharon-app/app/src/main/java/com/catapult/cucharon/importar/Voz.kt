package com.catapult.cucharon.importar

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

/**
 * Transcribe el audio del vídeo sin conexión y gratis con Vosk. El modelo de español (~40 MB)
 * se descarga la primera vez que hace falta.
 */
object Voz {

    const val MODELO = "vosk-model-small-es-0.42"
    private const val URL_MODELO = "https://alphacephei.com/vosk/models/$MODELO.zip"
    const val TAMANO_MB = 40

    private fun base(contexto: Context) = File(contexto.filesDir, "vosk")
    private fun carpetaModelo(contexto: Context) = File(base(contexto), MODELO)

    fun modeloListo(contexto: Context): Boolean = File(carpetaModelo(contexto), "am").isDirectory

    fun borrarModelo(contexto: Context) {
        base(contexto).deleteRecursively()
    }

    suspend fun descargarModelo(contexto: Context, progreso: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val destino = base(contexto)
        val zip = File(contexto.cacheDir, "$MODELO.zip")
        val con = URL(URL_MODELO).openConnection() as HttpURLConnection
        con.connectTimeout = 20_000
        con.readTimeout = 30_000
        val total = con.contentLengthLong.takeIf { it > 0 } ?: (TAMANO_MB * 1_000_000L)
        con.inputStream.use { entrada ->
            zip.outputStream().use { salida ->
                val buf = ByteArray(64 * 1024)
                var leidos = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val n = entrada.read(buf)
                    if (n < 0) break
                    salida.write(buf, 0, n)
                    leidos += n
                    progreso((leidos.toFloat() / total).coerceAtMost(1f))
                }
            }
        }
        destino.deleteRecursively()
        destino.mkdirs()
        val raiz = destino.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val f = File(destino, e.name)
                if (!f.canonicalPath.startsWith(raiz)) continue // nada fuera de la carpeta
                if (e.isDirectory) f.mkdirs() else {
                    f.parentFile?.mkdirs()
                    f.outputStream().use { z.copyTo(it) }
                }
            }
        }
        zip.delete()
        check(modeloListo(contexto)) { "El modelo de voz descargado no está completo" }
    }

    /**
     * Transcribe un WAV PCM de 16 bits (yt-dlp lo deja en 16 kHz mono). Devuelve las frases tal y
     * como las corta el reconocedor en las pausas.
     */
    suspend fun transcribir(contexto: Context, wav: File, progreso: (Float) -> Unit): List<String> = withContext(Dispatchers.IO) {
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        val (frecuencia, inicioDatos) = cabeceraWav(wav)
        val frases = mutableListOf<String>()
        val modelo = Model(carpetaModelo(contexto).absolutePath)
        try {
            val rec = Recognizer(modelo, frecuencia.toFloat())
            try {
                wav.inputStream().buffered().use { entrada ->
                    entrada.skip(inicioDatos)
                    val total = (wav.length() - inicioDatos).coerceAtLeast(1)
                    val buf = ByteArray(8192)
                    var leidos = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = entrada.read(buf)
                        if (n <= 0) break
                        leidos += n
                        if (rec.acceptWaveForm(buf, n)) texto(rec.result)?.let { frases += it }
                        progreso((leidos.toFloat() / total).coerceAtMost(1f))
                    }
                }
                texto(rec.finalResult)?.let { frases += it }
            } finally {
                rec.close()
            }
        } finally {
            modelo.close()
        }
        frases
    }

    private fun texto(json: String): String? =
        runCatching { JSONObject(json).optString("text") }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    /** Frecuencia de muestreo y posición donde empiezan los datos de audio. */
    fun cabeceraWav(wav: File): Pair<Int, Long> {
        RandomAccessFile(wav, "r").use { f ->
            val buf = ByteArray(4)
            f.readFully(buf)
            if (String(buf) != "RIFF") return 16000 to 44L
            f.seek(12)
            var frecuencia = 16000
            while (f.filePointer < f.length() - 8) {
                f.readFully(buf)
                val id = String(buf)
                val tam = Integer.reverseBytes(f.readInt()).toLong() and 0xFFFFFFFFL
                when (id) {
                    "fmt " -> {
                        val inicio = f.filePointer
                        f.skipBytes(4)
                        frecuencia = Integer.reverseBytes(f.readInt())
                        f.seek(inicio + tam)
                    }
                    "data" -> return frecuencia to f.filePointer
                    else -> f.seek(f.filePointer + tam + (tam and 1))
                }
            }
            return frecuencia to 44L
        }
    }
}
