package com.atajosbotones.app.lanzadera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Xml
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Las noticias de la pantalla −1, de Google Noticias (RSS, sin cuenta). El RSS no trae fotos y sus enlaces van
 * cifrados: para cada noticia se pide a Google el enlace de verdad (lo mismo que hace su web al pulsarla), de la
 * página se saca la foto (`og:image`) y se guarda pequeña en la caché. Todo solo al abrir la pantalla −1.
 */
object Noticias {
    data class Noticia(
        val titulo: String,
        val fuente: String,
        val enlace: String,
        val fecha: Long,
        val tema: String,
        val url: String = "",
        val imagen: String = "",
    ) {
        fun json(): JSONObject = JSONObject().put("t", titulo).put("f", fuente).put("e", enlace).put("d", fecha)
            .put("m", tema).put("u", url).put("i", imagen)

        companion object {
            fun de(o: JSONObject) = Noticia(
                o.optString("t"), o.optString("f"), o.optString("e"), o.optLong("d"), o.optString("m"),
                o.optString("u"), o.optString("i"),
            )
        }
    }

    const val PORTADA = "Portada"

    /** Intereses que se ofrecen de serie en el apartado de Catapult. */
    val SUGERIDOS = listOf(
        "Tecnología", "Videojuegos", "Pokémon", "Nintendo", "Android", "Xiaomi", "Ciencia", "Espacio", "Deportes",
        "Fútbol", "Fórmula 1", "Baloncesto", "Economía", "Cine", "Series", "Música", "Anime", "Salud", "Motor",
        "Viajes", "Cocina", "Internacional", "España", "Santander", "Cantabria",
    )

    private fun sp(c: Context) = c.getSharedPreferences("menos_uno", Context.MODE_PRIVATE)

    fun temas(c: Context): List<String> =
        (sp(c).getString("temas", null) ?: PORTADA).split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun ponerTemas(c: Context, l: List<String>) = sp(c).edit {
        putString("temas", l.distinct().joinToString(","))
        putLong("noticias_hora", 0)
    }

    fun guardadas(c: Context): List<Noticia> = try {
        val a = JSONArray(sp(c).getString("noticias", "[]"))
        (0 until a.length()).map { Noticia.de(a.getJSONObject(it)) }
    } catch (_: Exception) {
        emptyList()
    }

    fun guardar(c: Context, l: List<Noticia>) = sp(c).edit {
        putString("noticias", JSONArray().also { a -> l.forEach { a.put(it.json()) } }.toString())
    }

    fun hora(c: Context) = sp(c).getLong("noticias_hora", 0)
    fun marcarHora(c: Context) = sp(c).edit { putLong("noticias_hora", System.currentTimeMillis()) }

    // ------------------------------------------------------------------ RSS

    /** Bloquea: las de todos los intereses, mezcladas por fecha. null si no hay conexión. */
    fun descargar(c: Context): List<Noticia>? {
        val lista = temas(c)
        val todas = mutableListOf<Noticia>()
        var alguna = false
        for (t in lista) {
            try {
                todas += rss(t).take(if (lista.size == 1) 15 else maxOf(4, 24 / lista.size))
                alguna = true
            } catch (_: Exception) {
            }
        }
        if (!alguna) return null
        // Las fotos ya buscadas antes se aprovechan.
        val antes = guardadas(c).associateBy { it.enlace }
        return todas.distinctBy { it.titulo }.sortedByDescending { it.fecha }.take(20)
            .map { n -> antes[n.enlace]?.let { v -> n.copy(url = v.url, imagen = v.imagen) } ?: n }
    }

    private fun abrir(url: String, post: String? = null): HttpURLConnection {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 8_000
        con.readTimeout = 8_000
        con.instanceFollowRedirects = true
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36")
        con.setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
        if (post != null) {
            con.requestMethod = "POST"
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
            con.outputStream.use { it.write(post.toByteArray()) }
        }
        return con
    }

    /** Google ha dicho «demasiadas peticiones» (429): no seguir con las fotos hasta la próxima vez. */
    class LimiteGoogle : Exception()

    private fun texto(url: String, post: String? = null, maximo: Int = 400_000): String {
        val con = abrir(url, post)
        if (con.responseCode == 429 && url.contains("news.google.com")) {
            con.disconnect()
            throw LimiteGoogle()
        }
        return try {
            con.inputStream.use { ent ->
                val buf = java.io.ByteArrayOutputStream()
                val b = ByteArray(16_384)
                while (buf.size() < maximo) {
                    val n = ent.read(b)
                    if (n < 0) break
                    buf.write(b, 0, n)
                }
                buf.toString("UTF-8")
            }
        } finally {
            con.disconnect()
        }
    }

