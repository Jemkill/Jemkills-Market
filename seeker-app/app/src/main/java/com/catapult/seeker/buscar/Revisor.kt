package com.catapult.seeker.buscar

import android.content.Context
import android.util.Log
import com.catapult.seeker.datos.Ajustes
import com.catapult.seeker.datos.Almacen
import com.catapult.seeker.datos.Deseo
import com.catapult.seeker.datos.Oferta
import com.catapult.seeker.datos.Tipo
import com.catapult.seeker.trabajo.Avisos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Revisa un deseo con todas las fuentes, guarda el resultado y avisa si es buen momento. */
object Revisor {

    private const val TAG = "Seeker"

    data class Resultado(val ofertas: List<Oferta>, val errores: List<String>)

    suspend fun revisar(contexto: Context, id: String) {
        val deseo = Almacen.buscar(id) ?: return
        val a = Ajustes.actual
        val r = when (deseo.tipo) {
            Tipo.PRODUCTO -> producto(deseo, a)
            Tipo.VUELO -> vuelo(deseo, a)
            Tipo.ALOJAMIENTO -> conIA(deseo, a) { e -> IA.alojamiento(a, deseo.alojamiento!!, e) }
            Tipo.EVENTO -> conIA(deseo, a) { e -> IA.evento(a, deseo.evento!!, e) }
        }
        val ahora = System.currentTimeMillis()
        val error = if (r.ofertas.isEmpty()) r.errores.distinct().joinToString("\n").ifBlank { "No se ha encontrado ningún precio" } else null
        val (motivo, avisado) = decidirAviso(deseo, r.ofertas, a.bajadaMinima)
        Almacen.aplicarRevision(id, r.ofertas, error, avisado, ahora)
        if (motivo != null) {
            val actualizado = Almacen.buscar(id) ?: return
            Avisos.precio(contexto, actualizado, motivo)
        }
    }

    // ------------------------------------------------------------------ fuentes

    private suspend fun producto(d: Deseo, a: Ajustes.Valores): Resultado = coroutineScope {
        val errores = java.util.Collections.synchronizedList(mutableListOf<String>())
        val excluir = (a.excluir + d.excluir).distinct()
        val tareas = mutableListOf<kotlinx.coroutines.Deferred<List<Oferta>>>()
        // 1. Las páginas que el usuario ha guardado: se cuentan siempre (las ha elegido él).
        for (url in d.enlaces) tareas += async(Dispatchers.IO) {
            try {
                val l = PrecioWeb.leer(url)
                if (l == null) { errores += "${Http.tienda(url)}: no se encuentra el precio en la página"; emptyList() }
                else listOf(Oferta(Http.tienda(url), l.precio, url, l.titulo, if (l.disponible) "Enlace" else "Enlace (agotado)"))
            } catch (e: Exception) {
                errores += "${Http.tienda(url)}: ${e.message}"; emptyList()
            }
        }
        // 2. Búsqueda en las tiendas fiables de su categoría.
        val tiendas = Tiendas.para(d.categoriaEfectiva, a.tiendasApagadas, a.tiendasExtra)
        if (d.buscarEnTiendas) tareas += async {
            try { BuscadorTiendas.buscar(d.nombre, tiendas, excluir) } catch (e: Exception) { errores += "Búsqueda: ${e.message}"; emptyList() }
        }
        val primeras = tareas.awaitAll().flatten()
        // 3. Gemini con Google, si hay clave y las tiendas han dado poco (llega también a las que bloquean a
        //    las apps). Solo entonces: la búsqueda de Google de la clave gratis tiene poco cupo al día.
        val tiendasConPrecio = primeras.map { it.tienda }.distinct().size
        val deGemini = if (d.buscarEnTiendas && IA.hayAlguna(a) && tiendasConPrecio < 3) {
            IA.producto(a, d.nombre, tiendas.map { it.dominio }, excluir, errores).ifEmpty { anteriores(d, primeras) }
        } else emptyList()
        val todas = primeras + deGemini
        // Las agotadas de los enlaces se enseñan pero no cuentan como mejor precio.
        val validas = todas.filterNot { it.fuente.endsWith("(agotado)") }
        val unicas = validas.groupBy { normalizarUrl(it.url) }.map { (_, l) -> l.first() }
        Resultado(unicas.sortedBy { it.precio }, errores)
    }

    private const val ANTERIOR = "de la revisión anterior"
    private val FUENTES_FIJAS = listOf("Enlace", "Tiendas", "Ryanair", "Travelpayouts")

    /**
     * Si esta vez las IAs no han podido (sin cupo, sin respuesta), se conservan una sola vez los precios que
     * encontraron en la revisión anterior, marcados, para que no desaparezcan de golpe.
     */
    private fun anteriores(d: Deseo, nuevas: List<Oferta>): List<Oferta> {
        val urls = nuevas.map { it.url }.toSet()
        return d.ofertas
            .filter { o -> FUENTES_FIJAS.none { o.fuente.startsWith(it) } && ANTERIOR !in o.detalle && o.url !in urls }
            .map { it.copy(detalle = listOf(it.detalle, ANTERIOR).filter { t -> t.isNotBlank() }.joinToString(" · ")) }
    }

