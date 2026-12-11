package com.atajosbotones.app.reposo

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Pantalla de reposo a pantalla completa, encima de la de bloqueo y con la pantalla siempre encendida.
 * La abre [Reposo] al cumplirse las condiciones (o «Probar» desde Catapult). Un toque la quita y pide
 * desbloquear; desenchufar o girar el móvil la cierra.
 */
class ReposoActivity : Activity() {
    companion object {
        const val EXTRA_PRUEBA = "prueba"
    }

    /** Abierta con «Probar»: no se cierra al no estar cargando ni al girar. */
    var esPrueba = false
        private set

    private var vista: VistaReposo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        esPrueba = intent.getBooleanExtra(EXTRA_PRUEBA, false)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val v = VistaReposo(this, PrefsReposo.leer(this))
        vista = v
        setContentView(v)
        ajustarBrillo()
    }

    /** De noche, el brillo al mínimo; de día, el que tenga el sistema. */
    private fun ajustarBrillo() {
        val lp = window.attributes
        lp.screenBrightness = if (vista?.esNoche() == true) 0.02f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    override fun onResume() {
        super.onResume()
        Reposo.alMostrar(this)
        vista?.empezar()
        ajustarBrillo()
    }

    override fun onPause() {
        vista?.parar()
        super.onPause()
    }

    override fun onDestroy() {
        Reposo.alOcultar(this)
        super.onDestroy()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        Reposo.descartar()
        val km = getSystemService(KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) {
            // Pide el desbloqueo (huella, cara o PIN) y, hecho, se va a lo que hubiera debajo.
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = finish()
                override fun onDismissCancelled() = finish()
            })
        } else {
            finish()
        }
        return true
    }
}
