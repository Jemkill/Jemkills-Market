package com.atajosbotones.app.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.logica.Avisos
import kotlinx.coroutines.launch

/**
 * Pantalla transparente que ejecuta un atajo o una rutina. La usan los widgets, los Ajustes
 * rápidos, el botón «Ejecutar» de las notificaciones y los botones cuando el móvil está
 * bloqueado: se muestra sobre la pantalla de bloqueo, pide desbloquear (huella, PIN…) si el
 * atajo abre algo y después ejecuta los pasos.
 */
class EjecutarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        if (savedInstanceState != null) return finish()

        val rutinaId = intent.getLongExtra(EXTRA_RUTINA, -1L)
        if (rutinaId >= 0) return ejecutarRutina(rutinaId)

        val id = intent.getLongExtra(EXTRA_ID, -1L)
        lifecycleScope.launch {
            val mapeo = app.repo.obtener(id)
            if (mapeo == null) {
                Toast.makeText(this@EjecutarActivity, "Ese atajo ya no existe.", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            if (!mapeo.activo) {
                Toast.makeText(this@EjecutarActivity, "El atajo «${mapeo.nombre}» está desactivado.", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            if (app.ejecutor.necesitaDesbloqueo(mapeo)) pedirDesbloqueo { ejecutar(mapeo) } else ejecutar(mapeo)
        }
    }

    /** Botón «Ejecutar» de «Preguntar antes de ejecutar». */
    private fun ejecutarRutina(id: Long) {
        Avisos.quitarPreguntaRutina(this, id)
        lifecycleScope.launch {
            val rutina = app.repo.obtenerRutina(id)
            if (rutina == null) {
                Toast.makeText(this@EjecutarActivity, "Esa rutina ya no existe.", Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }
            val accion = {
                app.ejecutor.ejecutarRutina(rutina)
                if (rutina.notificar) Avisos.rutinaEjecutada(this@EjecutarActivity, rutina)
                finish()
            }
            val bloqueado = getSystemService(KeyguardManager::class.java).isKeyguardLocked
            if (bloqueado && rutina.pasos.any { it.abrePantalla }) pedirDesbloqueo(accion) else accion()
        }
    }

    private fun pedirDesbloqueo(despues: () -> Unit) {
        val bloqueo = getSystemService(KeyguardManager::class.java)
        bloqueo.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = despues()
            override fun onDismissCancelled() = finish()
            override fun onDismissError() = finish()
        })
    }

    private fun ejecutar(mapeo: Mapeo) {
        app.ejecutor.ejecutar(mapeo)
        finish()
    }

    companion object {
        private const val EXTRA_ID = "mapeo_id"
        private const val EXTRA_RUTINA = "rutina_id"

        fun intent(contexto: Context, mapeoId: Long): Intent =
            Intent(contexto, EjecutarActivity::class.java)
                .putExtra(EXTRA_ID, mapeoId)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)

        fun intentRutina(contexto: Context, rutinaId: Long): Intent =
            Intent(contexto, EjecutarActivity::class.java)
                .putExtra(EXTRA_RUTINA, rutinaId)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                )
    }
}
