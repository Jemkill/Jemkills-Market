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

    /**
     * Material You: al cambiar el fondo de pantalla (sus colores) o el modo claro/oscuro, se vuelven a pintar
     * los widgets que siguen los colores del sistema. El proceso de Catapult siempre está vivo (es la
     * pantalla de inicio), así que basta con escuchar aquí.
     */
    fun seguirMaterialYou(app: android.app.Application) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
        val principal = android.os.Handler(android.os.Looper.getMainLooper())
        val repintar = Runnable {
            val dinamicos = com.atajosbotones.app.tesela.widgets.Actualizador.colocados(app)
                .any { com.atajosbotones.app.tesela.datos.Paletas.de(app, it.id).dinamico != 0 }
            if (dinamicos) com.atajosbotones.app.tesela.widgets.Actualizador.actualizarTodosEnSegundoPlano(app)
        }
        // Los colores del sistema tardan un momento en cambiar tras el fondo: se espera un poco.
        fun pronto() {
            principal.removeCallbacks(repintar)
            principal.postDelayed(repintar, 3000)
        }
        try {
            android.app.WallpaperManager.getInstance(app).addOnColorsChangedListener({ _, _ -> pronto() }, principal)
        } catch (_: Throwable) {
        }
        // Modo claro/oscuro y colores de Material You llegan como un cambio de configuración. Solo se repinta
        // cuando cambia el modo o el color de acento del sistema, no en cada giro de pantalla.
        fun firma(cf: android.content.res.Configuration) =
            (cf.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) to
                (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) app.getColor(android.R.color.system_accent1_500) else 0)
        var antes = firma(app.resources.configuration)
        app.registerComponentCallbacks(object : android.content.ComponentCallbacks {
            override fun onConfigurationChanged(nueva: android.content.res.Configuration) {
                val ahora = firma(nueva)
                if (ahora != antes) {
                    antes = ahora
                    pronto()
                }
            }

            @Deprecated("Sin uso")
            override fun onLowMemory() {}
        })
    }
}

/** En Tesela guardaba el último cierre; dentro de Catapult eso lo hace su propio registro de errores. */
object RegistroErrores {
    private fun archivo(contexto: Context) = File(contexto.filesDir, "tesela_ultimo_error.txt")

    fun leer(contexto: Context): String? = archivo(contexto).takeIf { it.exists() }?.readText()

    fun borrar(contexto: Context) {
        archivo(contexto).delete()
    }
}
