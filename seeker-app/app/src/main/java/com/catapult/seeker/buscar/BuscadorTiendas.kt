package com.catapult.seeker.buscar

import android.util.Base64
import android.util.Log
import com.catapult.seeker.datos.Oferta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URL
import java.net.URLEncoder

/**
 * Busca el producto en las tiendas fiables sin ninguna cuenta. Se pregunta directamente al buscador de
 * las tiendas que lo permiten (Amazon, MediaMarkt, GAME, El Corte Inglés) y, para el resto, a Bing
 * quedándose solo con enlaces de tiendas de la lista. De cada resultado que es de verdad el producto
 * ([Texto.coincide]) se coge el precio del listado o, si no lo trae, de la ficha ([PrecioWeb]).
 *
 * (DuckDuckGo, lo primero que se usó, contesta con una pantalla antirrobots desde diciembre de 2026.)
 */
object BuscadorTiendas {

    private const val TAG = "Seeker"

    /** Un resultado de búsqueda: título, ficha y, si el listado lo trae, precio. */
    data class Candidato(val titulo: String, val url: String, val precio: Double? = null)

    private class Buscador(val dominio: String, val nombre: String, val buscar: (String) -> List<Candidato>)

    private val BUSCADORES = listOf(
        Buscador("amazon.es", "Amazon") { q -> amazon(Http.get("https://www.amazon.es/s?k=" + cod(q))) },
        Buscador("mediamarkt.es", "MediaMarkt") { q -> listaLd(Http.get("https://www.mediamarkt.es/es/search.html?query=" + cod(q)), "https://www.mediamarkt.es") },
        Buscador("game.es", "GAME") { q -> listaLd(Http.get("https://www.game.es/resultados?search=" + cod(q)), "https://www.game.es") },
        Buscador("elcorteingles.es", "El Corte Inglés") { q -> elCorteIngles(Http.get("https://www.elcorteingles.es/search-nwx/1/?s=" + cod(q))) },
    )

    private fun cod(q: String) = URLEncoder.encode(q, "UTF-8").replace("+", "%20")

    suspend fun buscar(nombre: String, tiendas: List<String>, excluir: List<String>, maxFichas: Int = 10): List<Oferta> = coroutineScope {
        val propios = BUSCADORES.filter { b -> tiendas.any { it.removePrefix("www.") == b.dominio } }
        // Bing cubre las tiendas de la lista que no tienen buscador propio aquí.
        val resto = tiendas.filter { t -> propios.none { it.dominio == t } }
        val listas = propios.map { b ->
            async(Dispatchers.IO) {
                runCatching { b.buscar(nombre) }
                    .onFailure { Log.w(TAG, "${b.nombre}: ${it.message}") }
                    .getOrDefault(emptyList())
                    .also { Log.i(TAG, "${b.nombre}: ${it.size} resultados") }
            }
        } + async(Dispatchers.IO) {
            if (resto.isEmpty()) emptyList()
            else runCatching { bing(nombre, resto) }.onFailure { Log.w(TAG, "Bing: ${it.message}") }.getOrDefault(emptyList())
                .also { Log.i(TAG, "Bing: ${it.size} resultados") }
        }
        val candidatos = listas.awaitAll().flatten()
            .filter { Http.esFiable(it.url, tiendas) && Texto.coincide(nombre, it.titulo, excluir) }
            .distinctBy { it.url.substringBefore('?') }

        val conPrecio = candidatos.filter { it.precio != null }
            .map { Oferta(Http.tienda(it.url), it.precio!!, it.url, it.titulo, "Tiendas") }
        val turnos = Semaphore(4)
        val deFicha = candidatos.filter { it.precio == null }.take(maxFichas).map { c ->
            async(Dispatchers.IO) {
                turnos.withPermit {
                    runCatching { PrecioWeb.leer(c.url) }
                        .onFailure { Log.d(TAG, "No se pudo leer ${c.url}: ${it.message}") }
                        .getOrNull()
                        ?.takeIf { it.disponible && Texto.coincide(nombre, it.titulo.ifBlank { c.titulo }, excluir) }
                        ?.let { Oferta(Http.tienda(c.url), it.precio, c.url, it.titulo.ifBlank { c.titulo }, "Tiendas") }
                }
            }
        }.awaitAll().filterNotNull()

        Log.i(TAG, "«$nombre»: ${candidatos.size} candidatos, ${conPrecio.size + deFicha.size} precios")
        quitarRaros(conPrecio + deFicha)
            .groupBy { it.tienda }.map { (_, l) -> l.minBy { it.precio } } // la más barata de cada tienda
            .sortedBy { it.precio }
    }

    /**
     * Fuera los precios absurdamente bajos respecto al resto (suelen ser juegos o accesorios del
     * producto que se cuelan por el título).
     */
    fun quitarRaros(ofertas: List<Oferta>): List<Oferta> {
        if (ofertas.size < 2) return ofertas
        // Se compara con los precios altos del grupo (percentil 75), no con la mediana: si se cuelan
        // muchos juegos baratos, la mediana sería la de los juegos.
        val orden = ofertas.map { it.precio }.sorted()
        val referencia = orden[(orden.size * 3 / 4).coerceAtMost(orden.size - 1)]
        return ofertas.filter { it.precio >= referencia * 0.55 }
    }

    // ------------------------------------------------------------------ Amazon

