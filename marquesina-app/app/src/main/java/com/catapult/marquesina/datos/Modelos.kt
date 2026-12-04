package com.catapult.marquesina.datos

/** Parada de autobús (conjunto `paradas_bus`). [numero] es el que figura en el poste. */
data class Parada(
    val numero: Int,
    val nombre: String,
    val sentido: String,
    val direccion: String,
    val lat: Double,
    val lon: Double,
)

/** Línea (conjunto `lineas_bus`). [etiqueta] es lo que se ve en el autobús: «1», «5C1», «E3», «LC»… */
data class Linea(
    val etiqueta: String,
    val nombre: String,
)

/** Una variante de recorrido de una línea (conjunto `lineas_bus_secuencia`), con sus paradas en orden. */
data class Recorrido(
    val linea: String,
    val ruta: String,
    val sentido: Int,
    val paradas: List<ParadaEnRecorrido>,
) {
    val destino: String get() = paradas.lastOrNull()?.nombre.orEmpty()
}

data class ParadaEnRecorrido(
    val numero: Int,
    val nombre: String,
    val metros: Int,
    val lat: Double,
    val lon: Double,
)

/**
 * Próximos autobuses de una línea en una parada (conjunto `control_flotas_estimaciones`).
 * Las horas de llegada van en milisegundos absolutos para que el contador siga bien aunque los datos tengan unos segundos.
 */
data class Estimacion(
    val parada: Int,
    val linea: String,
    val llegada1: Long?,
    val destino1: String,
    val distancia1: Int?,
    val llegada2: Long?,
    val destino2: String,
    val distancia2: Int?,
) {
    fun proximas(): List<Long> = listOfNotNull(llegada1, llegada2)
}

/** Datos que no cambian casi nunca y se guardan en caché. */
data class DatosRed(
    val paradas: Map<Int, Parada>,
    val lineas: List<Linea>,
    val recorridos: List<Recorrido>,
    val actualizado: Long,
) {
    /** Líneas que pasan por cada parada, ordenadas. */
    val lineasPorParada: Map<Int, List<String>> by lazy {
        val mapa = HashMap<Int, MutableSet<String>>()
        recorridos.forEach { r -> r.paradas.forEach { p -> mapa.getOrPut(p.numero) { mutableSetOf() }.add(r.linea) } }
        mapa.mapValues { (_, v) -> v.sortedWith(OrdenLineas) }
    }

    fun recorridosDe(linea: String): List<Recorrido> =
        recorridos.filter { it.linea == linea }.sortedWith(compareBy({ it.sentido }, { -it.paradas.size }))

    fun nombreLinea(etiqueta: String): String = lineas.firstOrNull { it.etiqueta == etiqueta }?.nombre.orEmpty()
}

/** Ordena «1, 2, 3, 5C1, 11, E1, LC, N1…»: primero por el número, después por las letras. */
object OrdenLineas : Comparator<String> {
    private val patron = Regex("^(\\D*)(\\d*)(.*)$")
    override fun compare(a: String, b: String): Int {
        val ma = patron.find(a)!!.groupValues
        val mb = patron.find(b)!!.groupValues
        // Las que empiezan por número van antes que las que empiezan por letra.
        val pa = ma[1]; val pb = mb[1]
        if (pa.isEmpty() != pb.isEmpty()) return if (pa.isEmpty()) -1 else 1
        if (pa != pb) return pa.compareTo(pb)
        val na = ma[2].toIntOrNull() ?: Int.MAX_VALUE
        val nb = mb[2].toIntOrNull() ?: Int.MAX_VALUE
        if (na != nb) return na.compareTo(nb)
        return ma[3].compareTo(mb[3])
    }
}
