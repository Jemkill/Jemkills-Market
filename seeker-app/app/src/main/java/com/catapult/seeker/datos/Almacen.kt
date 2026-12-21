package com.catapult.seeker.datos

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * La lista de deseos, guardada en un único JSON (`files/deseos.json`). La comparten la pantalla y la
 * revisión en segundo plano (mismo proceso), así que todo cambio pasa por el candado.
 */
object Almacen {

    private lateinit var archivo: File
    private val candado = Mutex()
    private val _deseos = MutableStateFlow<List<Deseo>>(emptyList())
    val deseos: StateFlow<List<Deseo>> = _deseos.asStateFlow()

    /** Máximo de puntos de historial por deseo (con revisiones cada hora son ~3 semanas). */
    private const val MAX_HISTORIAL = 600

    fun iniciar(contexto: Context) {
        if (::archivo.isInitialized) return
        archivo = File(contexto.filesDir, "deseos.json")
        _deseos.value = runCatching { if (archivo.exists()) Json.deseos(archivo.readText()) else emptyList() }.getOrDefault(emptyList())
    }

    fun buscar(id: String): Deseo? = _deseos.value.firstOrNull { it.id == id }

    fun nuevoId(): String = UUID.randomUUID().toString()

    suspend fun guardar(deseo: Deseo) = cambiar { lista ->
        if (lista.any { it.id == deseo.id }) lista.map { if (it.id == deseo.id) deseo else it } else listOf(deseo) + lista
    }

    suspend fun borrar(id: String) = cambiar { lista -> lista.filterNot { it.id == id } }

    suspend fun actualizar(id: String, cambio: (Deseo) -> Deseo) = cambiar { lista -> lista.map { if (it.id == id) cambio(it) else it } }

    /** Guarda el resultado de una revisión sobre lo que haya ahora (por si se ha editado mientras). */
    suspend fun aplicarRevision(id: String, ofertas: List<Oferta>, error: String?, avisado: Double?, cuando: Long) = actualizar(id) { d ->
        val mejor = ofertas.minByOrNull { it.precio }
        val historial = if (mejor == null) d.historial else (d.historial + Punto(cuando, mejor.precio, mejor.tienda)).takeLast(MAX_HISTORIAL)
        d.copy(
            // Si esta vez no se ha encontrado nada, se conservan las ofertas anteriores (con el error a la vista).
            ofertas = ofertas.ifEmpty { d.ofertas },
            historial = historial,
            ultimaRevision = cuando,
            ultimoError = error,
            ultimoAvisado = avisado,
        )
    }

    private suspend fun cambiar(cambio: (List<Deseo>) -> List<Deseo>) = withContext(Dispatchers.IO) {
        candado.withLock {
            val nueva = cambio(_deseos.value)
            _deseos.value = nueva
            val temporal = File(archivo.parentFile, "deseos.json.tmp")
            temporal.writeText(Json.texto(nueva))
            if (!temporal.renameTo(archivo)) {
                archivo.writeText(temporal.readText()); temporal.delete()
            }
            Unit
        }
    }
}
