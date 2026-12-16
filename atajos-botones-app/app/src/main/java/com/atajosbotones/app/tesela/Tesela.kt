package com.atajosbotones.app.tesela

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Tesela (antes la app aparte `widgets-app/`, `com.tesela.widgets`) dentro de Catapult: widgets de calendario
 * y reloj con el tiempo. El código es el de Tesela copiado con `scripts/portar-tesela.py` (paquete
 * `com.atajosbotones.app.tesela`, recursos con el prefijo `tesela_`).
 */
object Tesela {
    /** Los fallos en tareas de fondo se registran y no cierran la app. */
    private val manejador = CoroutineExceptionHandler { _, e -> Log.w("Tesela", "Fallo en segundo plano", e) }

    /** Ámbito que sobrevive a pantallas y receptores (actualizar widgets tras cerrar una actividad, etc.). */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default + manejador)
}

/** En Tesela guardaba el último cierre; dentro de Catapult eso lo hace su propio registro de errores. */
object RegistroErrores {
    private fun archivo(contexto: Context) = File(contexto.filesDir, "tesela_ultimo_error.txt")

    fun leer(contexto: Context): String? = archivo(contexto).takeIf { it.exists() }?.readText()

    fun borrar(contexto: Context) {
        archivo(contexto).delete()
    }
}
