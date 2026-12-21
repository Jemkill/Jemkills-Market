package com.catapult.radar.datos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Todas las fuentes son gratuitas y sin cuenta:
 *  - adsb.lol: posiciones en directo (red de receptores voluntarios, datos ODbL).
 *  - adsbdb.com: ruta de un indicativo y ficha de la aeronave.
 *  - planespotters.net: foto de la aeronave (hay que enseñar el autor y enlazar a la foto).
 */
object Api {
    private const val AGENTE = "Radar-Android/1.0 (app personal)"

    class Limite : IOException("Demasiadas peticiones")

    private suspend fun leer(url: String): String? = withContext(Dispatchers.IO) {
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 10_000
            con.readTimeout = 15_000
            con.setRequestProperty("User-Agent", AGENTE)
            con.setRequestProperty("Accept", "application/json")
            when (con.responseCode) {
                200 -> con.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                429 -> throw Limite()
                else -> throw IOException("HTTP ${con.responseCode}")
            }
        } finally {
            con.disconnect()
        }
    }

    // ---------- Posiciones ----------

    /** Aeronaves en un círculo; el radio en millas náuticas (adsb.lol admite hasta 250). */
    suspend fun cercanos(lat: Double, lon: Double, radioNm: Int): List<Avion> {
        val r = radioNm.coerceIn(5, 250)
        val texto = leer("https://api.adsb.lol/v2/point/${"%.4f".format(java.util.Locale.US, lat)}/" +
            "${"%.4f".format(java.util.Locale.US, lon)}/$r") ?: return emptyList()
        return aviones(texto)
    }

    /** Busca por vuelo (IBE151, IB151…), matrícula (EC-NCX) o código hex (3461cb) entre lo que vuela ahora. */
    suspend fun buscar(texto: String): List<Avion> {
        val t = texto.trim().uppercase().replace(" ", "")
        if (t.length < 3) return emptyList()
        val enc = URLEncoder.encode(t, "UTF-8")
        val res = LinkedHashMap<String, Avion>()
        fun meter(l: List<Avion>) = l.forEach { res[it.hex] = it }
        // Vuelo tal cual y, si viene en IATA (IB151), con el código ICAO de la aerolínea si lo conocemos.
        leer("https://api.adsb.lol/v2/callsign/$enc")?.let { meter(aviones(it)) }
        indicativoIcao(t)?.let { alt -> leer("https://api.adsb.lol/v2/callsign/$alt")?.let { meter(aviones(it)) } }
        leer("https://api.adsb.lol/v2/reg/$enc")?.let { meter(aviones(it)) }
        if (t.matches(Regex("[0-9A-F]{6}"))) {
            leer("https://api.adsb.lol/v2/hex/${t.lowercase()}")?.let { meter(aviones(it)) }
        }
        return res.values.toList()
    }

    /** Una aeronave concreta por su código hex (para seguir a un favorito). */
    suspend fun porHex(hex: String): Avion? =
        leer("https://api.adsb.lol/v2/hex/${hex.lowercase()}")?.let { aviones(it).firstOrNull() }

    private fun aviones(texto: String): List<Avion> {
        val ac = JSONObject(texto).optJSONArray("ac") ?: return emptyList()
        return (0 until ac.length()).mapNotNull { avion(ac.getJSONObject(it)) }
    }

    private fun avion(o: JSONObject): Avion? {
        if (!o.has("lat") || !o.has("lon")) return null
        val alt = o.opt("alt_baro")
        val enTierra = alt == "ground"
        return Avion(
            hex = o.getString("hex").removePrefix("~"),
            vuelo = o.texto("flight"),
            matricula = o.texto("r"),
            tipo = o.texto("t"),
            descripcion = o.texto("desc"),
            operador = o.texto("ownOp"),
            lat = o.getDouble("lat"),
            lon = o.getDouble("lon"),
            altitudPies = when {
                enTierra -> 0
                alt is Number -> alt.toInt()
                o.has("alt_geom") -> o.optInt("alt_geom")
                else -> null
            },
            enTierra = enTierra,
            velocidadNudos = o.numero("gs"),
            rumbo = o.numero("track") ?: o.numero("true_heading") ?: o.numero("mag_heading"),
            verticalPiesMin = (o.numero("baro_rate") ?: o.numero("geom_rate"))?.toInt(),
            squawk = o.texto("squawk"),
            categoria = o.texto("category"),
            emergencia = o.texto("emergency"),
            visto = o.optDouble("seen", 0.0),
        )
    }

    // ---------- Ruta y ficha (adsbdb) ----------

    private val cacheRutas = ConcurrentHashMap<String, Ruta?>()
    private val cacheInfo = ConcurrentHashMap<String, InfoAeronave?>()

    /** adsbdb guarda los indicativos sin ceros delante del número: IBE0151 → IBE151. */
    fun indicativoNormalizado(vuelo: String): String {
        val m = Regex("^([A-Z]{3})0*(\\d[0-9A-Z]*)$").find(vuelo.uppercase()) ?: return vuelo.uppercase()
        return m.groupValues[1] + m.groupValues[2]
    }

    suspend fun ruta(vuelo: String): Ruta? {
        val clave = indicativoNormalizado(vuelo)
        cacheRutas[clave]?.let { return it }
        if (cacheRutas.containsKey(clave)) return null
        val r = try {
            leer("https://api.adsbdb.com/v0/callsign/$clave")?.let { texto ->
                val fr = JSONObject(texto).optJSONObject("response")?.optJSONObject("flightroute") ?: return@let null
                val orig = aeropuerto(fr.optJSONObject("origin")) ?: return@let null
                val dest = aeropuerto(fr.optJSONObject("destination")) ?: return@let null
                Ruta(
                    aerolinea = fr.optJSONObject("airline")?.texto("name"),
                    vueloIata = fr.texto("callsign_iata"),
                    origen = orig,
                    destino = dest,
                )
            }
        } catch (e: Exception) {
            return null // límite, 502, sin red…: no se guarda, se reintentará
        }
        cacheRutas[clave] = r
        return r
    }

    private fun aeropuerto(o: JSONObject?): Aeropuerto? {
        o ?: return null
        return Aeropuerto(
            iata = o.texto("iata_code"),
            icao = o.texto("icao_code"),
            nombre = o.texto("name") ?: return null,
            ciudad = o.texto("municipality"),
            pais = o.texto("country_name"),
            lat = o.optDouble("latitude"),
            lon = o.optDouble("longitude"),
        )
    }

    suspend fun info(hex: String): InfoAeronave? {
        cacheInfo[hex]?.let { return it }
        if (cacheInfo.containsKey(hex)) return null
        val r = try {
            leer("https://api.adsbdb.com/v0/aircraft/$hex")?.let { texto ->
                val a = JSONObject(texto).optJSONObject("response")?.optJSONObject("aircraft") ?: return@let null
                InfoAeronave(
                    modelo = a.texto("type"),
                    fabricante = a.texto("manufacturer"),
                    propietario = a.texto("registered_owner"),
                    pais = a.texto("registered_owner_country_name"),
                )
            }
        } catch (e: Exception) {
            return null // no se guarda: se reintentará
        }
        cacheInfo[hex] = r
        return r
    }

    // ---------- Fotos (planespotters.net) ----------

    private val cacheFotos = ConcurrentHashMap<String, Foto?>()
    private val cacheImagenes = object : android.util.LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun foto(hex: String): Foto? {
        cacheFotos[hex]?.let { return it }
        if (cacheFotos.containsKey(hex)) return null
        val r = try {
            leer("https://api.planespotters.net/pub/photos/hex/$hex")?.let { texto ->
                val fotos: JSONArray = JSONObject(texto).optJSONArray("photos") ?: return@let null
                if (fotos.length() == 0) return@let null
                val f = fotos.getJSONObject(0)
                val src = f.optJSONObject("thumbnail_large")?.texto("src")
                    ?: f.optJSONObject("thumbnail")?.texto("src") ?: return@let null
                Foto(src, f.texto("photographer"), f.texto("link"))
            }
        } catch (e: Exception) {
            return null
        }
        cacheFotos[hex] = r
        return r
    }

    suspend fun imagen(url: String): Bitmap? {
        cacheImagenes.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val con = URL(url).openConnection() as HttpURLConnection
                con.setRequestProperty("User-Agent", AGENTE)
                con.connectTimeout = 10_000
                con.readTimeout = 15_000
                val bmp = con.inputStream.use { BitmapFactory.decodeStream(it) }
                con.disconnect()
                bmp?.also { cacheImagenes.put(url, it) }
            } catch (e: Exception) {
                null
            }
        }
    }

    // ---------- Aerolíneas comunes: IATA → ICAO, para buscar «IB3456» o «FR1234» ----------

    private val AEROLINEAS = mapOf(
        "IB" to "IBE", "FR" to "RYR", "VY" to "VLG", "UX" to "AEA", "I2" to "IBS", "YW" to "ANE",
        "NT" to "IBB", "V7" to "VOE", "U2" to "EZY", "EC" to "EJU", "DS" to "EZS", "W6" to "WZZ",
        "LH" to "DLH", "AF" to "AFR", "KL" to "KLM", "BA" to "BAW", "TP" to "TAP", "AZ" to "ITY",
        "LX" to "SWR", "OS" to "AUA", "SN" to "BEL", "EW" to "EWG", "DY" to "NOZ", "D8" to "NSZ",
        "SK" to "SAS", "AY" to "FIN", "EI" to "EIN", "TK" to "THY", "PC" to "PGT", "EK" to "UAE",
        "QR" to "QTR", "EY" to "ETD", "AA" to "AAL", "DL" to "DAL", "UA" to "UAL", "LA" to "LAN",
        "JJ" to "TAM", "AV" to "AVA", "CM" to "CMP", "AM" to "AMX", "AR" to "ARG", "AT" to "RAM",
        "TO" to "TVF", "HV" to "TRA", "LS" to "EXS", "BY" to "TOM", "X3" to "TUI", "4U" to "GWI",
        "PM" to "CNF", "BT" to "BTI", "LO" to "LOT", "OK" to "CSA", "RO" to "ROT", "A3" to "AEE",
        "CY" to "CYP", "LG" to "LGL", "WK" to "EDW", "MS" to "MSR", "SV" to "SVA", "ET" to "ETH",
    )

    private fun indicativoIcao(t: String): String? {
        val m = Regex("^([A-Z0-9]{2})(\\d{1,4}[A-Z]?)$").find(t) ?: return null
        val icao = AEROLINEAS[m.groupValues[1]] ?: return null
        return icao + m.groupValues[2]
    }

    // ---------- Utilidades JSON ----------

    private fun JSONObject.texto(k: String): String? =
        if (isNull(k)) null else optString(k).trim().takeIf { it.isNotEmpty() && it != "null" }

    private fun JSONObject.numero(k: String): Double? =
        if (!has(k) || isNull(k)) null else (opt(k) as? Number)?.toDouble()
}
