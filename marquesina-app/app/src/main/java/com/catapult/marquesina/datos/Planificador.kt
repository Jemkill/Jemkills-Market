package com.catapult.marquesina.datos

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Busca cómo ir de una parada (o de la posición del usuario) a una parada de destino, en un autobús directo o con
 * un transbordo, y le pone tiempos reales: cuándo pasa el primer autobús, cuándo llegas a la parada del cambio y
 * cuándo pasa allí el segundo.
 *
 * El tiempo dentro del autobús se calcula con la distancia del recorrido y una velocidad media urbana, porque los datos
 * abiertos solo dan las dos próximas llegadas a cada parada, no los horarios.
 */
object Planificador {

    /** Velocidad comercial media del autobús urbano (paradas incluidas), en m/s ≈ 13 km/h. */
    private const val VELOCIDAD_BUS = 3.6
    /** A pie, en m/s, ya contando que las calles no van en línea recta. */
    private const val VELOCIDAD_PIE = 1.0
    private const val MINUTO = 60_000L

    data class Tramo(
        val recorrido: Recorrido,
        val subida: ParadaEnRecorrido,
        val bajada: ParadaEnRecorrido,
        val paradas: Int,
    ) {
        val linea get() = recorrido.linea
        val viajeMs: Long get() = ((bajada.metros - subida.metros).coerceAtLeast(0) / VELOCIDAD_BUS * 1000).toLong()
    }

    data class Opcion(
        /** Metros a pie hasta la primera parada (0 si sales de una parada concreta). */
        val caminarInicio: Int,
        val tramo1: Tramo,
        /** Metros a pie entre las dos paradas del transbordo (0 si es la misma). */
        val caminarTransbordo: Int = 0,
        val tramo2: Tramo? = null,
        /** Metros a pie desde la última parada hasta el destino (0 si el destino es una parada). */
        val caminarFinal: Int = 0,
    ) {
        val directa get() = tramo2 == null
        val estimadoMs: Long
            get() = (caminarInicio / VELOCIDAD_PIE * 1000).toLong() + tramo1.viajeMs +
                (tramo2?.let { (caminarTransbordo / VELOCIDAD_PIE * 1000).toLong() + it.viajeMs + 5 * MINUTO } ?: 0L) +
                pieMs(caminarFinal)
        val bajadaFinal get() = (tramo2 ?: tramo1).bajada
        val clave get() = "${tramo1.linea}>${tramo1.subida.numero}>${tramo2?.linea}>${tramo2?.subida?.numero}>${bajadaFinal.numero}"
    }

    /** Opción con tiempos reales. Las horas son milisegundos absolutos; null = no hay estimación todavía. */
    data class Resultado(
        val opcion: Opcion,
        val salida1: Long?,
        val llegadaTransbordo: Long?,
        val salida2: Long?,
        val llegada: Long?,
        /** Si el segundo autobús se coge dentro del tiempo de transbordo gratis desde que se paga el primero. */
        val transbordoGratis: Boolean?,
    ) {
        val orden: Long get() = llegada ?: (System.currentTimeMillis() + opcion.estimadoMs + 60 * MINUTO)
    }

    /** Parada de salida o de llegada, con lo que hay que andar desde/hasta el punto real. */
    data class Origen(val parada: Parada, val metrosAPie: Int)

    private fun pieMs(metros: Int): Long = (metros / VELOCIDAD_PIE * 1000).toLong()

    /** Paradas a menos de [radio] metros de un punto (para salir o para llegar); si no hay, la más cercana. */
    fun origenesCerca(red: DatosRed, lat: Double, lon: Double, radio: Int = 450, maximo: Int = 6): List<Origen> =
        red.paradas.values
            .map { Origen(it, Geo.metros(lat, lon, it.lat, it.lon).toInt()) }
            .filter { it.metrosAPie <= radio }
            .sortedBy { it.metrosAPie }
            .take(maximo)
            .ifEmpty {
                // Si no hay ninguna tan cerca, la más próxima.
                red.paradas.values.minByOrNull { Geo.metros(lat, lon, it.lat, it.lon) }
                    ?.let { listOf(Origen(it, Geo.metros(lat, lon, it.lat, it.lon).toInt())) }.orEmpty()
            }

