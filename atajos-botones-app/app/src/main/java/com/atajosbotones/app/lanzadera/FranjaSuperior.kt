package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.atajosbotones.app.servicio.ServicioAtajos

/**
 * Una franja invisible encima de la barra de estado mientras el cajón de apps está abierto: deslizar hacia
 * abajo desde el mismo borde de arriba baja el centro de control de Catapult. Hace falta porque, aunque el
 * panel de HyperOS esté bloqueado, el sistema se queda con los toques de la barra de estado y no llegan a
 * la app. Es una ventana de accesibilidad (la del servicio de Catapult), la única que puede ir por encima.
 * Sin la accesibilidad activa no se pone (se puede deslizar desde un poco más abajo).
 */
object FranjaSuperior {

    private var vista: View? = null
    private var servicio: ServicioAtajos? = null

    fun mostrar(act: InicioActivity, alto: Int) {
        val s = ServicioAtajos.instancia ?: return
        if (vista != null && servicio === s) return
        quitar()
        val wm = s.getSystemService(WindowManager::class.java) ?: return
        val v = Toque(act, s)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            alto.coerceAtLeast(s.dp(24)),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        try {
            wm.addView(v, lp)
            vista = v
            servicio = s
        } catch (_: Exception) {
        }
    }

    fun quitar() {
        val v = vista ?: return
        vista = null
        try {
            servicio?.getSystemService(WindowManager::class.java)?.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        servicio = null
    }

    /** Pasa el arrastre al centro de control de la pantalla de inicio, como si se deslizara en ella. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class Toque(private val act: InicioActivity, s: ServicioAtajos) : View(s) {
        private val umbral = ViewConfiguration.get(act).scaledTouchSlop
        private var y0 = 0f
        private var x0 = 0f
        private var activo: Deslizable? = null
        private var vt: VelocityTracker? = null

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            android.util.Log.d("FranjaSuperior", "toque ${ev.actionMasked} y=${ev.rawY} activo=${activo != null}")
            val copia = MotionEvent.obtain(ev).apply { setLocation(ev.rawX, ev.rawY) }
            vt?.addMovement(copia)
            copia.recycle()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    y0 = ev.rawY
                    x0 = ev.rawX
                    activo = null
                    vt?.recycle()
                    vt = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.rawY - y0
                    if (activo == null && dy > umbral && dy > kotlin.math.abs(ev.rawX - x0)) {
                        activo = act.abrirPanelDesdeArriba(x0)
                        y0 += umbral
                    }
                    activo?.mover(ev.rawY - y0)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activo?.let { d ->
                        vt?.computeCurrentVelocity(1000)
                        d.soltar(if (ev.actionMasked == MotionEvent.ACTION_CANCEL) 0f else vt?.yVelocity ?: 0f)
                    }
                    activo = null
                    vt?.recycle()
                    vt = null
                }
            }
            return true
        }
    }
}
