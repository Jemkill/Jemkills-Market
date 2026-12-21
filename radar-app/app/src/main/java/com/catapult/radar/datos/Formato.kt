package com.catapult.radar.datos

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object Formato {
    private fun miles(n: Int): String {
        val s = kotlin.math.abs(n).toString().reversed().chunked(3).joinToString("\u202F").reversed()
        return if (n < 0) "−$s" else s
    }

    fun altitud(a: Avion, u: Unidades): String = when {
        a.enTierra -> "En tierra"
        a.altitudPies == null -> "—"
        u == Unidades.AVIACION -> "${miles(a.altitudPies)} ft"
        else -> "${miles((a.altitudPies * 0.3048).roundToInt())} m"
    }

    fun velocidad(a: Avion, u: Unidades): String {
        val v = a.velocidadNudos ?: return "—"
        return if (u == Unidades.AVIACION) "${v.roundToInt()} kt" else "${(v * 1.852).roundToInt()} km/h"
    }

    fun vertical(a: Avion, u: Unidades): String {
        val v = a.verticalPiesMin ?: return "—"
        if (kotlin.math.abs(v) < 64) return "Nivelado"
        val flecha = if (v > 0) "↑" else "↓"
        return if (u == Unidades.AVIACION) "$flecha ${miles(kotlin.math.abs(v))} ft/min"
        else "$flecha ${"%.1f".format(kotlin.math.abs(v) * 0.00508)} m/s"
    }

    fun rumbo(a: Avion): String {
        val r = a.rumbo ?: return "—"
        val puntos = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
        return "${r.roundToInt()}° ${puntos[((r + 22.5) / 45).toInt() % 8]}"
    }

    fun distancia(km: Double, u: Unidades): String =
        if (u == Unidades.AVIACION) "${(km / 1.852).roundToInt()} NM" else "${km.roundToInt()} km"

    /** Distancia ortodrómica en km. */
    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }

    /**
     * Color según la altitud (en pies), de naranja (bajo) a verde, cian, azul y violeta (crucero alto).
     * Devuelve un entero ARGB.
     */
    fun colorAltitud(a: Avion): Int = colorAltitud(a.altitudPies, a.enTierra)

    fun colorAltitud(altitudPies: Int?, enTierra: Boolean): Int {
        if (enTierra) return 0xFF94A3B8.toInt()
        val alt = altitudPies ?: return 0xFFCBD5E1.toInt()
        val paradas = listOf(
            0 to 0xFFFB923C, 4_000 to 0xFFFACC15, 10_000 to 0xFFA3E635,
            20_000 to 0xFF2DD4BF, 30_000 to 0xFF38BDF8, 38_000 to 0xFF818CF8, 45_000 to 0xFFE879F9,
        )
        if (alt <= paradas.first().first) return paradas.first().second.toInt()
        for (i in 1 until paradas.size) {
            val (a1, c1) = paradas[i - 1]
            val (a2, c2) = paradas[i]
            if (alt <= a2) return mezclar(c1.toInt(), c2.toInt(), (alt - a1).toFloat() / (a2 - a1))
        }
        return paradas.last().second.toInt()
    }

    private fun mezclar(c1: Int, c2: Int, t: Float): Int {
        fun canal(c: Int, s: Int) = (c shr s) and 0xFF
        fun m(s: Int) = (canal(c1, s) + (canal(c2, s) - canal(c1, s)) * t).roundToInt()
        return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    fun hexColor(c: Int) = String.format("#%06X", c and 0xFFFFFF)
}
