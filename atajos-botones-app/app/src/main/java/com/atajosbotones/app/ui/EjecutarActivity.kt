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
import kotlinx.coroutines.launch

/**
 * Pantalla transparente que ejecuta un atajo. La usan los widgets, los Ajustes rápidos y los
 * botones cuando el móvil está bloqueado: se muestra sobre la pantalla de bloqueo, pide
 * desbloquear (huella, PIN…) si el atajo abre algo y después ejecuta los pasos.
 */
class EjecutarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        if (savedInstanceState != null) return finish()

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
            if (app.ejecutor.necesitaDesbloqueo(mapeo)) pedirDesbloqueo(mapeo) else ejecutar(mapeo)
        }
    }

    private fun pedirDesbloqueo(mapeo: Mapeo) {
        val bloqueo = getSystemService(KeyguardManager::class.java)
        bloqueo.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = ejecutar(mapeo)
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

        fun intent(contexto: Context, mapeoId: Long): Intent =
            Intent(contexto, EjecutarActivity::class.java)
                .putExtra(EXTRA_ID, mapeoId)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
}
