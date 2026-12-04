package com.catapult.marquesina.datos

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Paradas, líneas y recorridos. Se descargan la primera vez y se guardan en archivos; se vuelven a pedir cada pocos
 * días o cuando el usuario lo pide. Si no hay conexión se usa lo último que se guardó.
 */
object Repositorio {

    private const val CADUCIDAD_MS = 3L * 24 * 60 * 60 * 1000

    private val _datos = MutableStateFlow<DatosRed?>(null)
    val datos: StateFlow<DatosRed?> = _datos

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val cerrojo = Mutex()

    private fun archivo(context: Context, nombre: String) = File(context.filesDir, "red_$nombre.json")

    /** Devuelve los datos de la red, cargándolos si hace falta. Nunca lanza: si falla deja el motivo en [error]. */
    suspend fun cargar(context: Context, forzar: Boolean = false): DatosRed? = cerrojo.withLock {
        val actuales = _datos.value
        if (actuales != null && !forzar && System.currentTimeMillis() - actuales.actualizado < CADUCIDAD_MS) {
            return@withLock actuales
        }
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val fParadas = archivo(app, "paradas")
            val fLineas = archivo(app, "lineas")
            val fSecuencia = archivo(app, "secuencia")
            val enCache = listOf(fParadas, fLineas, fSecuencia).all { it.exists() && it.length() > 0 }
            val fecha = if (enCache) fParadas.lastModified() else 0L
            val caducada = System.currentTimeMillis() - fecha > CADUCIDAD_MS

            // Primero lo guardado, para enseñar algo al instante.
            if (enCache && _datos.value == null) {
                runCatching { construir(fParadas.readText(), fLineas.readText(), fSecuencia.readText(), fecha) }
                    .onSuccess { _datos.value = it }
            }
            if (enCache && !caducada && !forzar && _datos.value != null) return@withContext _datos.value

            try {
                val paradas = ApiSantander.descargar("paradas_bus", 2000)
                val lineas = ApiSantander.descargar("lineas_bus", 500)
                val secuencia = ApiSantander.descargar("lineas_bus_secuencia", 10000)
                val nuevos = construir(paradas, lineas, secuencia, System.currentTimeMillis())
                if (nuevos.paradas.isEmpty()) throw IllegalStateException("El servidor no ha devuelto paradas")
                fParadas.writeText(paradas)
                fLineas.writeText(lineas)
                fSecuencia.writeText(secuencia)
                _datos.value = nuevos
                _error.value = null
            } catch (e: Exception) {
                _error.value = if (_datos.value == null) {
                    "No se han podido descargar las paradas. Comprueba la conexión. (${e.message})"
                } else null
            }
            _datos.value
        }
    }

    private fun construir(paradas: String, lineas: String, secuencia: String, fecha: Long): DatosRed {
        val p = ApiSantander.leerParadas(paradas)
        return DatosRed(
            paradas = p,
            lineas = ApiSantander.leerLineas(lineas),
            recorridos = ApiSantander.leerRecorridos(secuencia, p),
            actualizado = fecha,
        )
    }
}
