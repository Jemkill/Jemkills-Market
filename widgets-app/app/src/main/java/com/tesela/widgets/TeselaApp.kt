package com.tesela.widgets

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TeselaApp : Application() {

    /** Los fallos en tareas de fondo se registran y no cierran la app. */
    private val manejador = CoroutineExceptionHandler { _, e -> Log.w("Tesela", "Fallo en segundo plano", e) }

    /** Ámbito que sobrevive a pantallas y receptores (actualizar widgets tras cerrar una actividad, etc.). */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default + manejador)

    override fun onCreate() {
        super.onCreate()
        // Si la app se cierra por un error, se guarda para enseñarlo la próxima vez que se abra.
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            runCatching { RegistroErrores.guardar(this, hilo, error) }
            anterior?.uncaughtException(hilo, error)
        }
        com.tesela.widgets.widgets.MaterialYou.seguir(this)
        com.tesela.widgets.widgets.SeguirCalendario.iniciar(this)
    }
}

val Context.app: TeselaApp get() = applicationContext as TeselaApp

/** Último error que cerró la app (sin datos personales: solo la traza técnica). */
object RegistroErrores {
    private fun archivo(contexto: Context) = File(contexto.filesDir, "ultimo_error.txt")

    fun guardar(contexto: Context, hilo: Thread, error: Throwable) {
        val traza = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val fecha = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val texto = buildString {
            appendLine("Tesela ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("$fecha · hilo ${hilo.name}")
            appendLine()
            append(traza)
        }
        archivo(contexto).writeText(texto)
    }

    fun leer(contexto: Context): String? = archivo(contexto).takeIf { it.exists() }?.readText()

    fun borrar(contexto: Context) {
        archivo(contexto).delete()
    }
}