    private val TARJETA_AMAZON = Regex("""data-asin="([A-Z0-9]{10})"[^>]*data-component-type="s-search-result"""")

    private fun amazon(html: String): List<Candidato> {
        val inicios = TARJETA_AMAZON.findAll(html).toList()
        return inicios.mapIndexedNotNull { i, m ->
            val fin = if (i + 1 < inicios.size) inicios[i + 1].range.first else minOf(html.length, m.range.last + 40_000)
            val t = html.substring(m.range.first, fin)
            if ("Patrocinado" in t.take(4000) || "s-sponsored" in t) return@mapIndexedNotNull null
            val titulo = Regex("""<h2[^>]*aria-label="([^"]+)"""").find(t)?.groupValues?.get(1)
                ?: Regex("""<h2[^>]*>.*?<span[^>]*>([^<]+)</span>""", RegexOption.DOT_MATCHES_ALL).find(t)?.groupValues?.get(1)
                ?: return@mapIndexedNotNull null
            val precio = Regex("""class="a-offscreen">([^<]+)<""").find(t)?.groupValues?.get(1)?.let { Texto.precio(it) }
            Candidato(PrecioWeb.limpiar(titulo), "https://www.amazon.es/dp/${m.groupValues[1]}", precio)
        }
    }

    // ------------------------------------------------------------------ listados con JSON-LD (MediaMarkt, GAME…)

    private val SCRIPTS = Regex("""<script[^>]+application/ld\+json[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    /** Productos de un `ItemList` de schema.org: con precio si el listado lo trae. */
    fun listaLd(html: String, base: String): List<Candidato> {
        val salida = mutableListOf<Candidato>()
        fun absoluta(u: String) = if (u.startsWith("http")) u else base.trimEnd('/') + "/" + u.trimStart('/')
        fun recorrer(v: Any?, nivel: Int) {
            if (nivel > 8) return
            when (v) {
                is JSONArray -> for (i in 0 until v.length()) recorrer(v.opt(i), nivel + 1)
                is JSONObject -> {
                    val tipo = v.opt("@type")?.toString().orEmpty()
                    if (tipo == "ListItem") {
                        val item = v.optJSONObject("item")
                        val nombre = item?.optString("name").orEmpty().ifBlank { v.optString("name") }
                        val url = item?.optString("url").orEmpty().ifBlank { v.optString("url") }
                        if (nombre.isNotBlank() && url.isNotBlank()) {
                            val ofertas = item?.opt("offers")
                            val oferta = (ofertas as? JSONObject) ?: (ofertas as? JSONArray)?.optJSONObject(0)
                            val moneda = oferta?.optString("priceCurrency").orEmpty()
                            val precio = if (moneda.isEmpty() || moneda == "EUR") Texto.precio(oferta?.opt("price")?.toString()) else null
                            salida += Candidato(PrecioWeb.limpiar(nombre), absoluta(url), precio)
                            return
                        }
                    }
                    v.keys().forEach { k -> recorrer(v.opt(k), nivel + 1) }
                }
            }
        }
        for (m in SCRIPTS.findAll(html)) recorrer(runCatching { JSONTokener(m.groupValues[1].trim()).nextValue() }.getOrNull(), 0)
        return salida
    }

    // ------------------------------------------------------------------ El Corte Inglés

    private val FICHA_ECI = Regex("""href="(/[a-z0-9-]+/A\d{6,}-([a-z0-9-]+)/)"""")

    /** Su buscador no trae datos estructurados: el nombre sale de la dirección de cada ficha. */
    private fun elCorteIngles(html: String): List<Candidato> =
        FICHA_ECI.findAll(html).map { m ->
            Candidato(m.groupValues[2].replace('-', ' '), "https://www.elcorteingles.es" + m.groupValues[1])
        }.distinctBy { it.url }.toList()

    // ------------------------------------------------------------------ Bing

    private fun bing(nombre: String, tiendas: List<String>): List<Candidato> {
        val sitios = tiendas.take(8).joinToString(" OR ") { "site:$it" }
        val html = Http.get("https://www.bing.com/search?setlang=es&cc=ES&count=30&q=" + cod("$nombre $sitios"))
        val enlaces = Regex("""<a[^>]+href="(https?://[^"]+)"[^>]*>""").findAll(html)
            .map { it.groupValues[1].replace("&amp;", "&") }
            .map { desenvolverBing(it) }
            .filter { "bing.com" !in it && "microsoft.com" !in it }
            .distinct().toList()
        // Bing no da el título del producto en el enlace: se usa la dirección y se comprueba en la ficha.
        return enlaces.map { Candidato(tituloDeUrl(it), it) }
    }

    /** Los enlaces de Bing a veces van envueltos: bing.com/ck/a?…&u=a1<base64 de la dirección>. */
    private fun desenvolverBing(u: String): String {
        if ("bing.com/ck/" !in u) return u
        val b64 = Regex("[?&]u=a1([^&]+)").find(u)?.groupValues?.get(1) ?: return u
        return runCatching { String(Base64.decode(b64, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)) }.getOrDefault(u)
    }

    /** Palabras de la ruta de una ficha (para el primer filtro; luego manda el título de la página). */
    private fun tituloDeUrl(u: String): String =
        runCatching { URL(u).path }.getOrDefault(u).replace(Regex("[/_.-]+"), " ").replace(Regex("\\bhtml?\\b"), " ").trim()
}
