package com.atajosbotones.app.profundidad

import com.atajosbotones.app.logica.Momentos
import com.atajosbotones.app.logica.atrasComoSiempre
import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * La pantalla de bloqueo con efecto profundidad ([Profundidad]). Va encima de la de HyperOS, que sigue debajo:
 * - deslizar hacia arriba pide desbloquear (huella, cara o PIN) y, hecho, se cierra;
 * - desbloquear con la huella directamente también la cierra (al llegar `USER_PRESENT`);
 * - si al encender la pantalla el móvil no está bloqueado (se encendió antes de que se bloqueara), se cierra;
 * - los dos botones de abajo ([Botones]) se usan manteniéndolos pulsados, como en iOS;
 * - mantener pulsado en cualquier otro sitio pide desbloquear y abre la galería ([GaleriaActivity]), como en iOS.
 */
class BloqueoProfundidadActivity : Activity() {
    companion object {
        @Volatile
        var abierta = false
            private set

        /** La pantalla de bloqueo de Catapult está a la vista (los paneles de Catapult pueden bajar encima). */
        @Volatile
        var aLaVista = false
            private set
    }

    override fun onStart() {
        super.onStart()
        aLaVista = true
        Momentos.oyentes.add(alCambiarModo)
        alCambiarModo()
        com.atajosbotones.app.lanzadera.FranjaSuperior.actualizar()
    }

    override fun onStop() {
        aLaVista = false
        Momentos.oyentes.remove(alCambiarModo)
        com.atajosbotones.app.lanzadera.FranjaSuperior.actualizar()
        super.onStop()
    }

    /** Un modo de concentración encendido o apagado (por una rutina, un horario…) con el bloqueo delante. */
    private val alCambiarModo: () -> Unit = {
        Galeria.revisar(this)
        cargarSiCambio()
    }

    private lateinit var vista: VistaProfundidad
    private var pila: PilaNotificaciones? = null
    private var y0 = 0f
    private var pidiendo = false
    private val acciones = arrayOf(Botones.NADA, Botones.NADA)
    private var linterna = false
    private val principal = Handler(Looper.getMainLooper())
    private var mantener: Runnable? = null
    private var usado = false
    private var x0 = 0f