    /** Alojamientos y entradas: no hay API gratis, solo la cadena de IAs. */
    private suspend fun conIA(d: Deseo, a: Ajustes.Valores, buscar: suspend (MutableList<String>) -> List<Oferta>): Resultado {
        if (d.alojamiento == null && d.evento == null) return Resultado(emptyList(), listOf("Faltan los datos"))
        if (!IA.hayAlguna(a)) return Resultado(emptyList(), listOf("Para alojamientos y entradas hace falta una IA en Ajustes (Mistral o Gemini, gratis)"))
        val errores = java.util.Collections.synchronizedList(mutableListOf<String>())
        val l = buscar(errores).ifEmpty { anteriores(d, emptyList()) }
        if (l.isEmpty() && errores.isEmpty()) errores += "Las IAs no han encontrado precios"
        return Resultado(l.sortedBy { it.precio }, errores)
    }

    private suspend fun vuelo(d: Deseo, a: Ajustes.Valores): Resultado = coroutineScope {
        val v = d.vuelo ?: return@coroutineScope Resultado(emptyList(), listOf("Faltan los datos del vuelo"))
        val errores = java.util.Collections.synchronizedList(mutableListOf<String>())
        val tareas = mutableListOf<kotlinx.coroutines.Deferred<List<Oferta>>>()
        if (a.usarRyanair) tareas += async {
            try { Vuelos.ryanair(v) } catch (e: Exception) { Log.d(TAG, "Ryanair: ${e.message}"); emptyList() }
        }
        if (a.tokenTravelpayouts.isNotBlank()) tareas += async {
            try { Vuelos.travelpayouts(a.tokenTravelpayouts, v) } catch (e: Exception) { errores += "Travelpayouts: ${e.message}"; emptyList() }
        }
        if (tareas.isEmpty() && !IA.hayAlguna(a)) return@coroutineScope Resultado(emptyList(), listOf("Activa alguna fuente de vuelos en Ajustes"))
        val primeras = tareas.awaitAll().flatten()
        // Gemini solo si las demás no encuentran nada (poco cupo gratis de búsquedas de Google).
        val todas = if (primeras.isEmpty() && IA.hayAlguna(a)) IA.vuelo(a, v, errores) else primeras
        if (todas.isEmpty() && errores.isEmpty()) errores += "No hay vuelos con esas fechas en las fuentes activas" +
            if (a.tokenTravelpayouts.isBlank() && !IA.hayAlguna(a)) " (solo Ryanair: añade Travelpayouts o una IA en Ajustes para el resto de aerolíneas)" else ""
        Resultado(todas.sortedBy { it.precio }, errores)
    }

    private fun normalizarUrl(u: String) = u.substringBefore('#').substringBefore('?').trimEnd('/').lowercase()

    // ------------------------------------------------------------------ cuándo avisar

    /**
     * Devuelve el texto del aviso (o null) y el nuevo «último precio avisado». Avisa si baja del precio
     * objetivo, si marca un mínimo histórico o si baja al menos un X % desde la revisión anterior; y no
     * repite el aviso por el mismo precio. Si el precio vuelve a subir, se olvida el último aviso.
     */
    fun decidirAviso(d: Deseo, nuevas: List<Oferta>, bajadaMinima: Int): Pair<String?, Double?> {
        val mejor = nuevas.minByOrNull { it.precio } ?: return null to d.ultimoAvisado
        val p = mejor.precio
        val factor = 1 - bajadaMinima / 100.0
        val anterior = d.mejor?.precio
        val minimo = d.minimoHistorico
        val motivo = when {
            d.objetivo != null && p <= d.objetivo -> "Por debajo de tu precio (${Texto.euros(d.objetivo)})"
            minimo != null && d.historial.size >= 2 && p < minimo * factor -> "¡Mínimo histórico! Antes lo más bajo era ${Texto.euros(minimo)}"
            anterior != null && p <= anterior * factor -> "Ha bajado un ${(((anterior - p) / anterior) * 100).toInt()} % (antes ${Texto.euros(anterior)})"
            else -> null
        }
        val avisadoAntes = d.ultimoAvisado
        return when {
            motivo != null && (avisadoAntes == null || p < avisadoAntes - 0.009) -> motivo to p
            avisadoAntes != null && p > avisadoAntes * (2 - factor) -> null to null // ha vuelto a subir
            else -> null to avisadoAntes
        }
    }

    /** Valoración del precio actual frente al historial (últimos 30 días). */
    enum class Momento(val texto: String) { MINIMO("Mejor precio visto"), BUENO("Buen momento"), NORMAL("Precio normal"), CARO("Caro ahora") }

    fun momento(d: Deseo): Momento? {
        val actual = d.mejor?.precio ?: return null
        val desde = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val recientes = d.historial.filter { it.fecha >= desde }.map { it.precio }
        if (recientes.size < 3) return null
        val media = recientes.average()
        return when {
            actual <= recientes.min() + 0.009 && actual < media -> Momento.MINIMO
            actual <= media * 0.96 -> Momento.BUENO
            actual >= media * 1.04 -> Momento.CARO
            else -> Momento.NORMAL
        }
    }

    /** Revisa toda la lista (de uno en uno, para no saturar las webs). */
    suspend fun revisarTodo(contexto: Context) = withContext(Dispatchers.IO) {
        for (d in Almacen.deseos.value.filter { it.activo }) {
            runCatching { revisar(contexto, d.id) }.onFailure { Log.w(TAG, "Revisión de ${d.nombre}: ${it.message}") }
        }
    }
}
