package com.atajosbotones.app.reposo

import com.atajosbotones.app.logica.atrasComoSiempre
import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import android.app.ActivityOptions
import android.os.Build
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Pantalla de reposo a pantalla completa, encima de la de bloqueo y con la pantalla siempre encendida.
 * La abre [Reposo] al cumplirse las condiciones (o «Probar» desde Catapult). Como StandBy de iOS: mantener
 * pulsado pide desbloquear y la quita; desenchufar o girar el móvil la cierra.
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
        atrasComoSiempre()
        esPrueba = intent.getBooleanExtra(EXTRA_PRUEBA, false)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val v = VistaReposo(this, PrefsReposo.leer(this), salir = { salir(null) }, abrirAviso = { salir(it) }, alCambiarNoche = { ajustarBrillo() })
        vista = v
        setContentView(v)
        ajustarBrillo()
    }

    /** De noche, el brillo al mínimo; de día, el que tenga el sistema. */
    private fun ajustarBrillo() {
        val lp = window.attributes
        lp.screenBrightness = if (vista?.noche == true) 0.02f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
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

    /** Pide el desbloqueo (huella, cara o PIN) y se va; con [aviso], abre después esa notificación. */
    private fun salir(aviso: AvisoReposo?) {
        Reposo.descartar()
        val abrir = {
            val pi = aviso?.abrir
            try {
                if (pi != null) {
                    val opciones = if (Build.VERSION.SDK_INT >= 34) {
                        ActivityOptions.makeBasic()
                            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                            .toBundle()
                    } else {
                        null
                    }
                    pi.send(this, 0, null, null, null, null, opciones)
                } else if (aviso != null) {
                    packageManager.getLaunchIntentForPackage(aviso.paquete)?.let {
                        startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            } catch (_: Exception) {
            }
        }
        val km = getSystemService(KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    abrir()
                    finish()
                }

                override fun onDismissCancelled() = Unit
            })
        } else {
            abrir()
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        Reposo.descartar()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }
}
