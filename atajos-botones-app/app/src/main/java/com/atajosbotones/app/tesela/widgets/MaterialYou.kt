package com.atajosbotones.app.tesela.widgets

import android.app.Application
import android.app.WallpaperManager
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.atajosbotones.app.tesela.datos.Paletas

/** Repinta los widgets con tema Material You cuando cambian el fondo de pantalla o el modo oscuro. */
object MaterialYou {
    fun seguir(app: Application) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val principal = Handler(Looper.getMainLooper())
        val repintar = Runnable {
            val dinamicos = Actualizador.colocados(app).any { Paletas.de(app, it.id).dinamico != 0 }
            if (dinamicos) Actualizador.actualizarTodosEnSegundoPlano(app)
        }
        // Los colores del sistema tardan un momento en cambiar tras el fondo: se espera un poco.
        fun pronto() {
            principal.removeCallbacks(repintar)
            principal.postDelayed(repintar, 3000)
        }
        try {
            WallpaperManager.getInstance(app).addOnColorsChangedListener({ _, _ -> pronto() }, principal)
        } catch (_: Throwable) {
        }
        // Modo claro/oscuro y colores de Material You llegan como un cambio de configuración. Solo se repinta
        // cuando cambia el modo o el color de acento del sistema, no en cada giro de pantalla.
        fun firma(cf: Configuration) =
            (cf.uiMode and Configuration.UI_MODE_NIGHT_MASK) to app.getColor(android.R.color.system_accent1_500)
        var antes = firma(app.resources.configuration)
        app.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(nueva: Configuration) {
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
