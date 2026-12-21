package com.catapult.seeker.buscar

import com.catapult.seeker.datos.Oferta
import com.catapult.seeker.datos.Vuelo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Precios de vuelos de fuentes gratis:
 * - **Ryanair**: su buscador de tarifas baratas, sin cuenta (el mismo que usa su web).
 * - **Travelpayouts / Aviasales**: todas las aerolíneas, con un token gratis del usuario. Son precios que
 *   otros usuarios han visto hace poco (caché de hasta 48 h), suficiente para avisar de bajadas.
 */
object Vuelos {

    private val CORTA = DateTimeFormatter.ofPattern("d MMM", Locale("es", "ES"))

    /** Días entre los que buscar alrededor de una fecha, sin pasar de hoy. */
    private fun rango(fecha: String, flex: Int): Pair<LocalDate, LocalDate> {
        val d = LocalDate.parse(fecha)
        val hoy = LocalDate.now()
        // (maxOf no sirve: LocalDate es Comparable<ChronoLocalDate>)
        val desde = d.minusDays(flex.toLong()).let { if (it.isBefore(hoy)) hoy else it }
        val hasta = d.plusDays(flex.toLong()).let { if (it.isBefore(desde)) desde else it }
        return desde to hasta
    }

    // ------------------------------------------------------------------ Ryanair

    private data class Tramo(val precio: Double, val fecha: String, val vuelo: String)

    suspend fun ryanair(v: Vuelo): List<Oferta> = withContext(Dispatchers.IO) {
        val ida = tramoRyanair(v.origen, v.destino, v.ida, v.flexDias) ?: return@withContext emptyList()
        val vuelta = v.vuelta?.let { tramoRyanair(v.destino, v.origen, it, v.flexDias) ?: return@withContext emptyList() }
        val total = (ida.precio + (vuelta?.precio ?: 0.0)) * v.pasajeros
        val url = "https://www.ryanair.com/es/es/trip/flights/select?adults=${v.pasajeros}&teens=0&children=0&infants=0" +
            "&dateOut=${ida.fecha}&dateIn=${vuelta?.fecha.orEmpty()}&isReturn=${vuelta != null}" +
            "&originIata=${v.origen}&destinationIata=${v.destino}"
        val detalle = buildString {
            append("Ida ${LocalDate.parse(ida.fecha).format(CORTA)} (${ida.vuelo})")
            vuelta?.let { append(" · vuelta ${LocalDate.parse(it.fecha).format(CORTA)} (${it.vuelo})") }
            append(" · directo")
        }
        listOf(Oferta("Ryanair", total, url, "${v.origen} → ${v.destino}", "Ryanair", detalle))
    }

    private fun tramoRyanair(origen: String, destino: String, fecha: String, flex: Int): Tramo? {
        val (desde, hasta) = rango(fecha, flex)
        val url = "https://www.ryanair.com/api/farfnd/v4/oneWayFares?departureAirportIataCode=$origen" +
            "&arrivalAirportIataCode=$destino&outboundDepartureDateFrom=$desde&outboundDepartureDateTo=$hasta" +
            "&currency=EUR&market=es-es&language=es"
        val json = JSONObject(Http.get(url, mapOf("Accept" to "application/json")))
        val tarifas = json.optJSONArray("fares") ?: return null
        return (0 until tarifas.length()).mapNotNull { i ->
            val ida = tarifas.optJSONObject(i)?.optJSONObject("outbound") ?: return@mapNotNull null
            val precio = ida.optJSONObject("price")?.optDouble("value")?.takeIf { !it.isNaN() } ?: return@mapNotNull null
            Tramo(precio, ida.optString("departureDate").take(10), ida.optString("flightNumber"))
        }.minByOrNull { it.precio }
    }

    // ------------------------------------------------------------------ Travelpayouts

