package com.atajosbotones.app.buscador

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Uri
import android.text.Html
import android.util.LruCache
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Búsqueda en Play Store desde el Buscador. Google no tiene una API pública para esto, así que se lee la
 * página de resultados de play.google.com (unos 200 kB comprimida) y se sacan de ella el paquete, el nombre,
 * el desarrollador, la valoración y el icono de cada app. Si Google cambia la página, no sale nada (y queda
 * la fila de siempre para abrir la búsqueda en la app de Play Store).
 *
 * Para un móvil con pocos recursos: se lee la página a trozos y se deja de leer en cuanto hay [MAXIMO]
 * apps, los resultados se guardan en memoria por si se vuelve a escribir lo mismo y los iconos son
 * pequeños (96 px).
 */
object PlayStore {

    class App(
        val paquete: String,
        val nombre: String,
        val desarrollador: String,
        val valoracion: String?,
        val icono: String?,
    )

    private const val MAXIMO = 6
    private const val AGENTE = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private val resultados = LruCache<String, List<App>>(12)
    private val iconos = LruCache<String, Bitmap>(40)

    /** Una tarjeta de resultado: enlace a la app, su icono pequeño, nombre, desarrollador y valoración. */
    private val TARJETA = Regex(
        "href=\"/store/apps/details\\?id=([\\w.]+)\"" +
            ".{0,2500}?<img src=\"(https://play-lh\\.googleusercontent\\.com/[^\"=]+)=s\\d+[^\"]*\"[^>]*alt=\"[^\"]*\"[^>]*/>" +
            "\\s*<div class=\"[^\"]*\">\\s*<div class=\"[^\"]*\">\\s*<span class=\"[^\"]*\">([^<]+)</span>" +
            ".{0,300}?<span class=\"[^\"]*\">([^<]+)</span>" +
            "(?:.{0,400}?<span class=\"[^\"]*\">(\\d+[,.]\\d)</span>)?",
        RegexOption.DOT_MATCHES_ALL,
    )

    /** La tarjeta grande de arriba cuando se busca una app por su nombre (WhatsApp al buscar «whatsapp»). */
    private val DESTACADA = Regex(
        "href=\"/store/apps/details\\?id=([\\w.]+)\" aria-label=\"[^\"]*\"" +
            ".{0,800}?<img src=\"(https://play-lh\\.googleusercontent\\.com/[^\"=]+)=s\\d+[^\"]*\"[^>]*/>" +
            "\\s*<div>\\s*<div class=\"[^\"]*\">([^<]+)</div>\\s*<div class=\"[^\"]*\">([^<]+)</div>" +
            "(?:.{0,1500}?<span aria-hidden=\"true\">(\\d+[,.]\\d)</span>)?",
        RegexOption.DOT_MATCHES_ALL,
    )

    /** Sin datos móviles (wifi, ethernet): se busca sola; con datos, solo si se pide. */
    fun redLibre(c: Context): Boolean = try {
        val cm = c.getSystemService(ConnectivityManager::class.java)
        cm?.activeNetwork != null && !cm.isActiveNetworkMetered
    } catch (_: Exception) {
        false
    }

    fun enMemoria(q: String): List<App>? = resultados.get(clave(q))

    private fun clave(q: String) = q.trim().lowercase(Locale.ROOT)

    /** Apps de Play Store para [q], o null si no se ha podido (sin conexión, Google ha cambiado la página…). */
    fun buscar(q: String): List<App>? {
        enMemoria(q)?.let { return it }
        val idioma = Locale.getDefault()
        val url = "https://play.google.com/store/search?q=" + Uri.encode(q) + "&c=apps&hl=" + idioma.language +
            "&gl=" + idioma.country.ifEmpty { "ES" }
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("User-Agent", AGENTE)
            setRequestProperty("Accept-Language", idioma.toLanguageTag())
        }
        return try {
            if (con.responseCode != 200) return null
            val apps = ArrayList<App>()
            val vistos = HashSet<String>()
            val lector = InputStreamReader(con.inputStream, Charsets.UTF_8)
            val bloque = CharArray(32 * 1024)
            val texto = StringBuilder()
            var leidos = 0
            var analizado = 0 // hasta dónde ya se han sacado tarjetas completas
            var fin = false
            while (!fin && apps.size < MAXIMO && leidos < 3_000_000) {
                val n = lector.read(bloque)
                if (n < 0) fin = true else {
                    texto.append(bloque, 0, n)
                    leidos += n
                }
                // Lo de delante es CSS y scripts: no se guarda entero en memoria.
                if (texto.indexOf("details?id=", analizado) < 0) {
                    if (texto.length > 64 * 1024) {
                        texto.delete(0, texto.length - 4096)
                        analizado = 0
                    }
                    continue
                }
                // En el orden de la página; si las dos formas empiezan en el mismo sitio, gana la destacada.
                val encontradas = (DESTACADA.findAll(texto, analizado).map { it to 0 } + TARJETA.findAll(texto, analizado).map { it to 1 })
                    .sortedWith(compareBy({ it.first.range.first }, { it.second }))
                    .map { it.first }
                for (m in encontradas) {
                    if (m.range.first < analizado) continue // se solapa con una ya leída
                    // La tarjeta puede estar cortada al final del trozo: se espera al siguiente.
                    if (!fin && m.range.last > texto.length - 3000) break
                    analizado = m.range.last + 1
                    val p = m.groupValues[1]
                    if (!vistos.add(p)) continue
                    apps += App(
                        p,
                        Html.fromHtml(m.groupValues[3], Html.FROM_HTML_MODE_LEGACY).toString(),
                        Html.fromHtml(m.groupValues[4], Html.FROM_HTML_MODE_LEGACY).toString(),
                        m.groupValues[5].ifEmpty { null },
                        m.groupValues[2] + "=s96-rw",
                    )
                    if (apps.size >= MAXIMO) break
                }
            }
            if (apps.isNotEmpty()) resultados.put(clave(q), apps)
            apps
        } catch (_: Exception) {
            null
        } finally {
            con.disconnect()
        }
    }

    fun iconoEnMemoria(url: String): Bitmap? = iconos.get(url)

    fun icono(url: String): Bitmap? {
        iconos.get(url)?.let { return it }
        return try {
            val con = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 8000
                setRequestProperty("User-Agent", AGENTE)
            }
            try {
                BitmapFactory.decodeStream(con.inputStream)?.also { iconos.put(url, it) }
            } finally {
                con.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }
}
