package com.atajosbotones.app.logica

import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.EnlacesBuscador
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.profundidad.Botones
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Los comandos del Buscador: escribir «linterna», «wifi», «avión»… o el nombre de una rutina o un atajo y
 * ejecutarlo desde la búsqueda. Las funciones son las mismas que los botones de la pantalla de bloqueo
 * ([Botones.funciones]) y se ejecutan con el mismo motor que las rutinas.
 */
object ComandosBuscador {

    /** Más palabras con las que se encuentra cada función. */
    private val SINONIMOS = mapOf(
        "linterna" to "linterna flash luz",
        "camara" to "camara foto",
        "sonido" to "sonido silencio silenciar vibracion vibrar",
        "nomolestar" to "no molestar molestar dnd",
        "musica" to "musica pausa pausar play reproducir",
        "rotacion" to "girar rotacion rotar pantalla",
        "wifi" to "wifi wi-fi",
        "bluetooth" to "bluetooth",
        "datos" to "datos datos moviles internet",
        "avion" to "avion modo avion",
    )

    fun conectar(app: AtajosApp) {
        EnlacesBuscador.comandos = { c -> lista(app, c) }
    }

    private fun lista(app: AtajosApp, c: Context): List<EnlacesBuscador.Comando> {
        val r = ArrayList<EnlacesBuscador.Comando>()
        for (f in Botones.funciones) {
            val icono = ContextCompat.getDrawable(c, f.icono)?.mutate()
            r += EnlacesBuscador.Comando(f.nombre, "Función", SINONIMOS[f.clave] ?: f.clave, icono) {
                val paso = f.paso
                if (paso == null) {
                    try {
                        app.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                } else {
                    app.ejecutor.ejecutarRutina(Rutina(nombre = f.nombre, pasos = listOf(paso)))
                    Toast.makeText(app, f.nombre.substringBefore(" ("), Toast.LENGTH_SHORT).show()
                }
            }
        }
        val icRutina = ContextCompat.getDrawable(c, R.drawable.ic_catapulta)?.mutate()
        val (rutinas, atajos) = try {
            runBlocking { app.repo.todasLasRutinas() to app.repo.mapeos.first() }
        } catch (_: Exception) {
            emptyList<Rutina>() to emptyList()
        }
        for (rut in rutinas) {
            if (rut.nombre.isBlank()) continue
            r += EnlacesBuscador.Comando(rut.nombre, "Rutina", "rutina", icRutina?.constantState?.newDrawable()?.mutate()) {
                app.ejecutor.ejecutarRutina(rut)
                Toast.makeText(app, "Rutina «${rut.nombre}»", Toast.LENGTH_SHORT).show()
            }
        }
        for (m in atajos) {
            if (m.nombre.isBlank()) continue
            r += EnlacesBuscador.Comando(m.nombre, "Atajo", "atajo", icRutina?.constantState?.newDrawable()?.mutate()) {
                app.ejecutor.lanzar(m)
            }
        }
        return r
    }
}
