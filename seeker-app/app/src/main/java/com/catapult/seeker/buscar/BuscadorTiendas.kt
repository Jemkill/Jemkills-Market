package com.catapult.seeker.buscar

import android.util.Log
import com.catapult.seeker.datos.Oferta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Busca el producto en las tiendas fiables sin ninguna cuenta: DuckDuckGo limitado a esas webs
 * (`site:`), y de cada ficha encontrada se lee el precio con [PrecioWeb]. Solo cuentan las páginas
 * cuyo título es de verdad el producto (ver [Texto.coincide]).
 */
object BuscadorTiendas {

    private const val TAG = "Seeker"
    private val RESULTADO = Regex("""class="result__a"[^>]*href="([^"]+)"""")

    /** Páginas que no son fichas de producto (búsquedas, categorías, opiniones…). */
    private val NO_FICHA = listOf("/search", "/buscar", "/s?", "/b?", "/busqueda", "/stores/", "/blog", "/opiniones", "/review", "/forum", "/ayuda", "/help")

    suspend fun buscar(nombre: String, tiendas: List<String>, excluir: List<String>, maxPaginas: Int = 12): List<Oferta> = coroutineScope {
        val enlaces = withContext(Dispatchers.IO) { enlaces(nombre, tiendas) }
            .filter { u -> NO_FICHA.none { it in u.lowercase() } }
            .take(maxPaginas)
        Log.i(TAG, "Tiendas para «$nombre»: ${enlaces.size} páginas")
        val turnos = Semaphore(4)
        val leidas = enlaces.map { url ->
            async(Dispatchers.IO) {
                turnos.withPermit {
                    runCatching { PrecioWeb.leer(url) }
                        .onFailure { Log.d(TAG, "No se pudo leer $url: ${it.message}") }
                        .getOrNull()
                        ?.takeIf { it.disponible && Texto.coincide(nombre, it.titulo, excluir) }
                        ?.let { Oferta(Http.tienda(url), it.precio, url, it.titulo, "Tiendas") }
                }
            }
        }.awaitAll().filterNotNull()
        quitarRaros(leidas)
            .groupBy { it.tienda }.map { (_, l) -> l.minBy { it.precio } } // la más barata de cada tienda
            .sortedBy { it.precio }
    }

    /**
     * Fuera los precios absurdamente bajos respecto al resto (suelen ser accesorios o versiones
     * distintas que se cuelan por el título).
     */
    fun quitarRaros(ofertas: List<Oferta>): List<Oferta> {
        if (ofertas.size < 3) return ofertas
        val orden = ofertas.map { it.precio }.sorted()
        val mediana = orden[orden.size / 2]
        return ofertas.filter { it.precio >= mediana * 0.55 }
    }

    private suspend fun enlaces(nombre: String, tiendas: List<String>): List<String> {
        val todas = mutableListOf<String>()
        // Unas pocas tiendas por búsqueda, para que DuckDuckGo no se lie con consultas larguísimas.
        for ((i, grupo) in tiendas.chunked(6).withIndex()) {
            if (i > 0) delay(1_500) // DuckDuckGo corta si se le pregunta muy seguido
            val sitios = grupo.joinToString(" OR ") { "site:$it" }
            runCatching { todas += duckDuckGo("$nombre $sitios") }
                .onFailure { Log.w(TAG, "DuckDuckGo: ${it.message}") }
        }
        return todas.filter { Http.esFiable(it, tiendas) }.distinct()
    }

    fun duckDuckGo(consulta: String): List<String> {
        val url = "https://html.duckduckgo.com/html/?kl=es-es&q=" + URLEncoder.encode(consulta, "UTF-8")
        val html = Http.get(url)
        return RESULTADO.findAll(html).mapNotNull { m ->
            val href = m.groupValues[1].replace("&amp;", "&")
            // Los enlaces vienen como //duckduckgo.com/l/?uddg=<dirección codificada>
            val real = Regex("[?&]uddg=([^&]+)").find(href)?.groupValues?.get(1)?.let { URLDecoder.decode(it, "UTF-8") } ?: href
            real.takeIf { it.startsWith("http") && "duckduckgo.com" !in it }
        }.distinct().toList()
    }
}
