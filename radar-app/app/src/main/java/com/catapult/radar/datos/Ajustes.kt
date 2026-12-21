package com.catapult.radar.datos

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

enum class Unidades(val titulo: String) { METRICAS("Métricas (m, km/h)"), AVIACION("Aviación (ft, kt)") }
enum class EstiloMapa(val titulo: String, val url: String) {
    // El «dark» de OpenFreeMap recoloreado en azul noche (radar-app/estilos/oscuro.py): el original era casi negro.
    OSCURO("Oscuro", "asset://estilo_oscuro.json"),
    CLARO("Claro", "https://tiles.openfreemap.org/styles/positron"),
    DETALLADO("Detallado", "https://tiles.openfreemap.org/styles/liberty"),
}

data class Favorito(val hex: String, val nombre: String)

data class Preferencias(
    val unidades: Unidades = Unidades.METRICAS,
    val estilo: EstiloMapa = EstiloMapa.OSCURO,
    val etiquetas: Boolean = true,
    val ocultarTierra: Boolean = false,
    val intervalo: Int = 6,          // segundos entre actualizaciones
    val estela: Boolean = true,
)

/** Ajustes en SharedPreferences «radar». */
class Ajustes(contexto: Context) {
    private val sp: SharedPreferences = contexto.getSharedPreferences("radar", Context.MODE_PRIVATE)

    fun leer() = Preferencias(
        unidades = runCatching { Unidades.valueOf(sp.getString("unidades", null)!!) }.getOrDefault(Unidades.METRICAS),
        estilo = runCatching { EstiloMapa.valueOf(sp.getString("estilo", null)!!) }.getOrDefault(EstiloMapa.OSCURO),
        etiquetas = sp.getBoolean("etiquetas", true),
        ocultarTierra = sp.getBoolean("ocultar_tierra", false),
        intervalo = sp.getInt("intervalo", 6),
        estela = sp.getBoolean("estela", true),
    )

    fun guardar(p: Preferencias) = sp.edit {
        putString("unidades", p.unidades.name)
        putString("estilo", p.estilo.name)
        putBoolean("etiquetas", p.etiquetas)
        putBoolean("ocultar_tierra", p.ocultarTierra)
        putInt("intervalo", p.intervalo)
        putBoolean("estela", p.estela)
    }

    /** Última posición del mapa: (lat, lon, zoom). Por defecto, la península entera. */
    fun camara(): Triple<Double, Double, Double> = Triple(
        sp.getFloat("cam_lat", 40.2f).toDouble(),
        sp.getFloat("cam_lon", -3.7f).toDouble(),
        sp.getFloat("cam_zoom", 5.6f).toDouble(),
    )

    fun guardarCamara(lat: Double, lon: Double, zoom: Double) = sp.edit {
        putFloat("cam_lat", lat.toFloat()); putFloat("cam_lon", lon.toFloat()); putFloat("cam_zoom", zoom.toFloat())
    }

    fun favoritos(): List<Favorito> = sp.getStringSet("favoritos", emptySet())!!
        .mapNotNull { s -> s.split('|', limit = 2).takeIf { it.size == 2 }?.let { Favorito(it[0], it[1]) } }
        .sortedBy { it.nombre }

    fun guardarFavoritos(l: List<Favorito>) = sp.edit {
        putStringSet("favoritos", l.map { "${it.hex}|${it.nombre}" }.toSet())
    }
}
