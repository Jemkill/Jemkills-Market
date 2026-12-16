package com.atajosbotones.app.lanzadera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * El tiempo de «De un vistazo» («☀️ 14°»). Lo da Open-Meteo (gratis, sin clave ni cuenta) a partir de la
 * ubicación aproximada del móvil (redondeada a ~1 km; no se manda nada más). Se pide como mucho cada
 * 30 min, al volver a la pantalla de inicio; si el dato tiene más de 3 h, no se enseña.
 */
object Tiempo {

    private const val CADA = 30 * 60_000L
    private const val CADUCA = 3 * 3600_000L
    private val hilo = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())
    @Volatile private var pidiendo = false

    private fun sp(c: Context) = c.getSharedPreferences("lanzadera", Context.MODE_PRIVATE)

    fun puede(c: Context) = c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Lo último que se supo, o null si no hay o es viejo. */
    fun texto(c: Context): String? {
        val p = sp(c)
        val hora = p.getLong("tiempo_hora", 0)
        if (System.currentTimeMillis() - hora > CADUCA) return null
        return p.getString("tiempo_texto", null)
    }

    /** Pide el tiempo si toca; [alTerminar] se llama en el hilo principal si ha cambiado algo. */
    fun actualizarSiToca(c: Context, alTerminar: () -> Unit) {
        val app = c.applicationContext
        if (pidiendo || !puede(app)) return
        if (System.currentTimeMillis() - sp(app).getLong("tiempo_intento", 0) < CADA) return
        pidiendo = true
        sp(app).edit().putLong("tiempo_intento", System.currentTimeMillis()).apply()
        ubicacion(app) { loc ->
            if (loc == null) {
                pidiendo = false
                return@ubicacion
            }
            hilo.execute {
                try {
                    val t = pedir(loc.latitude, loc.longitude)
                    if (t != null) {
                        sp(app).edit().putString("tiempo_texto", t).putLong("tiempo_hora", System.currentTimeMillis()).apply()
                        principal.post(alTerminar)
                    }
                } catch (_: Exception) {
                } finally {
                    pidiendo = false
                }
            }
        }
    }

    @Suppress("MissingPermission")
    private fun ubicacion(c: Context, listo: (Location?) -> Unit) {
        val lm = c.getSystemService(LocationManager::class.java)
        if (lm == null) {
            listo(null)
            return
        }
        val ultima = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } }
            .maxByOrNull { it.time }
        // Vale una de las últimas 6 h (para el tiempo, unos km dan igual).
        if (ultima != null && System.currentTimeMillis() - ultima.time < 6 * 3600_000L) {
            listo(ultima)
            return
        }
        if (Build.VERSION.SDK_INT >= 30 && try { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) } catch (_: Exception) { false }) {
            try {
                lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, hilo) { l -> listo(l ?: ultima) }
                return
            } catch (_: Exception) {
            }
        }
        listo(ultima)
    }

    private fun pedir(lat: Double, lon: Double): String? {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code,is_day&timezone=auto",
            lat, lon,
        )
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 10_000
        con.readTimeout = 10_000
        return try {
            if (con.responseCode != 200) return null
            val actual = JSONObject(con.inputStream.bufferedReader().readText()).getJSONObject("current")
            val grados = actual.getDouble("temperature_2m").roundToInt()
            val dia = actual.optInt("is_day", 1) == 1
            "${icono(actual.optInt("weather_code", 0), dia)} $grados°"
        } finally {
            con.disconnect()
        }
    }

    /** Códigos de la OMM (los que usa Open-Meteo) a un emoji. */
    private fun icono(codigo: Int, dia: Boolean): String = when (codigo) {
        0 -> if (dia) "☀️" else "🌙"
        1, 2 -> if (dia) "🌤️" else "☁️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 51..57, in 80..82 -> "🌦️"
        in 61..67 -> "🌧️"
        in 71..77, 85, 86 -> "🌨️"
        in 95..99 -> "⛈️"
        else -> "🌡️"
    }
}
