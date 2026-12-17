package com.atajosbotones.app.tesela

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Widgets de calendario y reloj con el tiempo (menú lateral › Widgets). Antes eran la app aparte Tesela
 * (`com.tesela.widgets`); desde el 2026-12-17 solo existen aquí (paquete `com.atajosbotones.app.tesela`,
 * recursos con el prefijo `tesela_`). La app Tesela se borró del repositorio (está en el historial de git).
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
