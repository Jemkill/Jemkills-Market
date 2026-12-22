package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.atrasComoSiempre
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout

/**
 * Las notificaciones y el centro de control de Catapult **encima de cualquier app**. La pantalla de inicio
 * los lleva dentro, pero fuera de ella hace falta una ventana propia: esta actividad transparente, que abre
 * la franja de accesibilidad de arriba ([FranjaSuperior]) al deslizar hacia abajo desde el borde. Mientras el
 * dedo sigue en la franja, el panel lo sigue (la franja le pasa el movimiento, ver [seguir] y [soltar]).
 * Se cierra sola en cuanto el panel termina de subir o la app pasa a segundo plano.
 */
class PanelesActivity : Activity() {

    private lateinit var raiz: FrameLayout
    private lateinit var centro: CentroControl
    private lateinit var notificaciones: PanelNotificaciones
    private lateinit var desCentro: Deslizable
    private lateinit var desNotif: Deslizable
    private var activo: Deslizable? = null
    private var listo = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        atrasComoSiempre()
        raiz = FrameLayout(this)
        centro = CentroControl(this) { desCentro }
        notificaciones = PanelNotificaciones(this) { desNotif }
        val todo = ViewGroup.LayoutParams.MATCH_PARENT
        raiz.addView(centro, FrameLayout.LayoutParams(todo, todo))
        raiz.addView(notificaciones, FrameLayout.LayoutParams(todo, todo))
        val alto = { raiz.height }
        desCentro = Deslizable(centro, desdeArriba = true, alto = alto) { alMover() }
        desNotif = Deslizable(notificaciones, desdeArriba = true, alto = alto) { alMover() }
        desCentro.fijar(0f)
        desNotif.fijar(0f)
        notificaciones.lateral.otro = { centro to desCentro }
        centro.lateral.otro = { notificaciones to desNotif }
        desCentro.alCerrar = { terminar() }
        desNotif.alCerrar = { terminar() }
        raiz.setOnApplyWindowInsetsListener { _, ins ->
            val arriba: Int
            val abajo: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                arriba = s.top
                abajo = s.bottom
            } else {
                arriba = insetArriba(ins)
                abajo = insetAbajo(ins)
            }
            centro.aplicarInsets(arriba, abajo)
            notificaciones.aplicarInsets(arriba, abajo)
            ins
        }
        @Suppress("DEPRECATION")
        raiz.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContentView(raiz)
        actual = this
        sobreBloqueo()
        empezar(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sobreBloqueo()
        empezar(intent)
    }

    /** Sobre la pantalla de bloqueo de Catapult, los paneles salen encima de ella. */
    private fun sobreBloqueo() {
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(TrasDesbloquear.bloqueado(this))
    }

    /** Con el móvil bloqueado, lo que se abra desde los paneles pide antes desbloquear. */
    override fun startActivity(intent: Intent?, options: Bundle?) {
        if (intent != null && TrasDesbloquear.bloqueado(this)) {
            TrasDesbloquear.hacer(this) { super.startActivity(intent, options) }
        } else {
            super.startActivity(intent, options)
        }
    }

    @Suppress("DEPRECATION")
    private fun insetArriba(ins: WindowInsets) = ins.systemWindowInsetTop

    @Suppress("DEPRECATION")
    private fun insetAbajo(ins: WindowInsets) = ins.systemWindowInsetBottom

    /** Prepara el panel del lado pedido y, en cuanto hay medidas, aplica el gesto que lleve hecho la franja. */
    private fun empezar(intent: Intent) {
        val izquierda = intent.getBooleanExtra(IZQUIERDA, true)
        // El otro panel se esconde sin avisar (cerrar() terminaría la actividad).
        (if (izquierda) desCentro else desNotif).fijar(0f)
        val d = if (izquierda) {
            notificaciones.refrescar()
            desNotif
        } else {
            centro.refrescar()
            desCentro
        }
        activo = d
        listo = false
        raiz.post {
            listo = true
            if (!arrastrando) {
                d.abrir()
                return@post
            }
            d.empezar()
            d.mover(recorrido)
            liberacion?.let {
                arrastrando = false
                liberacion = null
                d.soltar(it)
            }
        }
    }

    private fun alMover() {
        val p = maxOf(desCentro.progreso, desNotif.progreso)
        barras(if (p > 0.5f) !Colores(this).oscuro else null)
    }

    private fun barras(oscuros: Boolean?) {
        if (Build.VERSION.SDK_INT < 30) return
        // Antes de setContentView no hay ventana montada (fijar() avisa ya en onCreate).
        if (window.peekDecorView() == null) return
        val c = window.insetsController ?: return
        val f = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        c.setSystemBarsAppearance(if (oscuros == true) f else 0, f)
    }

    private fun terminar() {
        if (desCentro.abierto || desNotif.abierto || isFinishing) return
        // Si espera a que desbloquees, se cierra después (si no, Android cancela la petición).
        if (TrasDesbloquear.esperando) {
            TrasDesbloquear.cuandoAcabe { terminar() }
            return
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    @Deprecated("Solo Android 12 y anteriores; en 13+ va por OnBackInvokedDispatcher")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            desCentro.abierto -> desCentro.cerrar()
            desNotif.abierto -> desNotif.cerrar()
            else -> terminar()
        }
    }

    override fun onStop() {
        super.onStop()
        // Se ha ido a otra app (o a la pantalla de inicio): no se queda abierta detrás.
        if (!isFinishing && !isChangingConfigurations) {
            desCentro.cerrar(false)
            desNotif.cerrar(false)
            finish()
        }
    }

    override fun onDestroy() {
        if (actual === this) actual = null
        super.onDestroy()
    }

    companion object {
        private const val IZQUIERDA = "izquierda"

        private var actual: PanelesActivity? = null

        /** Hay un panel a la vista: la franja no empieza otro encima. */
        val abierta get() = actual?.let { it.desCentro.abierto || it.desNotif.abierto } == true

        /** La franja lleva un gesto en marcha: [recorrido] es lo que ha bajado el dedo desde que empezó. */
        private var arrastrando = false
        private var recorrido = 0f
        private var liberacion: Float? = null

        /** Abre el panel de un lado. Con [conDedo], lo irá moviendo la franja con [seguir] y [soltar]. */
        fun abrir(c: Context, izquierda: Boolean, conDedo: Boolean) {
            arrastrando = conDedo
            recorrido = 0f
            liberacion = null
            val i = Intent(c, PanelesActivity::class.java)
                .putExtra(IZQUIERDA, izquierda)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            try {
                c.startActivity(i)
            } catch (_: Exception) {
                arrastrando = false
            }
        }

        fun seguir(dy: Float) {
            recorrido = dy
            val a = actual ?: return
            if (a.listo && arrastrando) a.activo?.mover(dy)
        }

        fun soltar(vy: Float) {
            val a = actual
            if (a != null && a.listo && arrastrando) {
                arrastrando = false
                a.activo?.soltar(vy)
            } else {
                // Aún no se ha abierto: al abrirse se suelta con esta velocidad.
                liberacion = vy
            }
        }
    }
}
