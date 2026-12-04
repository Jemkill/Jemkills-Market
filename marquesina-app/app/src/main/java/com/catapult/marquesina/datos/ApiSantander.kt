package com.catapult.marquesina.datos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant

/**
 * Portal de datos abiertos del Ayuntamiento de Santander (https://datos.santander.es).
 * No necesita clave. Los tiempos de llegada se actualizan cada pocos segundos.
 */
object ApiSantander {

    private const val BASE = "https://datos.santander.es/api/rest/datasets/"

    // El recorrido de las líneas viene en UTM ED50 y las paradas en ETRS89: diferencia media medida entre ambos.
    private const val ED50_A_ETRS89_X = -106.17
    private const val ED50_A_ETRS89_Y = -205.69

    suspend fun descargar(conjunto: String, elementos: Int, consulta: String? = null): String =
        withContext(Dispatchers.IO) {
            val q = consulta?.let { "&query=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
            val con = URL("$BASE$conjunto.json?items=$elementos$q").openConnection() as HttpURLConnection
            con.connectTimeout = 15_000
            con.readTimeout = 30_000
            con.setRequestProperty("Accept", "application/json")
            try {
                if (con.responseCode !in 200..299) error("El servidor respondió ${con.responseCode}")
                con.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            } finally {
                con.disconnect()
            }
        }

    private fun recursos(json: String): JSONArray = JSONObject(json).optJSONArray("resources") ?: JSONArray()

    private inline fun <T> JSONArray.mapa(f: (JSONObject) -> T?): List<T> =
        (0 until length()).mapNotNull { i -> optJSONObject(i)?.let(f) }

    /** El conjunto de líneas trae alguna «Ñ» estropeada (llega como �). */
    private fun arreglar(texto: String): String = texto.replace('�', 'Ñ').trim()

    // ---- Conversión de los JSON (también se usa al leer la caché) ----

    fun leerParadas(json: String): Map<Int, Parada> = recursos(json).mapa { o ->
        val numero = o.optString("ayto:numero").toIntOrNull() ?: return@mapa null
        val lat = o.optString("wgs84_pos:lat").toDoubleOrNull() ?: return@mapa null
        val lon = o.optString("wgs84_pos:long").toDoubleOrNull() ?: return@mapa null
        Parada(
            numero = numero,
            nombre = o.optString("ayto:parada").replace(Regex("\\s+"), " ").trim(),
            sentido = o.optString("ayto:sentido").trim(),
            direccion = o.optString("vivo:address1").trim(),
            lat = lat,
            lon = lon,
        )
    }.associateBy { it.numero }

    fun leerLineas(json: String): List<Linea> = recursos(json).mapa { o ->
        val etiqueta = o.optString("ayto:numero").trim().ifEmpty { return@mapa null }
        Linea(etiqueta, arreglar(o.optString("dc:name")))
    }.sortedWith(compareBy(OrdenLineas) { it.etiqueta })

    fun leerRecorridos(json: String, paradas: Map<Int, Parada>): List<Recorrido> {
        data class Fila(val linea: String, val ruta: String, val sentido: Int, val p: ParadaEnRecorrido)
        val filas = recursos(json).mapa { o ->
            val linea = o.optString("dc:EtiquetaLinea").trim().ifEmpty { return@mapa null }
            val numero = o.optString("ayto:NParada").toIntOrNull() ?: return@mapa null
            val conocida = paradas[numero]
            val (lat, lon) = if (conocida != null) conocida.lat to conocida.lon else {
                val x = o.optString("ayto:PosX").toDoubleOrNull() ?: return@mapa null
                val y = o.optString("ayto:PosY").toDoubleOrNull() ?: return@mapa null
                Geo.utmALatLon(x + ED50_A_ETRS89_X, y + ED50_A_ETRS89_Y)
            }
            Fila(
                linea = linea,
                ruta = o.optString("ayto:Ruta"),
                sentido = o.optString("ayto:SentidoRuta").toIntOrNull() ?: 1,
                p = ParadaEnRecorrido(
                    numero = numero,
                    nombre = conocida?.nombre ?: o.optString("ayto:NombreParada").trim(),
                    metros = o.optString("ayto:PuntoKM").toIntOrNull() ?: 0,
                    lat = lat,
                    lon = lon,
                ),
            )
        }
        return filas.groupBy { Triple(it.linea, it.ruta, it.sentido) }.map { (k, v) ->
            Recorrido(k.first, k.second, k.third, v.map { it.p }.sortedBy { it.metros })
        }
    }

    fun leerEstimaciones(json: String): List<Estimacion> = recursos(json).mapa { o ->
        val parada = o.optString("ayto:paradaId").toIntOrNull() ?: return@mapa null
        val base = runCatching { Instant.parse(o.optString("ayto:fechActual")).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
        fun llegada(campo: String) = o.optString(campo).toLongOrNull()?.let { base + it * 1000 }
        Estimacion(
            parada = parada,
            linea = o.optString("ayto:etiqLinea").trim(),
            llegada1 = llegada("ayto:tiempo1"),
            destino1 = o.optString("ayto:destino1").trim(),
            distancia1 = o.optString("ayto:distancia1").toIntOrNull(),
            llegada2 = llegada("ayto:tiempo2"),
            destino2 = o.optString("ayto:destino2").trim(),
            distancia2 = o.optString("ayto:distancia2").toIntOrNull(),
        )
    }.sortedWith(compareBy<Estimacion> { it.llegada1 ?: Long.MAX_VALUE })

    // ---- Consultas directas ----

    suspend fun estimacionesDe(parada: Int): List<Estimacion> =
        leerEstimaciones(descargar("control_flotas_estimaciones", 100, "ayto\\:paradaId:$parada"))
}
