package com.tesela.widgets.datos

import android.content.Context
import androidx.core.content.edit
import com.tesela.widgets.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class Lugar(val nombre: String, val latitud: Double, val longitud: Double) {
    /** «Valladolid, Castilla y León (España)» → «Valladolid». */
    val nombreCorto: String get() = nombre.substringBefore(',').substringBefore(" (").trim()
}

data class LecturaTiempo(
    val temperatura: Double,
    val codigo: Int,
    val esDeDia: Boolean,
    val maxima: Double?,
    val minima: Double?,
    val momento: Long,
) {
    val temperaturaTexto: String get() = "${temperatura.roundToInt()}°"
    val minMaxTexto: String?
        get() = if (maxima != null && minima != null) "↓${minima.roundToInt()}°  ↑${maxima.roundToInt()}°" else null
}

enum class ModoUbicacion { AUTOMATICA, MANUAL }

/** Ubicación elegida y última lectura del tiempo (SharedPreferences: los widgets la leen al instante). */
object AlmacenTiempo {
    private fun prefs(contexto: Context) = contexto.getSharedPreferences("tiempo", Context.MODE_PRIVATE)

    fun modo(contexto: Context): ModoUbicacion =
        if (prefs(contexto).getString("modo", null) == "manual") ModoUbicacion.MANUAL else ModoUbicacion.AUTOMATICA

    fun guardarModo(contexto: Context, modo: ModoUbicacion) = prefs(contexto).edit {
        putString("modo", if (modo == ModoUbicacion.MANUAL) "manual" else "auto")
    }

    fun lugar(contexto: Context): Lugar? {
        val p = prefs(contexto)
        val nombre = p.getString("lugar", null) ?: return null
        if (!p.contains("lat") || !p.contains("lon")) return null
        return Lugar(
            nombre,
            Double.fromBits(p.getLong("lat", 0)),
            Double.fromBits(p.getLong("lon", 0)),
        )
    }

    /** Guarda el lugar; si cambia de sitio, la lectura anterior deja de valer. */
    fun guardarLugar(contexto: Context, lugar: Lugar) {
        val anterior = lugar(contexto)
        val haCambiado = anterior == null ||
            Math.abs(anterior.latitud - lugar.latitud) > 0.05 ||
            Math.abs(anterior.longitud - lugar.longitud) > 0.05
        prefs(contexto).edit {
            putString("lugar", lugar.nombre)
            putLong("lat", lugar.latitud.toRawBits())
            putLong("lon", lugar.longitud.toRawBits())
            putLong("lugar_momento", System.currentTimeMillis())
            if (haCambiado) remove("lectura")
        }
    }

    /** Cuándo se tomó la ubicación automática por última vez (para no pedirla a cada momento). */
    fun momentoLugar(contexto: Context): Long = prefs(contexto).getLong("lugar_momento", 0)

    fun lectura(contexto: Context): LecturaTiempo? {
        val json = prefs(contexto).getString("lectura", null) ?: return null
        return runCatching {
            val o = JSONObject(json)
            LecturaTiempo(
                temperatura = o.getDouble("t"),
                codigo = o.getInt("c"),
                esDeDia = o.getBoolean("d"),
                maxima = if (o.has("max")) o.getDouble("max") else null,
                minima = if (o.has("min")) o.getDouble("min") else null,
                momento = o.getLong("m"),
            )
        }.getOrNull()
    }

    fun guardarLectura(contexto: Context, l: LecturaTiempo) {
        val o = JSONObject()
            .put("t", l.temperatura)
            .put("c", l.codigo)
            .put("d", l.esDeDia)
            .put("m", l.momento)
        l.maxima?.let { o.put("max", it) }
        l.minima?.let { o.put("min", it) }
        prefs(contexto).edit { putString("lectura", o.toString()) }
    }
}

/**
 * Cliente de Open-Meteo (https://open-meteo.com): gratuito para uso no comercial y sin clave.
 * Solo se envían coordenadas redondeadas a 2 decimales (~1 km) o el texto de búsqueda de una ciudad.
 */
object OpenMeteo {
    suspend fun tiempoActual(latitud: Double, longitud: Double): LecturaTiempo = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                "&current=temperature_2m,weather_code,is_day" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
            latitud,
            longitud,
        )
        val raiz = JSONObject(descargar(url))
        val actual = raiz.getJSONObject("current")
        val diario = raiz.optJSONObject("daily")
        LecturaTiempo(
            temperatura = actual.getDouble("temperature_2m"),
            codigo = actual.getInt("weather_code"),
            esDeDia = actual.optInt("is_day", 1) == 1,
            maxima = diario?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeUnless { it.isNaN() },
            minima = diario?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeUnless { it.isNaN() },
            momento = System.currentTimeMillis(),
        )
    }

    suspend fun buscarLugares(texto: String): List<Lugar> = withContext(Dispatchers.IO) {
        val consulta = URLEncoder.encode(texto.trim(), "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$consulta&count=8&language=es&format=json"
        val resultados = JSONObject(descargar(url)).optJSONArray("results") ?: return@withContext emptyList()
        (0 until resultados.length()).map { i ->
            val r = resultados.getJSONObject(i)
            val partes = listOfNotNull(
                r.optString("name").takeIf { it.isNotBlank() },
                r.optString("admin1").takeIf { it.isNotBlank() && it != r.optString("name") },
            )
            val pais = r.optString("country").takeIf { it.isNotBlank() }
            Lugar(
                nombre = partes.joinToString(", ") + (pais?.let { " ($it)" } ?: ""),
                latitud = r.getDouble("latitude"),
                longitud = r.getDouble("longitude"),
            )
        }
    }

    private fun descargar(direccion: String): String {
        val conexion = URL(direccion).openConnection() as HttpURLConnection
        try {
            conexion.connectTimeout = 15_000
            conexion.readTimeout = 15_000
            conexion.setRequestProperty("User-Agent", "Tesela-widgets/1.0 (Android)")
            val codigo = conexion.responseCode
            if (codigo != HttpURLConnection.HTTP_OK) throw IOException("Open-Meteo respondió $codigo")
            return conexion.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conexion.disconnect()
        }
    }
}

/** Traducción de los códigos WMO de Open-Meteo a texto e icono. */
object CodigosTiempo {
    fun descripcion(codigo: Int): String = when (codigo) {
        0 -> "Despejado"
        1 -> "Casi despejado"
        2 -> "Intervalos nubosos"
        3 -> "Nublado"
        45, 48 -> "Niebla"
        51, 53, 55 -> "Llovizna"
        56, 57 -> "Llovizna helada"
        61, 63 -> "Lluvia"
        65 -> "Lluvia fuerte"
        66, 67 -> "Lluvia helada"
        71, 73, 75, 77 -> "Nieve"
        80, 81 -> "Chubascos"
        82 -> "Chubascos fuertes"
        85, 86 -> "Chubascos de nieve"
        95 -> "Tormenta"
        96, 99 -> "Tormenta con granizo"
        else -> "—"
    }

    fun icono(codigo: Int, esDeDia: Boolean): Int = when (codigo) {
        0 -> if (esDeDia) R.drawable.ic_t_sol else R.drawable.ic_t_luna
        1, 2 -> if (esDeDia) R.drawable.ic_t_sol_nube else R.drawable.ic_t_luna_nube
        3 -> R.drawable.ic_t_nube
        45, 48 -> R.drawable.ic_t_niebla
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_t_lluvia
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_t_nieve
        95, 96, 99 -> R.drawable.ic_t_tormenta
        else -> R.drawable.ic_t_nube
    }
}
