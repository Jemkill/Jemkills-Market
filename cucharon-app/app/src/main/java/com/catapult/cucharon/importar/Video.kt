package com.catapult.cucharon.importar

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Todo lo que se saca del vídeo con yt-dlp (el mismo programa que usan los descargadores buenos;
 * entiende TikTok, YouTube, Instagram, Facebook, X, Pinterest... y cientos de webs más).
 */
object Video {

    private const val TAG = "Video"
    private val listo = CompletableDeferred<Unit>()

    /** Prepara Python y ffmpeg (la primera vez tarda unos segundos en descomprimirse). */
    fun iniciar(contexto: Context) {
        thread(name = "iniciar-ytdlp") {
            try {
                YoutubeDL.getInstance().init(contexto)
                FFmpeg.getInstance().init(contexto)
                listo.complete(Unit)
            } catch (e: Throwable) {
                Log.e(TAG, "No se pudo preparar yt-dlp", e)
                listo.completeExceptionally(e)
            }
        }
    }

    suspend fun esperar() = listo.await()

    data class Subtitulo(val idioma: String, val automatico: Boolean, val lineas: List<String>)

    data class Info(
        val id: String,
        val titulo: String,
        val descripcion: String,
        val autor: String,
        val miniatura: String,
        val duracion: Int,
        val urlWeb: String,
        val plataforma: String,
        val capitulos: List<String>,
        val subtitulo: Subtitulo?,
    )

