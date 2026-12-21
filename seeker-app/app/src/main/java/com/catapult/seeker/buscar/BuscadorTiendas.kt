package com.catapult.seeker.buscar

import android.util.Base64
import android.util.Log
import com.catapult.seeker.datos.Oferta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URL
import java.net.URLEncoder

/**
 * Busca el producto en las tiendas fiables de su categoría ([Tiendas]) sin ninguna cuenta. Se pregunta
 * directamente al buscador de las tiendas que lo permiten y, para las que bloquean a las apps, a Bing
 * quedándose solo con enlaces de esas tiendas. De cada resultado que es de verdad el producto
 * ([Texto.coincide]) se coge el precio del listado o, si no lo trae, de la ficha ([PrecioWeb]).
 *
 * (DuckDuckGo, lo primero que se usó, contesta con una pantalla antirrobots desde diciembre de 2026.)
 */
object BuscadorTiendas {

    private const val TAG = "Seeker"

    /** Un resultado de búsqueda: título, ficha y, si el listado lo trae, precio. */
    data class Candidato(val titulo: String, val url: String, val precio: Double? = null)

    private fun cod(q: String) = URLEncoder.encode(q, "UTF-8").replace("+", "%20")

    /** Fichas que se abren como mucho por tienda (las que no traen el precio en el listado). */
    private const val FICHAS_POR_TIENDA = 3

