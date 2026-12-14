package com.catapult.cucharon.importar

import android.text.Html
import com.catapult.cucharon.extraer.Extraida
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL

/**
 * Muchos cocineros de YouTube enlazan la receta completa en su web. Casi todas las webs de recetas
 * llevan la receta en datos estructurados (schema.org «Recipe», en JSON-LD): de ahí sale exacta,
 * con cantidades y pasos tal y como los escribió el autor.
 */
object WebReceta {

    data class Encontrada(val url: String, val receta: Extraida, val imagen: String, val autor: String)

    private val noRecetas = listOf(
        "instagram.", "tiktok.", "youtube.", "youtu.be", "facebook.", "fb.", "twitter.", "x.com", "threads.",
        "amazon.", "amzn.", "spotify.", "patreon.", "pinterest.", "twitch.", "discord.", "whatsapp.", "wa.me",
        "t.me", "telegram.", "paypal.", "onlyfans.", "linkedin.", "apple.com", "google.com", "goo.gl/maps",
    )

    private val enlace = Regex("https?://[^\\s<>\"')\\]]+")

    /** Enlaces del texto que podrían ser la web de la receta (los de redes sociales y tiendas no). */
    fun enlaces(texto: String): List<String> =
        enlace.findAll(texto).map { it.value.trimEnd('.', ',', ';', '!') }
            .filter { url -> noRecetas.none { url.lowercase().contains(it) } }
            .distinct().take(4).toList()

    suspend fun buscar(url: String): Encontrada? = withContext(Dispatchers.IO) {
        val html = try { descargar(url) } catch (_: Exception) { return@withContext null }
        val bloques = Regex(
            "<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        ).findAll(html).map { it.groupValues[1].trim() }
        for (bloque in bloques) {
            val raiz = try { JSONTokener(bloque).nextValue() } catch (_: Exception) { continue }
            val receta = buscarReceta(raiz) ?: continue
            val extraida = aExtraida(receta)
            if (extraida.ingredientes.isNotEmpty() || extraida.pasos.isNotEmpty()) {
                return@withContext Encontrada(url, extraida, imagen(receta.opt("image")), autor(receta.opt("author")))
            }
        }
        null
    }

    private fun descargar(url: String): String {
        val con = URL(url).openConnection() as HttpURLConnection
        con.instanceFollowRedirects = true
        con.connectTimeout = 15_000
        con.readTimeout = 20_000
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
        con.setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
        return con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun buscarReceta(v: Any?): JSONObject? = when (v) {
        is JSONArray -> (0 until v.length()).firstNotNullOfOrNull { buscarReceta(v.opt(it)) }
        is JSONObject -> when {
            esReceta(v) -> v
            v.has("@graph") -> buscarReceta(v.opt("@graph"))
            v.has("mainEntity") -> buscarReceta(v.opt("mainEntity"))
            else -> null
        }
        else -> null
    }

    private fun esReceta(o: JSONObject): Boolean = when (val t = o.opt("@type")) {
        is String -> t.equals("Recipe", true)
        is JSONArray -> (0 until t.length()).any { t.optString(it).equals("Recipe", true) }
        else -> false
    }

    private fun aExtraida(o: JSONObject): Extraida {
        val ingredientes = textos(o.opt("recipeIngredient") ?: o.opt("ingredients")).map(::limpiar).filter { it.isNotBlank() }
        val pasos = mutableListOf<String>()
        recogerPasos(o.opt("recipeInstructions"), pasos)
        return Extraida(
            titulo = limpiar(o.optString("name")),
            raciones = textos(o.opt("recipeYield")).firstOrNull()?.let(::limpiar).orEmpty(),
            tiempo = duracion(o.optString("totalTime").ifBlank { o.optString("cookTime") }),
            ingredientes = ingredientes,
            pasos = pasos.map(::limpiar).filter { it.isNotBlank() },
            notas = limpiar(o.optString("description")).take(400),
        )
    }

    private fun recogerPasos(v: Any?, salida: MutableList<String>) {
        when (v) {
            is String -> salida += limpiar(v).split(Regex("\\n+|(?<=\\.)\\s+(?=\\d+\\.)")).filter { it.isNotBlank() }
            is JSONArray -> for (i in 0 until v.length()) recogerPasos(v.opt(i), salida)
            is JSONObject -> when {
                v.has("itemListElement") -> {
                    v.optString("name").takeIf { it.isNotBlank() }?.let { salida += "— ${limpiar(it)} —" }
                    recogerPasos(v.opt("itemListElement"), salida)
                }
                v.has("text") -> salida += v.optString("text")
                v.has("name") -> salida += v.optString("name")
            }
        }
    }

    private fun textos(v: Any?): List<String> = when (v) {
        is String -> listOf(v)
        is Number -> listOf(v.toString())
        is JSONArray -> (0 until v.length()).flatMap { textos(v.opt(it)) }
        is JSONObject -> listOfNotNull(v.optString("text").ifBlank { v.optString("name") }.takeIf { it.isNotBlank() })
        else -> emptyList()
    }

    private fun imagen(v: Any?): String = when (v) {
        is String -> v
        is JSONArray -> if (v.length() > 0) imagen(v.opt(0)) else ""
        is JSONObject -> v.optString("url")
        else -> ""
    }

    private fun autor(v: Any?): String = when (v) {
        is String -> v
        is JSONArray -> if (v.length() > 0) autor(v.opt(0)) else ""
        is JSONObject -> v.optString("name")
        else -> ""
    }

    /** «PT1H30M» → «1 h 30 min». */
    private fun duracion(iso: String): String {
        val m = Regex("P(?:\\d+D)?T?(?:(\\d+)H)?(?:(\\d+)M)?").find(iso) ?: return ""
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        return listOfNotNull(h.takeIf { it > 0 }?.let { "$it h" }, min.takeIf { it > 0 }?.let { "$it min" }).joinToString(" ")
    }

    private fun limpiar(s: String): String =
        Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("[ \\t\\u00A0]+"), " ").trim()
}
