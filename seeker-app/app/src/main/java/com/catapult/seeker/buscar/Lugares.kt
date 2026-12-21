package com.catapult.seeker.buscar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URLEncoder

/**
 * Ciudades y aeropuertos por su nombre («tokio» → Tokio TYO, Haneda HND, Narita NRT), con el
 * autocompletado público de Travelpayouts (sin token). Así no hace falta saberse los códigos IATA.
 */
object Lugares {

    data class Lugar(val codigo: String, val nombre: String, val pais: String, val esCiudad: Boolean, val ciudad: String) {
        /** «Tokio (TYO)» */
        val corto get() = "$nombre ($codigo)"
        /** «Todos los aeropuertos · Japón» / «Tokio, Japón» */
        val detalle get() = if (esCiudad) "Todos los aeropuertos · $pais" else listOf(ciudad, pais).filter { it.isNotBlank() }.joinToString(", ")
    }

    suspend fun buscar(texto: String): List<Lugar> = withContext(Dispatchers.IO) {
        val t = URLEncoder.encode(texto.trim(), "UTF-8")
        val json = JSONArray(Http.get(
            "https://autocomplete.travelpayouts.com/places2?term=$t&locale=es&types%5B%5D=city&types%5B%5D=airport",
            mapOf("Accept" to "application/json"),
        ))
        (0 until json.length()).mapNotNull { i ->
            val o = json.optJSONObject(i) ?: return@mapNotNull null
            val codigo = o.optString("code").takeIf { it.length == 3 } ?: return@mapNotNull null
            Lugar(
                codigo = codigo,
                nombre = o.optString("name").ifBlank { codigo },
                pais = o.optString("country_name"),
                esCiudad = o.optString("type") == "city",
                ciudad = o.optString("city_name"),
            )
        }.distinctBy { it.codigo to it.esCiudad }.take(6)
    }

    /** El lugar con ese código exacto, o null si no existe. */
    suspend fun porCodigo(codigo: String): Lugar? =
        runCatching { buscar(codigo) }.getOrDefault(emptyList()).firstOrNull { it.codigo.equals(codigo, ignoreCase = true) }
}
