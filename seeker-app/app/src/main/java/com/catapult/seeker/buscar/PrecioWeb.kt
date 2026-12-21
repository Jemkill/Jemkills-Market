package com.catapult.seeker.buscar

import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Saca el precio de la página de un producto. Casi todas las tiendas publican los datos del producto en
 * formato estándar (JSON-LD de schema.org, el que lee Google); si no, se prueban las etiquetas `meta`
 * de precio y, para Amazon, sus propios campos.
 */
object PrecioWeb {

    data class Leido(val precio: Double, val titulo: String, val disponible: Boolean)

    fun leer(url: String): Leido? {
        val html = Http.get(url)
        return analizar(html, url)
    }

    fun analizar(html: String, url: String): Leido? {
        val titulo = titulo(html)
        jsonLd(html)?.let { (precio, nombre, disponible) ->
            return Leido(precio, nombre.ifBlank { titulo }, disponible)
        }
        val precio = meta(html) ?: if ("amazon." in url) amazon(html) else null
        return precio?.let { Leido(it, titulo, true) }
    }

    /** Título de la página (og:title o <title>). */
    fun titulo(html: String): String {
        val og = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
            ?: Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
        val t = og ?: Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1).orEmpty()
        return limpiar(t)
    }

    fun limpiar(t: String): String = Html.fromHtml(t, Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

    // ------------------------------------------------------------------ JSON-LD

    private val SCRIPTS = Regex("""<script[^>]+application/ld\+json[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    private fun jsonLd(html: String): Triple<Double, String, Boolean>? {
        val productos = mutableListOf<JSONObject>()
        for (m in SCRIPTS.findAll(html)) {
            val v = runCatching { JSONTokener(m.groupValues[1].trim()).nextValue() }.getOrNull() ?: continue
            recoger(v, productos, 0)
        }
        for (p in productos) {
            val ofertas = p.opt("offers") ?: continue
            val (precio, disponible) = precioDeOfertas(ofertas) ?: continue
            return Triple(precio, limpiar(p.optString("name")), disponible)
        }
        return null
    }

    private fun recoger(v: Any?, salida: MutableList<JSONObject>, nivel: Int) {
        if (nivel > 6) return
        when (v) {
            is JSONArray -> for (i in 0 until v.length()) recoger(v.opt(i), salida, nivel + 1)
            is JSONObject -> {
                val tipo = v.opt("@type")?.toString().orEmpty().lowercase()
                if ("product" in tipo || (v.has("offers") && v.has("name"))) salida += v
                v.optJSONArray("@graph")?.let { recoger(it, salida, nivel + 1) }
                v.optJSONObject("mainEntity")?.let { recoger(it, salida, nivel + 1) }
                v.optJSONArray("hasVariant")?.let { recoger(it, salida, nivel + 1) }
            }
        }
    }

    /** Precio más bajo en euros de un `offers` (oferta, lista u AggregateOffer). */
    private fun precioDeOfertas(v: Any?): Pair<Double, Boolean>? {
        val lista = when (v) {
            is JSONArray -> (0 until v.length()).mapNotNull { v.optJSONObject(it) }
            is JSONObject -> listOf(v)
            else -> emptyList()
        }
        val precios = lista.mapNotNull { o ->
            val moneda = o.optString("priceCurrency").uppercase()
            if (moneda.isNotEmpty() && moneda != "EUR") return@mapNotNull null
            val p = Texto.precio(o.opt("price")?.toString())
                ?: Texto.precio(o.opt("lowPrice")?.toString())
                ?: o.optJSONObject("priceSpecification")?.let { Texto.precio(it.opt("price")?.toString()) }
                ?: o.optJSONArray("priceSpecification")?.optJSONObject(0)?.let { Texto.precio(it.opt("price")?.toString()) }
                ?: return@mapNotNull null
            val disp = o.optString("availability").lowercase()
            p to !("outofstock" in disp || "soldout" in disp || "discontinued" in disp)
        }
        // Mejor uno disponible; si no hay, el más barato aunque esté agotado.
        return precios.filter { it.second }.minByOrNull { it.first } ?: precios.minByOrNull { it.first }
    }

    // ------------------------------------------------------------------ meta y Amazon

    private val METAS = listOf(
        Regex("""<meta[^>]+(?:property|name|itemprop)=["'](?:product:price:amount|og:price:amount|price)["'][^>]+content=["']([^"']+)""", RegexOption.IGNORE_CASE),
        Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name|itemprop)=["'](?:product:price:amount|og:price:amount|price)["']""", RegexOption.IGNORE_CASE),
        Regex("""itemprop=["']price["'][^>]*content=["']([^"']+)""", RegexOption.IGNORE_CASE),
    )

    private fun meta(html: String): Double? = METAS.firstNotNullOfOrNull { r -> r.find(html)?.groupValues?.get(1)?.let { Texto.precio(it) } }

    private fun amazon(html: String): Double? {
        Regex(""""priceAmount"\s*:\s*([0-9.]+)""").find(html)?.groupValues?.get(1)?.toDoubleOrNull()?.let { return it }
        // Precio principal de la ficha: el primer «a-offscreen» dentro de corePrice.
        val inicio = html.indexOf("corePrice").takeIf { it >= 0 } ?: html.indexOf("apex_desktop").takeIf { it >= 0 } ?: return null
        val trozo = html.substring(inicio, minOf(html.length, inicio + 20_000))
        return Regex("""class="a-offscreen">\s*([^<]+)<""").find(trozo)?.groupValues?.get(1)?.let { Texto.precio(it) }
    }
}