    suspend fun buscar(nombre: String, tiendas: List<Tiendas.Tienda>, excluir: List<String>): List<Oferta> = coroutineScope {
        val dominios = tiendas.map { it.dominio }
        val propias = tiendas.filter { it.modo != Tiendas.Modo.BING && it.busqueda.isNotBlank() }
        val porBing = tiendas.filter { it.modo == Tiendas.Modo.BING }.map { it.dominio }
        val listas = propias.map { t ->
            async(Dispatchers.IO) {
                runCatching { buscarEn(t, nombre) }
                    .onFailure { Log.w(TAG, "${t.nombre}: ${it.message}") }
                    .getOrDefault(emptyList())
                    .also { Log.i(TAG, "${t.nombre}: ${it.size} resultados") }
            }
        } + porBing.chunked(8).map { grupo ->
            async(Dispatchers.IO) {
                val deBing = runCatching { bing(nombre, grupo) }.onFailure { Log.w(TAG, "Bing: ${it.message}") }.getOrDefault(emptyList())
                    .also { Log.i(TAG, "Bing (${grupo.joinToString()}): ${it.size} resultados") }
                // Las tiendas en las que Bing no ha encontrado nada se preguntan a Brave.
                val faltan = grupo.filter { d -> deBing.none { Http.esFiable(it.url, listOf(d)) } }
                val deBrave = if (faltan.isEmpty()) emptyList() else
                    runCatching { brave(nombre, faltan) }.onFailure { Log.w(TAG, "Brave: ${it.message}") }.getOrDefault(emptyList())
                        .also { Log.i(TAG, "Brave (${faltan.joinToString()}): ${it.size} resultados") }
                deBing + deBrave
            }
        }
        val candidatos = listas.awaitAll().flatten()
            .filter { Http.esFiable(it.url, dominios) && Texto.coincide(nombre, it.titulo, excluir) }
            .distinctBy { it.url.substringBefore('?').substringBefore('#') }

        val conPrecio = candidatos.filter { it.precio != null }
            .map { Oferta(Http.tienda(it.url), it.precio!!, it.url, it.titulo, "Tiendas") }
        val turnos = Semaphore(5)
        val deFicha = candidatos.filter { it.precio == null }
            .groupBy { Http.dominio(it.url) }.values.flatMap { it.take(FICHAS_POR_TIENDA) }
            .map { c ->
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

    private fun buscarEn(t: Tiendas.Tienda, nombre: String): List<Candidato> {
        val url = t.busqueda.replace("{q}", cod(nombre))
        val html = Http.get(url)
        return when (t.modo) {
            Tiendas.Modo.AMAZON -> amazon(html)
            Tiendas.Modo.LISTA_LD -> listaLd(html, url)
            Tiendas.Modo.ECI -> elCorteIngles(html)
            Tiendas.Modo.ENLACES -> enlaces(html, url, nombre)
            Tiendas.Modo.BING -> emptyList()
        }
    }

    // ------------------------------------------------------------------ buscador genérico

    private val ENLACE = Regex("""<a\b([^>]*)>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val HREF = Regex("""href=["']([^"'#]+)["']""", RegexOption.IGNORE_CASE)
    private val ATRIBUTOS_TEXTO = Regex("""(?:title|aria-label)=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    /**
     * Para cualquier tienda: los enlaces del listado de resultados cuyo texto (o su dirección) es el
     * producto. Fuera los que llevan parámetros (filtros, otras búsquedas) y los de otras webs.
     */
    fun enlaces(html: String, base: String, nombre: String): List<Candidato> {
        // Dominio raíz (alcampo.es aunque el buscador esté en compraonline.alcampo.es).
        val sitio = Http.dominio(base).split('.').takeLast(2).joinToString(".")
        return ENLACE.findAll(html).mapNotNull { m ->
            val href = HREF.find(m.groupValues[1])?.groupValues?.get(1)?.replace("&amp;", "&") ?: return@mapNotNull null
            val url = runCatching { URL(URL(base), href).toString() }.getOrNull() ?: return@mapNotNull null
            if ('?' in url || !url.startsWith("http") || !Http.dominio(url).endsWith(sitio)) return@mapNotNull null
            val texto = (listOf(m.groupValues[2].replace(Regex("<[^>]+>"), " ")) + ATRIBUTOS_TEXTO.findAll(m.groupValues[1]).map { it.groupValues[1] })
                .joinToString(" ").let { PrecioWeb.limpiar(it) }
            val titulo = when {
                Texto.coincide(nombre, texto, emptyList()) -> texto
                Texto.coincide(nombre, tituloDeUrl(url), emptyList()) -> tituloDeUrl(url)
                else -> return@mapNotNull null
            }
            Candidato(titulo.take(200), url)
        }.distinctBy { it.url }.toList()
    }

    /**
     * Fuera los precios absurdamente bajos respecto al resto (suelen ser juegos o accesorios del
     * producto que se cuelan por el título).
     */
    fun quitarRaros(ofertas: List<Oferta>): List<Oferta> {
        // Con pocas ofertas no hay con qué comparar: un precio bueno de verdad (Alcampo frente a Amazon) se perdería.
        if (ofertas.size < 3) return ofertas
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
            // En moda la marca va en su propia línea («NIKE») y el título no la lleva.
            val marca = Regex("""<h2 class="a-size-mini[^"]*"><span[^>]*>([^<]+)</span>""").find(t)?.groupValues?.get(1)?.trim()
            val completo = if (marca != null && !titulo.contains(marca, ignoreCase = true)) "$marca $titulo" else titulo
            Candidato(PrecioWeb.limpiar(completo), "https://www.amazon.es/dp/${m.groupValues[1]}", precio)
        }
    }

    // ------------------------------------------------------------------ listados con JSON-LD (MediaMarkt, GAME…)

    private val SCRIPTS = Regex("""<script[^>]+application/ld\+json[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    /** Productos de un `ItemList` de schema.org: con precio si el listado lo trae. */
    fun listaLd(html: String, base: String): List<Candidato> {
        val salida = mutableListOf<Candidato>()
        fun absoluta(u: String) = runCatching { URL(URL(base), u).toString() }.getOrDefault(u)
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
        val sitios = tiendas.joinToString(" OR ") { "site:$it" }
        val html = Http.get("https://www.bing.com/search?setlang=es&cc=ES&count=30&q=" + cod("$nombre $sitios"))
        val enlaces = Regex("""<a[^>]+href="(https?://[^"]+)"[^>]*>""").findAll(html)
            .map { it.groupValues[1].replace("&amp;", "&") }
            .map { desenvolverBing(it) }
            .filter { "bing.com" !in it && "microsoft.com" !in it }
            .distinct().toList()
        // Bing no da el título del producto en el enlace: se usa la dirección y se comprueba en la ficha.
        return enlaces.map { Candidato(tituloDeUrl(it), it) }
    }

    // ------------------------------------------------------------------ Brave

    /** Brave corta enseguida (429) si se le pregunta seguido: una búsqueda cada 5 s y, si corta, media hora sin él. */
    private val turnoBrave = kotlinx.coroutines.sync.Mutex()
    @Volatile private var ultimaBrave = 0L
    @Volatile private var braveParadoHasta = 0L

    private suspend fun brave(nombre: String, tiendas: List<String>): List<Candidato> {
        if (System.currentTimeMillis() < braveParadoHasta) return emptyList()
        val sitios = tiendas.joinToString(" OR ") { "site:$it" }
        val html = turnoBrave.withLock {
            val espera = ultimaBrave + 5_000 - System.currentTimeMillis()
            if (espera > 0) kotlinx.coroutines.delay(espera)
            try {
                Http.get("https://search.brave.com/search?source=web&q=" + cod("$nombre ($sitios)"))
            } catch (e: Exception) {
                if ("429" in e.message.orEmpty()) braveParadoHasta = System.currentTimeMillis() + 30 * 60_000L
                throw e
            } finally {
                ultimaBrave = System.currentTimeMillis()
            }
        }
        val enlaces = Regex("""<a[^>]+href="(https?://[^"]+)"[^>]*>""").findAll(html)
            .map { it.groupValues[1].replace("&amp;", "&") }
            .filter { u -> tiendas.any { Http.esFiable(u, listOf(it)) } }
            .distinct().toList()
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
