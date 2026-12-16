package com.atajosbotones.app.profundidad

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * La pantalla de bloqueo con efecto profundidad ([Profundidad]). Va encima de la de HyperOS, que sigue debajo:
 * - deslizar hacia arriba pide desbloquear (huella, cara o PIN) y, hecho, se cierra;
 * - desbloquear con la huella directamente también la cierra (al llegar `USER_PRESENT`);
 * - si al encender la pantalla el móvil no está bloqueado (se encendió antes de que se bloqueara), se cierra.
 */
class BloqueoProfundidadActivity : Activity() {
    companion object {
        @Volatile
        var abierta = false
            private set
    }

    private lateinit var vista: VistaProfundidad
    private var y0 = 0f
    private var pidiendo = false

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_USER_PRESENT -> finish()
                Intent.ACTION_SCREEN_ON -> {
                    vista.invalidate()
                    vista.postDelayed({ if (!bloqueado()) finish() }, 600)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        abierta = true
        setShowWhenLocked(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
        }
        vista = VistaProfundidad(this)
        val (f, s) = Profundidad.capas(this)
        vista.fondo = f
        vista.sujeto = s
        vista.estilo = Profundidad.estilo(this)
        setContentView(vista)
        ContextCompat.registerReceiver(
            this, receptor,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun bloqueado() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    override fun onResume() {
        super.onResume()
        vista.invalidate()
    }

    override fun onDestroy() {
        abierta = false
        try {
            unregisterReceiver(receptor)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    /** Atrás no hace nada: es la pantalla de bloqueo. */
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> y0 = e.rawY
            MotionEvent.ACTION_UP -> if (y0 - e.rawY > vista.height * 0.1f) desbloquear()
        }
        return true
    }

    private fun desbloquear() {
        if (!bloqueado()) {
            finish()
            return
        }
        if (pidiendo) return
        pidiendo = true
        val km = getSystemService(KeyguardManager::class.java) ?: return finish()
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = finish()
            override fun onDismissCancelled() {
                pidiendo = false
            }
            override fun onDismissError() {
                pidiendo = false
            }
        })
    }
}
