package com.catapult.seeker.buscar

import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer

/** Error con un mensaje ya pensado para enseñar al usuario. */
class Fallo(mensaje: String, val sinCupo: Boolean = false) : Exception(mensaje)

object Http {

    const val NAVEGADOR =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    /** Descarga una página como texto. Lanza [Fallo] si no responde 2xx. */
    fun get(
        url: String,
        cabeceras: Map<String, String> = emptyMap(),
        limite: Int = 4_000_000,
        lecturaMs: Int = 25_000,
    ): String {
        val con = (ascii(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = lecturaMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", NAVEGADOR)
            setRequestProperty("Accept-Language", "es-ES,es;q=0.9")
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            cabeceras.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val codigo = con.responseCode
            if (codigo !in 200..299) {
                // Las API dicen el motivo en el cuerpo ({"error": "..."}): se añade al mensaje.
                val motivo = runCatching {
                    val t = con.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty().take(2000)
                    val j = org.json.JSONObject(t)
                    j.optString("error").ifBlank { j.optJSONObject("error")?.optString("message").orEmpty() }.ifBlank { j.optString("message") }
                }.getOrDefault("")
                throw Fallo("La web respondió $codigo" + if (motivo.isNotBlank()) " ($motivo)" else "")
            }
            val bytes = con.inputStream.use { entrada ->
                val salida = java.io.ByteArrayOutputStream()
                val trozo = ByteArray(16_384)
                while (salida.size() < limite) {
                    val n = entrada.read(trozo)
                    if (n < 0) break
                    salida.write(trozo, 0, n)
                }
                salida.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } catch (e: java.net.UnknownHostException) {
            throw Fallo("Sin conexión a internet")
        } catch (e: java.net.SocketTimeoutException) {
            throw Fallo("La web tarda demasiado en responder")
        } finally {
            con.disconnect()
        }
    }

    /** Direcciones con tildes (Alcampo: «/products/marcilla-café…») codificadas para la conexión. */
    private fun ascii(url: String): URL {
        val u = URL(url)
        if (url.all { it.code < 128 }) return u
        return java.net.URI(u.protocol, u.userInfo, u.host, u.port, u.path, u.query, u.ref).toURL()
    }

    /** Dominio sin «www.» (amazon.es, pccomponentes.com…). */
    fun dominio(url: String): String =
        runCatching { URL(url).host.lowercase().removePrefix("www.").removePrefix("m.") }.getOrDefault("")

    /** ¿Es una web de la lista de tiendas fiables? (también sus subdominios) */
    fun esFiable(url: String, tiendas: List<String>): Boolean {
        val d = dominio(url)
        return d.isNotEmpty() && tiendas.any { t -> val x = t.lowercase().removePrefix("www."); d == x || d.endsWith(".$x") }
    }

    private val NOMBRES = mapOf(
        "amazon.es" to "Amazon", "pccomponentes.com" to "PcComponentes", "mediamarkt.es" to "MediaMarkt",
        "elcorteingles.es" to "El Corte Inglés", "fnac.es" to "Fnac", "carrefour.es" to "Carrefour",
        "worten.es" to "Worten", "game.es" to "GAME", "xtralife.com" to "Xtralife", "alcampo.es" to "Alcampo",
        "coolmod.com" to "Coolmod", "nintendo.com" to "Nintendo", "playstation.com" to "PlayStation",
        "apple.com" to "Apple", "decathlon.es" to "Decathlon", "leroymerlin.es" to "Leroy Merlin", "ikea.com" to "IKEA",
        "eci.es" to "El Corte Inglés", "ryanair.com" to "Ryanair", "aviasales.com" to "Aviasales",
    )

    /** Nombre bonito de la tienda a partir de la dirección. */
    fun tienda(url: String): String {
        val d = dominio(url)
        Tiendas.nombre(d)?.let { return it }
        NOMBRES.entries.firstOrNull { d == it.key || d.endsWith("." + it.key) }?.let { return it.value }
        return d.substringBeforeLast('.').substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { d }
    }
}

object Texto {

    /** Minúsculas, sin tildes ni símbolos. */
    fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9ñ]+"), " ").trim()

    fun palabras(s: String): List<String> = normalizar(s).split(' ').filter { it.isNotBlank() }

    /** Palabras que las tiendas ponen delante del nombre del producto. */
    private val RELLENO = setOf(
        "consola", "videoconsola", "nuevo", "nueva", "oferta", "smartphone", "movil", "telefono", "portatil",
        "ordenador", "tablet", "televisor", "tv", "smart", "reloj", "smartwatch", "auriculares", "altavoz", "camara", "pack",
        "libro", "novela", "perfume", "colonia", "zapatillas",
    )

    /**
     * Palabras que dicen qué tipo de cosa es («libro», «perfume»): ayudan a buscar, pero muchas tiendas no
     * las ponen en el título («El principito», sin «libro»), así que no cuentan para el 75 %.
     */
    private val GENERICAS = setOf("libro", "novela", "perfume", "colonia", "zapatillas")

    private val VACIAS = setOf("de", "la", "el", "los", "las", "con", "y", "en", "a", "al", "del", "para", "the", "and", "of", "un", "una")

    /**
     * ¿El título de la página es el producto buscado? Tienen que estar todos los números (para no
     * confundir «Switch 2» con «Switch») y casi todas las palabras importantes; y ninguna palabra
     * excluida que no esté en el propio nombre.
     */
    fun coincide(nombre: String, titulo: String, excluir: List<String>): Boolean {
        val t = " " + normalizar(titulo) + " "
        val n = " " + normalizar(nombre) + " "
        // Packs («Switch 2 + Mario Kart») solo si se piden: tienen otro precio.
        if ('+' in titulo && '+' !in nombre) return false
        if (listOf("pack", "bundle", "lote", "set", "paquete", "estuche", "miniatura", "miniaturas", "miniature", "coffret", "recarga", "refill")
                .any { " $it " in t && " $it " !in n }) return false
        // «x3», «3x», «3 unidades»: varias unidades del producto.
        if (Regex(""" (x ?\d+|\d+ ?x|\d+ (unidades|uds|botes|paquetes)) """).containsMatchIn(t) && !Regex("""\d+ ?x|x ?\d+""").containsMatchIn(n)) return false
        if (excluir.any { e -> val x = normalizar(e); x.isNotBlank() && " $x " in t && " $x " !in n }) return false
        val claves = palabras(nombre).filter { it !in VACIAS }
        if (claves.isEmpty()) return false
        val lista = palabras(titulo)
        val tituloPalabras = lista.toSet()
        // Lo buscado tiene que ir al principio: «Zelda Ocarina of Time – Nintendo Switch 2» es un juego,
        // no la consola. Delante solo se permiten palabras de relleno («Consola», «Nuevo»…).
        val primera = lista.indexOfFirst { w -> w == claves[0] || (claves[0].length > 4 && w.startsWith(claves[0].take(claves[0].length - 1))) }
        if (primera > 0 && lista.take(primera).any { it !in VACIAS && it !in RELLENO && it !in n.split(' ') }) return false
        val numeros = claves.filter { it.any(Char::isDigit) }
        if (numeros.any { it !in tituloPalabras }) return false
        val texto = claves.filterNot { it.any(Char::isDigit) }.let { l -> l.filterNot { it in GENERICAS }.ifEmpty { l } }
        if (texto.isEmpty()) return true
        val hay = texto.count { k -> tituloPalabras.any { w -> w == k || (k.length > 4 && w.startsWith(k.take(k.length - 1))) } }
        return hay * 4 >= texto.size * 3 // al menos el 75 %
    }

    /** «1.299,95 €», «449.99», «1,299.00» → número. */
    fun precio(s: String?): Double? {
        if (s == null) return null
        var t = s.replace("\u00a0", "").replace(" ", "").replace(Regex("[^0-9.,]"), "")
        if (t.isEmpty()) return null
        val punto = t.lastIndexOf('.')
        val coma = t.lastIndexOf(',')
        t = when {
            punto >= 0 && coma >= 0 -> if (coma > punto) t.replace(".", "").replace(',', '.') else t.replace(",", "")
            // Solo coma: en España es la de los decimales («449,95»).
            coma >= 0 -> t.substringBeforeLast(',').replace(",", "") + "." + t.substringAfterLast(',')
            // Solo punto: con tres cifras detrás es de miles («1.299»), si no, decimal («449.99»).
            punto >= 0 -> if (t.length - punto - 1 == 3) t.replace(".", "") else t
            else -> t
        }
        // Si quedan varios puntos (1.299.000), todos menos el último son de miles.
        if (t.count { it == '.' } > 1) t = t.substringBeforeLast('.').replace(".", "") + "." + t.substringAfterLast('.')
        return t.toDoubleOrNull()?.takeIf { it > 0 && it < 1_000_000 }
    }

    fun euros(p: Double): String {
        val entero = p % 1.0 == 0.0
        val f = java.text.NumberFormat.getNumberInstance(java.util.Locale("es", "ES")).apply {
            minimumFractionDigits = if (entero) 0 else 2
            maximumFractionDigits = 2
        }
        return f.format(p) + " €"
    }
}