    /** Rutas posibles sin mirar los tiempos reales, de la más rápida a la más lenta (máximo [maximo]). */
    fun buscar(red: DatosRed, origenes: List<Origen>, destinos: List<Origen>, metrosTransbordo: Int, maximo: Int = 8): List<Opcion> {
        // Dónde aparece cada parada en cada recorrido.
        val apariciones = HashMap<Int, MutableList<Pair<Recorrido, Int>>>()
        red.recorridos.forEach { r -> r.paradas.forEachIndexed { i, p -> apariciones.getOrPut(p.numero) { mutableListOf() }.add(r to i) } }

        // Metros a pie desde cada parada de llegada hasta el destino real.
        val aPieFinal = destinos.associate { it.parada.numero to it.metrosAPie }

        /** La parada de llegada de [r] después de [desde] que deja antes en el destino (autobús + andar), o -1. */
        fun indiceDestino(r: Recorrido, desde: Int): Int =
            (desde + 1 until r.paradas.size)
                .filter { r.paradas[it].numero in aPieFinal }
                .minByOrNull { (r.paradas[it].metros - r.paradas[desde].metros) / VELOCIDAD_BUS + aPieFinal.getValue(r.paradas[it].numero) / VELOCIDAD_PIE }
                ?: -1

        // Paradas cercanas a cada parada, para cambiar andando (se calculan solo las que se piden).
        val cercanas = HashMap<Int, List<Pair<Int, Int>>>()
        fun vecinas(numero: Int): List<Pair<Int, Int>> = cercanas.getOrPut(numero) {
            val p = red.paradas[numero] ?: return@getOrPut listOf(numero to 0)
            red.paradas.values.mapNotNull { q ->
                val m = Geo.metros(p.lat, p.lon, q.lat, q.lon).toInt()
                if (m <= metrosTransbordo) q.numero to m else null
            }
        }

        val mejores = HashMap<String, Opcion>()
        fun proponer(o: Opcion) {
            // Una opción por combinación de líneas: la más rápida.
            val k = "${o.tramo1.linea}>${o.tramo2?.linea}"
            val actual = mejores[k]
            if (actual == null || o.estimadoMs < actual.estimadoMs) mejores[k] = o
        }

        // Los destinos alcanzables en un solo autobús, para descartar transbordos absurdos.
        val lineasDirectas = mutableSetOf<String>()

        for (origen in origenes) {
            for ((r1, i) in apariciones[origen.parada.numero].orEmpty()) {
                if (i >= r1.paradas.lastIndex) continue
                val subida = r1.paradas[i]
                val jd = indiceDestino(r1, i)
                if (jd > 0) {
                    lineasDirectas += r1.linea
                    proponer(Opcion(origen.metrosAPie, Tramo(r1, subida, r1.paradas[jd], jd - i),
                        caminarFinal = aPieFinal.getValue(r1.paradas[jd].numero)))
                    continue
                }
                for (k in i + 1 until r1.paradas.size) {
                    val bajada = r1.paradas[k]
                    for ((vecina, metros) in vecinas(bajada.numero)) {
                        for ((r2, j) in apariciones[vecina].orEmpty()) {
                            if (r2.linea == r1.linea) continue
                            val d = indiceDestino(r2, j)
                            if (d < 0) continue
                            proponer(
                                Opcion(
                                    caminarInicio = origen.metrosAPie,
                                    tramo1 = Tramo(r1, subida, bajada, k - i),
                                    caminarTransbordo = metros,
                                    tramo2 = Tramo(r2, r2.paradas[j], r2.paradas[d], d - j),
                                    caminarFinal = aPieFinal.getValue(r2.paradas[d].numero),
                                )
                            )
                        }
                    }
                }
            }
        }

        val todas = mejores.values.filter { o -> o.directa || o.tramo2!!.linea !in lineasDirectas && o.tramo1.linea !in lineasDirectas }
        val directas = todas.filter { it.directa }.sortedBy { it.estimadoMs }
        val mejorDirecta = directas.firstOrNull()?.estimadoMs ?: Long.MAX_VALUE
        // Un transbordo solo merece la pena si no es mucho más lento que ir directo.
        val transbordos = todas.filter { !it.directa && it.estimadoMs < mejorDirecta + 10 * MINUTO }.sortedBy { it.estimadoMs }
        return (directas.take(maximo) + transbordos.take(maximo)).sortedBy { it.estimadoMs }.take(maximo)
    }

    /** Pide los tiempos reales de las paradas implicadas y calcula la hora de llegada de cada opción. */
    suspend fun conTiempos(opciones: List<Opcion>, minutosGratis: Int): List<Resultado> = coroutineScope {
        val paradas = opciones.flatMap { listOfNotNull(it.tramo1.subida.numero, it.tramo2?.subida?.numero) }.distinct()
        val estimaciones = paradas.map { n -> async { n to runCatching { ApiSantander.estimacionesDe(n) }.getOrDefault(emptyList()) } }
            .awaitAll().toMap()
        val ahora = System.currentTimeMillis()

        fun siguiente(parada: Int, linea: String, despuesDe: Long): Long? =
            estimaciones[parada].orEmpty().filter { it.linea == linea }
                .flatMap { it.proximas() }.filter { it >= despuesDe }.minOrNull()

        opciones.map { o ->
            val enParada = ahora + (o.caminarInicio / VELOCIDAD_PIE * 1000).toLong()
            val salida1 = siguiente(o.tramo1.subida.numero, o.tramo1.linea, enParada)
            val t2 = o.tramo2
            if (t2 == null) {
                Resultado(o, salida1, null, null, salida1?.plus(o.tramo1.viajeMs + pieMs(o.caminarFinal)), null)
            } else {
                val enCambio = salida1?.plus(o.tramo1.viajeMs)?.plus((o.caminarTransbordo / VELOCIDAD_PIE * 1000).toLong())
                val salida2 = enCambio?.let { siguiente(t2.subida.numero, t2.linea, it) }
                Resultado(
                    opcion = o,
                    salida1 = salida1,
                    llegadaTransbordo = enCambio,
                    salida2 = salida2,
                    llegada = salida2?.plus(t2.viajeMs + pieMs(o.caminarFinal)),
                    transbordoGratis = if (salida1 != null && salida2 != null) salida2 - salida1 <= minutosGratis * MINUTO else null,
                )
            }
        }.sortedBy { it.orden }
    }
}