    private fun rss(tema: String): List<Noticia> {
        val sufijo = "hl=es&gl=ES&ceid=ES:es"
        val url = if (tema.equals(PORTADA, ignoreCase = true)) "https://news.google.com/rss?$sufijo"
        else "https://news.google.com/rss/search?q=" + Uri.encode("$tema when:3d") + "&$sufijo"
        val p = Xml.newPullParser()
        p.setInput(java.io.StringReader(texto(url)))
        val formato = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH)
        val r = mutableListOf<Noticia>()
        var dentro = false
        var titulo = ""
        var enlace = ""
        var fuente = ""
        var fecha = 0L
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "item" -> {
                        dentro = true
                        titulo = ""; enlace = ""; fuente = ""; fecha = 0L
                    }
                    "title" -> if (dentro) titulo = p.nextText()
                    "link" -> if (dentro) enlace = p.nextText()
                    "source" -> if (dentro) fuente = p.nextText()
                    "pubDate" -> if (dentro) fecha = try {
                        formato.parse(p.nextText())?.time ?: 0L
                    } catch (_: Exception) {
                        0L
                    }
                }
                XmlPullParser.END_TAG -> if (p.name == "item" && dentro) {
                    dentro = false
                    val limpio = if (fuente.isNotEmpty() && titulo.endsWith(" - $fuente")) titulo.removeSuffix(" - $fuente") else titulo
                    if (limpio.isNotBlank() && enlace.isNotBlank()) r += Noticia(limpio, fuente, enlace, fecha, tema)
                }
            }
            ev = p.next()
        }
        return r
    }

    // ------------------------------------------------------------------ enlace real y foto

    /** Bloquea: busca el enlace de verdad y la foto de la noticia (si no los tiene ya). */
    fun completar(c: Context, n: Noticia): Noticia {
        if (n.imagen.isNotEmpty() && File(n.imagen).exists()) return n
        val url = n.url.ifEmpty {
            try {
                real(n.enlace)
            } catch (e: LimiteGoogle) {
                throw e
            } catch (_: Exception) {
                null
            } ?: return n
        }
        val img = try {
            foto(c, url)
        } catch (_: Exception) {
            null
        }
        return n.copy(url = url, imagen = img ?: "")
    }

    /** Lo que hace la web de Google Noticias al pulsar una noticia (el «batchexecute» con «garturlreq»). */
    private fun real(enlace: String): String? {
        val id = Regex("""/articles/([^?]+)""").find(enlace)?.groupValues?.get(1) ?: return null
        // La firma va al final de una página de ~600 KB (se baja comprimida, ~10 veces menos): hay que leerla entera.
        val pagina = texto("https://news.google.com/rss/articles/$id", maximo = 1_500_000)
        val firma = Regex("""data-n-a-sg="([^"]+)"""").find(pagina)?.groupValues?.get(1) ?: return null
        val hora = Regex("""data-n-a-ts="([^"]+)"""").find(pagina)?.groupValues?.get(1) ?: return null
        val interior = "[\"garturlreq\",[[\"X\",\"X\",[\"X\",\"X\"],null,null,1,1,\"US:en\",null,1,null,null,null,null,null,0,1]," +
            "\"X\",\"X\",1,[1,1,1],1,1,null,0,0,null,0],\"$id\",$hora,\"$firma\"]"
        val freq = JSONArray().put(JSONArray().put(JSONArray().put("Fbv4je").put(interior).put(JSONObject.NULL).put("generic"))).toString()
        val r = texto(
            "https://news.google.com/_/DotsSplashUi/data/batchexecute",
            post = "f.req=" + URLEncoder.encode(freq, "UTF-8"),
            maximo = 50_000,
        )
        return Regex("""garturlres\\?",\\?"(https?://[^"\\]+)""").find(r)?.groupValues?.get(1)
    }

    private fun foto(c: Context, url: String): String? {
        val html = texto(url, maximo = 300_000)
        val meta = Regex("""<meta[^>]+>""", RegexOption.IGNORE_CASE).findAll(html).map { it.value }
        val img = meta.firstNotNullOfOrNull { m ->
            val es = Regex("""(property|name)\s*=\s*["'](og:image|twitter:image)(:src)?["']""", RegexOption.IGNORE_CASE).containsMatchIn(m)
            if (es) Regex("""content\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(m)?.groupValues?.get(1) else null
        }?.replace("&amp;", "&") ?: return null
        val absoluta = if (img.startsWith("//")) "https:$img" else if (img.startsWith("/")) Uri.parse(url).let { "${it.scheme}://${it.host}$img" } else img
        val dir = File(c.cacheDir, "noticias").apply { mkdirs() }
        val f = File(dir, Integer.toHexString(absoluta.hashCode()) + ".jpg")
        if (f.exists()) return f.path
        val con = abrir(absoluta)
        val bytes = try {
            con.inputStream.use { it.readBytes() }
        } finally {
            con.disconnect()
        }
        // Pequeña: como mucho 640 px de ancho (lo que ocupa en pantalla).
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var muestra = 1
        while (o.outWidth / (muestra * 2) >= 640) muestra *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = muestra }) ?: return null
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        bmp.recycle()
        limpiar(dir)
        return f.path
    }

    /** Que la caché de fotos no crezca: se quedan las 60 más nuevas. */
    private fun limpiar(dir: File) {
        val l = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        l.drop(60).forEach { it.delete() }
    }
}
