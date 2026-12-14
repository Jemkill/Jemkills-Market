package com.catapult.cucharon.importar

import com.catapult.cucharon.extraer.Texto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Busca en internet (DuckDuckGo, sin cuenta) recetas con el mismo nombre y se queda con las páginas
 * que traen la receta en formato estándar (ver [WebReceta]). Para cuando el vídeo no da para más.
 */
object BuscadorWeb {

    private val resultado = Regex("""class="result__a"[^>]*href="([^"]+)"""")
    private val vacias = setOf(
        "receta", "recetas", "de", "la", "el", "los", "las", "con", "y", "en", "a", "al", "del", "facil", "faciles",
        "rapida", "rapido", "casera", "casero", "mejor", "como", "hacer", "para", "sin", "un", "una", "minutos",
        "perfecta", "perfecto", "deliciosa", "delicioso", "super", "muy", "mi", "tu", "receta", "the", "recipe", "best",
    )

    suspend fun buscar(titulo: String, cuantas: Int = 6): List<WebReceta.Encontrada> = coroutineScope {
        val consulta = Texto.sinEmojis(titulo).replace(Regex("[#@]\\S+"), " ").trim()
        if (consulta.length < 3) return@coroutineScope emptyList()
        val enlaces = withContext(Dispatchers.IO) { resultados("$consulta receta") }
            .filter { WebReceta.enlaces(it).isNotEmpty() } // fuera redes sociales y tiendas
            .take(cuantas + 2)
        enlaces.map { async(Dispatchers.IO) { runCatching { WebReceta.buscar(it) }.getOrNull() } }
            .awaitAll().filterNotNull().take(cuantas)
    }

    private fun resultados(consulta: String): List<String> {
        val url = "https://html.duckduckgo.com/html/?kl=es-es&q=" + URLEncoder.encode(consulta, "UTF-8")
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15_000
        con.readTimeout = 20_000
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
        con.setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
        val html = con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        return resultado.findAll(html).mapNotNull { m ->
            val href = m.groupValues[1].replace("&amp;", "&")
            // Los enlaces vienen como //duckduckgo.com/l/?uddg=<dirección codificada>
            val real = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)?.let { URLDecoder.decode(it, "UTF-8") } ?: href
            real.takeIf { it.startsWith("http") && "duckduckgo.com" !in it }
        }.distinct().toList()
    }

    /** ¿Es el mismo plato? Comparte al menos la mitad de las palabras importantes del título. */
    fun mismoPlato(tituloVideo: String, tituloWeb: String): Boolean {
        fun claves(s: String) = Texto.palabras(s).filter { it.length > 2 && it !in vacias && it.toIntOrNull() == null }.toSet()
        val a = claves(tituloVideo)
        val b = claves(tituloWeb)
        if (a.isEmpty() || b.isEmpty()) return false
        val comunes = a.count { x -> b.any { y -> y.startsWith(x.take(5)) || x.startsWith(y.take(5)) } }
        return comunes * 2 >= a.size
    }
}
