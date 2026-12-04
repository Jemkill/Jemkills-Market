package com.catapult.marquesina.datos

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object Geo {

    /** Distancia en metros entre dos puntos (fórmula del haversino). */
    fun metros(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun textoDistancia(m: Double): String = when {
        m < 1000 -> "${(m / 10).toInt() * 10} m"
        else -> String.format(java.util.Locale.forLanguageTag("es-ES"), "%.1f km", m / 1000)
    }

    /**
     * Convierte coordenadas UTM ETRS89 (huso 30 norte, el de Santander) a latitud y longitud.
     * Solo se usa para las pocas paradas del recorrido que no vienen en el conjunto de paradas.
     */
    fun utmALatLon(x: Double, y: Double, huso: Int = 30): Pair<Double, Double> {
        val a = 6_378_137.0
        val f = 1 / 298.257222101
        val k0 = 0.9996
        val e2 = f * (2 - f)
        val ep2 = e2 / (1 - e2)
        val e1 = (1 - sqrt(1 - e2)) / (1 + sqrt(1 - e2))

        val xx = x - 500_000.0
        val m = y / k0
        val mu = m / (a * (1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2 * e2 * e2 / 256))
        val phi1 = mu + (3 * e1 / 2 - 27 * e1.pow(3) / 32) * sin(2 * mu) +
            (21 * e1 * e1 / 16 - 55 * e1.pow(4) / 32) * sin(4 * mu) +
            (151 * e1.pow(3) / 96) * sin(6 * mu) +
            (1097 * e1.pow(4) / 512) * sin(8 * mu)

        val n1 = a / sqrt(1 - e2 * sin(phi1).pow(2))
        val t1 = tan(phi1).pow(2)
        val c1 = ep2 * cos(phi1).pow(2)
        val r1 = a * (1 - e2) / (1 - e2 * sin(phi1).pow(2)).pow(1.5)
        val d = xx / (n1 * k0)

        val lat = phi1 - (n1 * tan(phi1) / r1) * (
            d * d / 2 -
                (5 + 3 * t1 + 10 * c1 - 4 * c1 * c1 - 9 * ep2) * d.pow(4) / 24 +
                (61 + 90 * t1 + 298 * c1 + 45 * t1 * t1 - 252 * ep2 - 3 * c1 * c1) * d.pow(6) / 720
            )
        val lon0 = Math.toRadians((huso - 1) * 6 - 180 + 3.0)
        val lon = lon0 + (
            d - (1 + 2 * t1 + c1) * d.pow(3) / 6 +
                (5 - 2 * c1 + 28 * t1 - 3 * c1 * c1 + 8 * ep2 + 24 * t1 * t1) * d.pow(5) / 120
            ) / cos(phi1)
        return Math.toDegrees(lat) to Math.toDegrees(lon)
    }
}