    private val alLinterna = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, encendida: Boolean) {
            linterna = encendida
            ponerBotones()
        }
    }

    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_USER_PRESENT -> finish()
                Intent.ACTION_SCREEN_ON -> {
                    Galeria.revisar(this@BloqueoProfundidadActivity)
                    cargarSiCambio()
                    leerWidgets()
                    vista.invalidate()
                    pila?.refrescar()
                    vista.postDelayed({ if (!bloqueado()) finish() }, 600)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        atrasComoSiempre()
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
        cargarSiCambio()
        // Las notificaciones, como en iOS: abajo, encima de los botones, sin tapar el reloj.
        val raiz = android.widget.FrameLayout(this)
        raiz.addView(vista)
        val dm = resources.displayMetrics
        val ancho = minOf(dm.widthPixels, dm.heightPixels)
        val alto = maxOf(dm.widthPixels, dm.heightPixels)
        pila = PilaNotificaciones(this) { despues -> desbloquear(despues) }.apply {
            maxAlto = (alto * 0.46f).toInt()
        }
        // El reproductor, encima de las notificaciones (como en iOS).
        musica = MusicaBloqueo(this) { despues -> desbloquear(despues) }
        val abajo = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        abajo.addView(musica, android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (ancho * 0.03f).toInt() })
        abajo.addView(pila, android.widget.LinearLayout.LayoutParams(-1, -2))
        raiz.addView(abajo, android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM,
        ).apply {
            val m = (ancho * 0.04f).toInt()
            setMargins(m, 0, m, (alto * 0.095f + ancho * 0.068f + ancho * 0.05f).toInt())
        })
        setContentView(raiz)
        try {
            getSystemService(CameraManager::class.java)?.registerTorchCallback(alLinterna, principal)
        } catch (_: Exception) {
        }
        ContextCompat.registerReceiver(
            this, receptor,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /** La que se está enseñando ([Galeria]). */
    private var mostrada: String? = null

    /** Pone la pantalla de bloqueo que toca, si no es la que ya se ve (horarios, Shh o elegida en la galería). */
    private fun cargarSiCambio() {
        val id = Galeria.puesta(this)
        if (id == mostrada) return
        mostrada = id
        val (f, s) = Profundidad.capas(this)
        vista.fondo = f
        vista.sujeto = s
        vista.estilo = Profundidad.estilo(this)
        ponerBotones()
    }

    private fun ponerBotones() {
        vista.botones = (0..1).map { lado ->
            val a = Botones.leer(this, lado)
            acciones[lado] = a
            if (a == Botones.NADA) null else
                VistaProfundidad.Boton(Botones.icono(this, a), Botones.esGlifo(a), encendido = a == "linterna" && linterna)
        }
    }

    private fun bloqueado() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    override fun onResume() {
        super.onResume()
        vista.invalidate()
        musica?.empezar()
        principal.post(cadaMinuto)
    }

    override fun onPause() {
        musica?.parar()
        principal.removeCallbacks(cadaMinuto)
        super.onPause()
    }

    private var musica: MusicaBloqueo? = null
    private val hiloWidgets = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val cadaMinuto = object : Runnable {
        override fun run() {
            if (Galeria.revisar(this@BloqueoProfundidadActivity)) cargarSiCambio()
            leerWidgets()
            principal.postDelayed(this, 60_000)
        }
    }

    /** Los widgets de debajo del reloj, en segundo plano. */
    private fun leerWidgets() {
        if (hiloWidgets.isShutdown) return
        hiloWidgets.execute {
            val p = WidgetsBloqueo.leer(applicationContext)
            principal.post { vista.piezas = p; vista.invalidate() }
        }
    }

    override fun onDestroy() {
        abierta = false
        hiloWidgets.shutdown()
        try {
            getSystemService(CameraManager::class.java)?.unregisterTorchCallback(alLinterna)
        } catch (_: Exception) {
        }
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
            MotionEvent.ACTION_DOWN -> {
                y0 = e.rawY
                x0 = e.rawX
                usado = false
                val lado = vista.botonEn(e.x, e.y)
                if (lado < 0) {
                    // Mantener pulsado el fondo: las pantallas de bloqueo, como en iOS (y desde ahí, editarlas).
                    mantener = Runnable {
                        usado = true
                        vista.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        desbloquear {
                            startActivity(
                                android.content.Intent(this, GaleriaActivity::class.java)
                                    // Si ya estaba abierto, se usa ese (no uno encima de otro).
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP),
                            )
                        }
                    }.also { principal.postDelayed(it, 700) }
                } else {
                    vista.pulsado = lado
                    // Mantener pulsado, como en iOS (un toque suelto no hace nada, para no encenderlo en el bolsillo).
                    mantener = Runnable {
                        usado = true
                        vista.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        vista.pulsado = -1
                        Botones.ejecutar(this, acciones[lado]) { despues -> desbloquear(despues) }
                    }.also { principal.postDelayed(it, 400) }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (vista.pulsado >= 0 && vista.botonEn(e.x, e.y) != vista.pulsado) soltar()
                // Si el dedo se mueve, es deslizar para desbloquear, no mantener pulsado.
                val tope = vista.width * 0.03f
                if (vista.pulsado < 0 && (Math.abs(e.rawX - x0) > tope || Math.abs(e.rawY - y0) > tope)) soltar()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                soltar()
                if (!usado && e.actionMasked == MotionEvent.ACTION_UP && y0 - e.rawY > vista.height * 0.1f) desbloquear()
            }
        }
        return true
    }

    private fun soltar() {
        mantener?.let { principal.removeCallbacks(it) }
        mantener = null
        vista.pulsado = -1
    }

    /** Pide desbloquear (huella, cara o PIN); hecho, hace [despues] (si hay) y se cierra. */
    private fun desbloquear(despues: (() -> Unit)? = null) {
        if (!bloqueado()) {
            despues?.invoke()
            finish()
            return
        }
        if (pidiendo) return
        pidiendo = true
        val km = getSystemService(KeyguardManager::class.java) ?: return finish()
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                despues?.invoke()
                finish()
            }
            override fun onDismissCancelled() {
                pidiendo = false
            }
            override fun onDismissError() {
                pidiendo = false
            }
        })
    }
}