    suspend fun travelpayouts(token: String, v: Vuelo): List<Oferta> = withContext(Dispatchers.IO) {
        val (desde, hasta) = rango(v.ida, v.flexDias)
        // Se pide el mes entero y se filtra aquí: con el día exacto casi nunca hay precio guardado, y así se
        // puede decir cuál es la fecha más cercana que sí lo tiene.
        val parametros = buildString {
            append("origin=${v.origen}&destination=${v.destino}&departure_at=${v.ida.take(7)}")
            v.vuelta?.let { append("&return_at=${it.take(7)}") }
            append("&one_way=${v.vuelta == null}&direct=${v.soloDirectos}&currency=eur&sorting=price&limit=30&market=es")
            append("&token=").append(URLEncoder.encode(token, "UTF-8"))
        }
        val json = try {
            JSONObject(Http.get("https://api.travelpayouts.com/aviasales/v3/prices_for_dates?$parametros", mapOf("Accept" to "application/json")))
        } catch (e: Fallo) {
            val m = e.message.orEmpty()
            throw when {
                "not flightable" in m || "airport" in m ->
                    Fallo("«${Regex("airport ([A-Z]{3})").find(m)?.groupValues?.get(1) ?: "${v.origen}/${v.destino}"}» no es un código de aeropuerto ni de ciudad. Edita el vuelo y elígelo de la lista (Tokio es TYO)")
                "401" in m -> Fallo("el token no es válido (Ajustes)")
                else -> e
            }
        }
        if (!json.optBoolean("success", true)) throw Fallo("Travelpayouts: ${json.optString("error").ifBlank { "token no válido" }}")
        val datos = json.optJSONArray("data") ?: return@withContext emptyList()
        val vueltaRango = v.vuelta?.let { rango(it, v.flexDias) }
        val ofertas = (0 until datos.length()).mapNotNull { i ->
            val d = datos.optJSONObject(i) ?: return@mapNotNull null
            val fIda = runCatching { LocalDate.parse(d.optString("departure_at").take(10)) }.getOrNull() ?: return@mapNotNull null
            if (fIda < desde || fIda > hasta) return@mapNotNull null
            val fVuelta = d.optString("return_at").take(10).takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (vueltaRango != null && (fVuelta == null || fVuelta < vueltaRango.first || fVuelta > vueltaRango.second)) return@mapNotNull null
            val precio = d.optDouble("price").takeIf { !it.isNaN() } ?: return@mapNotNull null
            val escalas = d.optInt("transfers", 0)
            val aerolinea = d.optString("airline")
            val detalle = buildString {
                append("Ida ${fIda.format(CORTA)}")
                fVuelta?.let { append(" · vuelta ${it.format(CORTA)}") }
                append(" · ").append(if (escalas == 0) "directo" else "$escalas escala${if (escalas > 1) "s" else ""}")
                if (aerolinea.isNotBlank()) append(" · $aerolinea")
            }
            Oferta(
                tienda = nombreAerolinea(aerolinea),
                precio = precio * v.pasajeros,
                url = "https://www.aviasales.com" + d.optString("link"),
                titulo = "${v.origen} → ${v.destino}",
                fuente = "Travelpayouts",
                detalle = detalle,
            )
        }.sortedBy { it.precio }.take(5)
        if (ofertas.isEmpty() && datos.length() > 0) {
            // Nada en esas fechas, pero sí en el mes: se dice la opción más cercana.
            val ida = LocalDate.parse(v.ida)
            val cercana = (0 until datos.length()).mapNotNull { datos.optJSONObject(it) }
                .mapNotNull { d -> runCatching { LocalDate.parse(d.optString("departure_at").take(10)) to d }.getOrNull() }
                .minByOrNull { (f, d) -> Math.abs(f.toEpochDay() - ida.toEpochDay()) * 10_000 + d.optDouble("price") }
            if (cercana != null) {
                val (f, d) = cercana
                val vu = d.optString("return_at").take(10).takeIf { it.length == 10 }?.let { " · vuelta " + LocalDate.parse(it).format(CORTA) }.orEmpty()
                throw Fallo("no hay precio guardado para esos días. Lo más cercano: ida ${f.format(CORTA)}$vu, ${(d.optDouble("price") * v.pasajeros).toInt()} €. Amplía el margen de días para incluirlo")
            }
        }
        ofertas
    }

    private fun nombreAerolinea(iata: String) = when (iata.uppercase()) {
        "IB" -> "Iberia"; "I2" -> "Iberia Express"; "VY" -> "Vueling"; "UX" -> "Air Europa"; "FR" -> "Ryanair"
        "U2" -> "easyJet"; "V7" -> "Volotea"; "NT" -> "Binter"; "TP" -> "TAP"; "AF" -> "Air France"; "LH" -> "Lufthansa"
        "BA" -> "British Airways"; "KL" -> "KLM"; "W6" -> "Wizz Air"; "LV" -> "Level"; "AZ" -> "ITA"; "EW" -> "Eurowings"
        "" -> "Vuelo"
        else -> iata
    }

    // ------------------------------------------------------------------ enlaces para mirar a mano

    fun googleFlights(v: Vuelo): String {
        val q = buildString {
            append("Vuelos de ${v.origen} a ${v.destino} el ${v.ida}")
            v.vuelta?.let { append(" vuelta el $it") } ?: append(" solo ida")
        }
        return "https://www.google.com/travel/flights?hl=es&curr=EUR&q=" + URLEncoder.encode(q, "UTF-8")
    }

    fun skyscanner(v: Vuelo): String {
        fun f(s: String) = LocalDate.parse(s).format(DateTimeFormatter.ofPattern("yyMMdd"))
        val vuelta = v.vuelta?.let { "${f(it)}/" }.orEmpty()
        return "https://www.skyscanner.es/transporte/vuelos/${v.origen.lowercase()}/${v.destino.lowercase()}/${f(v.ida)}/$vuelta?adultsv2=${v.pasajeros}"
    }
}