    /** Descripción, datos y subtítulos (sin bajar el vídeo). */
    suspend fun leerInfo(url: String, carpeta: File, conSubtitulos: Boolean): Info = withContext(Dispatchers.IO) {
        esperar()
        carpeta.mkdirs()
        fun peticion(subs: Boolean) = YoutubeDLRequest(url).apply {
            addOption("--skip-download")
            addOption("--write-info-json")
            addOption("--no-playlist")
            addOption("-o", "${carpeta.absolutePath}/v.%(ext)s")
            if (subs) {
                addOption("--write-subs")
                addOption("--write-auto-subs")
                addOption("--sub-langs", "es.*,spa.*,en.*,eng.*")
                addOption("--sub-format", "vtt/srt/json3/best")
            }
        }
        try {
            YoutubeDL.getInstance().execute(peticion(conSubtitulos))
        } catch (e: Exception) {
            // A veces fallan solo los subtítulos (YouTube da 429): se reintenta sin ellos.
            if (!conSubtitulos) throw e
            Log.w(TAG, "Fallo con subtítulos, reintento sin ellos", e)
            YoutubeDL.getInstance().execute(peticion(false))
        }
        val json = carpeta.listFiles { f -> f.name.endsWith(".info.json") }?.firstOrNull()
            ?: error("yt-dlp no devolvió información del vídeo")
        val o = JSONObject(json.readText())
        val manuales = o.optJSONObject("subtitles")?.keys()?.asSequence()?.toSet().orEmpty()
        val capitulos = o.optJSONArray("chapters")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("title") } }.orEmpty()
        Info(
            id = o.optString("id"),
            titulo = o.optString("title"),
            descripcion = o.optString("description").takeUnless { it == "null" }.orEmpty(),
            autor = listOf("uploader", "channel", "creator", "uploader_id").map { o.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty(),
            miniatura = o.optString("thumbnail"),
            duracion = o.optDouble("duration", 0.0).toInt(),
            urlWeb = o.optString("webpage_url").ifBlank { url },
            plataforma = o.optString("extractor_key").ifBlank { o.optString("extractor") },
            capitulos = capitulos.filter { it.isNotBlank() },
            subtitulo = elegirSubtitulo(carpeta, manuales),
        )
    }

    private val extensionesSubs = setOf("vtt", "srt", "json3", "ttml", "srv1", "srv2", "srv3", "xml")

    /** Mejor subtítulo: escrito a mano en español > automático en español > inglés. */
    private fun elegirSubtitulo(carpeta: File, manuales: Set<String>): Subtitulo? {
        val archivos = carpeta.listFiles().orEmpty().filter { it.extension in extensionesSubs && it.name.startsWith("v.") }
        if (archivos.isEmpty()) return null
        fun idioma(f: File) = f.name.removePrefix("v.").substringBeforeLast('.')
        fun puntos(f: File): Int {
            val id = idioma(f).lowercase()
            val manual = idioma(f) in manuales
            val espanol = id.startsWith("es") || id.startsWith("spa")
            return (if (espanol) 100 else 0) + (if (manual) 50 else 0) + (if (id.endsWith("-orig")) 10 else 0) +
                (if (id == "es" || id == "es-es" || id == "spa-es") 5 else 0)
        }
        for (f in archivos.sortedByDescending(::puntos)) {
            val lineas = try { Subtitulos.aLineas(f.readText(), f.extension) } catch (_: Exception) { emptyList() }
            if (lineas.isNotEmpty()) return Subtitulo(idioma(f), idioma(f) !in manuales, lineas)
        }
        return null
    }

    /**
     * Comentarios fijados o escritos por el propio autor (muchos ponen ahí la receta).
     * Con límite de tiempo: en vídeos con miles de comentarios yt-dlp tardaría muchísimo.
     */
    suspend fun leerComentarios(url: String, carpeta: File, limiteMs: Long = 45_000): List<String> = coroutineScope {
        esperar()
        carpeta.mkdirs()
        val proceso = "comentarios-" + UUID.randomUUID()
        val trabajo = async(Dispatchers.IO) {
            val r = YoutubeDLRequest(url).apply {
                addOption("--skip-download")
                addOption("--write-comments")
                addOption("--write-info-json")
                addOption("--no-playlist")
                addOption("--extractor-args", "youtube:max_comments=150,150,0,0;comment_sort=top")
                addOption("-o", "${carpeta.absolutePath}/c.%(ext)s")
            }
            YoutubeDL.getInstance().execute(r, proceso) { _, _, _ -> }
        }
        val hecho = withTimeoutOrNull(limiteMs) { runCatching { trabajo.await() } }
        if (hecho == null) {
            runCatching { YoutubeDL.getInstance().destroyProcessById(proceso) }
            trabajo.cancel()
            return@coroutineScope emptyList()
        }
        val json = File(carpeta, "c.info.json").takeIf { it.exists() } ?: return@coroutineScope emptyList()
        val comentarios = JSONObject(json.readText()).optJSONArray("comments") ?: return@coroutineScope emptyList()
        (0 until comentarios.length()).mapNotNull { comentarios.optJSONObject(it) }
            .filter { it.optBoolean("author_is_uploader") || it.optBoolean("is_pinned") }
            .map { it.optString("text") }
            .filter { it.isNotBlank() }
    }

    data class Medios(val video: File?, val audio: File?)

    /**
     * Baja el vídeo (para leer el texto en pantalla) y/o el audio en WAV de 16 kHz mono (para
     * transcribirlo). Sirve también para un archivo del móvil, con su ruta como `file://`.
     */
    suspend fun descargar(
        url: String, carpeta: File, audio: Boolean, video: Boolean, alto: Int = 720, progreso: (Float) -> Unit,
    ): Medios = withContext(Dispatchers.IO) {
        esperar()
        carpeta.mkdirs()
        val r = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            if (url.startsWith("file:")) addOption("--enable-file-urls")
            addOption("-o", "${carpeta.absolutePath}/m.%(ext)s")
            if (video) {
                // Hasta [alto] (720p) y en H.264, que el móvil decodifica seguro para sacar fotogramas.
                addOption("-f", "bv*[height<=$alto][vcodec^=avc]+ba/b[height<=$alto]/bv*[height<=$alto]+ba/b/bv*+ba")
                addOption("--merge-output-format", "mp4")
            } else {
                addOption("-f", "ba/b")
            }
            if (audio) {
                addOption("-x")
                addOption("--audio-format", "wav")
                addOption("--postprocessor-args", "ffmpeg:-ar 16000 -ac 1")
                if (video) addOption("-k")
            }
        }
        YoutubeDL.getInstance().execute(r, "medios-" + UUID.randomUUID()) { p, _, _ ->
            if (p >= 0) progreso(p / 100f)
        }
        val archivos = carpeta.listFiles().orEmpty().filter { it.name.startsWith("m.") }
        val wav = archivos.firstOrNull { it.extension == "wav" }
        val vid = archivos.filter { it.extension in setOf("mp4", "webm", "mkv", "mov") }
            .maxByOrNull { if (it.name == "m.mp4") Long.MAX_VALUE else it.length() }
        Medios(video = if (video) vid else null, audio = if (audio) wav else null)
    }

    fun version(contexto: Context): String? = runCatching { YoutubeDL.getInstance().version(contexto) }.getOrNull()

    /** Actualiza yt-dlp: hace falta cuando TikTok o YouTube cambian algo y deja de leer vídeos. */
    suspend fun actualizar(contexto: Context): String = withContext(Dispatchers.IO) {
        esperar()
        val estado = YoutubeDL.getInstance().updateYoutubeDL(contexto)
        "$estado".replace("_", " ").lowercase()
    }
}
