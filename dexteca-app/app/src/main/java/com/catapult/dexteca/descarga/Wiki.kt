package com.catapult.dexteca.descarga

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Acceso a la API de WikiDex (MediaWiki). WikiDex corta con «429 Too Many Requests» si se le piden
 * páginas muy seguidas, así que todas las peticiones pasan por aquí, una cada [PAUSA_MS] como mínimo,
 * y si aun así llega un 429 se espera lo que diga «Retry-After».
 */
object Wiki {
    const val API = "https://www.wikidex.net/api.php"
    const val WEB = "https://www.wikidex.net/wiki/"
    private const val AGENTE = "Mozilla/5.0 (lector personal sin conexion)"
    private const val PAUSA_MS = 1100L

    private val turno = Mutex()
    private var ultima = 0L

    /** Página ya leída de la API. */
    class Pagina(val id: Long, val titulo: String, val revision: Long, val html: String, val categorias: List<String>)

    suspend fun api(parametros: Map<String, String>): JSONObject = turno.withLock {
        val todos = parametros + mapOf("format" to "json", "formatversion" to "2")
        val url = API + "?" + todos.entries.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
        var ultimoFallo: Exception? = null
        repeat(8) { intento ->
            val falta = ultima + PAUSA_MS - System.currentTimeMillis()
            if (falta > 0) delay(falta)
            ultima = System.currentTimeMillis()
            try {
                val respuesta = withContext(Dispatchers.IO) {
                    val c = URL(url).openConnection() as HttpURLConnection
                    c.setRequestProperty("User-Agent", AGENTE)
                    c.connectTimeout = 20_000
                    c.readTimeout = 60_000
                    try {
                        val codigo = c.responseCode
                        if (codigo == 429 || codigo >= 500) {
                            val espera = c.getHeaderField("Retry-After")?.toLongOrNull() ?: (10L * (intento + 1))
                            Respuesta(null, espera)
                        } else if (codigo != 200) {
                            throw IOException("WikiDex respondió $codigo")
                        } else {
                            Respuesta(c.inputStream.bufferedReader().use { it.readText() }, 0)
                        }
                    } finally { c.disconnect() }
                }
                if (respuesta.texto != null) {
                    val json = JSONObject(respuesta.texto)
                    json.optJSONObject("error")?.let { e ->
                        // Una página que ya no existe no se reintenta.
                        if (e.optString("code") in setOf("missingtitle", "nosuchpageid")) throw PaginaInexistente()
                        throw IOException("WikiDex: " + e.optString("info"))
                    }
                    return@withLock json
                }
                delay((respuesta.espera + 1) * 1000)
            } catch (e: PaginaInexistente) {
                throw e
            } catch (e: IOException) {
                ultimoFallo = e
                delay(5_000L * (intento + 1))
            }
        }
        throw IOException("WikiDex no responde", ultimoFallo)
    }

    private class Respuesta(val texto: String?, val espera: Long)
    class PaginaInexistente : IOException("La página no existe")

    /** Contenido de una página, por número o por título (siguiendo redirecciones). */
    suspend fun pagina(id: Long? = null, titulo: String? = null): Pagina {
        val p = mutableMapOf(
            "action" to "parse", "prop" to "text|categories|revid", "disableeditsection" to "1",
            "disabletoc" to "1", "disablelimitreport" to "1", "redirects" to "1",
        )
        if (id != null) p["pageid"] = id.toString() else p["page"] = titulo ?: error("Falta la página")
        val r = api(p).getJSONObject("parse")
        val cats = r.optJSONArray("categories")
        return Pagina(
            id = r.getLong("pageid"),
            titulo = r.getString("title"),
            revision = r.optLong("revid"),
            html = r.getString("text"),
            categorias = buildList {
                if (cats != null) for (i in 0 until cats.length()) add(cats.getJSONObject(i).getString("category"))
            },
        )
    }

    /** Recorre una lista de la API siguiendo «continue» hasta el final. */
    suspend fun recorrer(parametros: Map<String, String>, alLeer: (JSONObject) -> Unit) {
        var p = parametros
        while (true) {
            val r = api(p)
            alLeer(r)
            val sigue = r.optJSONObject("continue") ?: break
            p = parametros + sigue.keys().asSequence().associateWith { sigue.getString(it) }
        }
    }

    /** Descarga una imagen a [destino]. Devuelve false si no existe (404) y lanza IOException si falla la red. */
    fun bajarImagen(url: String, destino: File): Boolean {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", AGENTE)
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        try {
            val codigo = c.responseCode
            if (codigo in 400..499) return false
            if (codigo != 200) throw IOException("Imagen: $codigo")
            val temporal = File(destino.path + ".parte")
            c.inputStream.use { entrada -> temporal.outputStream().use { entrada.copyTo(it) } }
            if (!temporal.renameTo(destino)) throw IOException("No se pudo guardar la imagen")
            return true
        } finally { c.disconnect() }
    }
}
