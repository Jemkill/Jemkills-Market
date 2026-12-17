package com.atajosbotones.app.lanzadera

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.sign

/**
 * Reconoce un arrastre vertical (con su velocidad al soltar). Se usa en la pantalla de inicio, el cajón y
 * el centro de control. Trabaja con coordenadas de pantalla porque las vistas se mueven con el dedo.
 */
class Arrastre(
    c: Context,
    private val puedeEmpezar: (dy: Float) -> Boolean,
    private val empezar: (dy: Float) -> Unit,
    private val mover: (dy: Float) -> Unit,
    private val soltar: (vy: Float) -> Unit,
) {
    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var vt: VelocityTracker? = null
    var activo = false
        private set

    fun interceptar(ev: MotionEvent): Boolean {
        procesar(ev)
        return activo
    }

    fun tocar(ev: MotionEvent): Boolean {
        procesar(ev)
        return true
    }

    private fun anotar(ev: MotionEvent) {
        val copia = MotionEvent.obtain(ev)
        copia.setLocation(ev.rawX, ev.rawY)
        vt?.addMovement(copia)
        copia.recycle()
    }

    private fun procesar(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = ev.rawX
                y0 = ev.rawY
                activo = false
                vt?.recycle()
                vt = VelocityTracker.obtain()
                anotar(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                anotar(ev)
                val dx = ev.rawX - x0
                val dy = ev.rawY - y0
                if (!activo && abs(dy) > umbral && abs(dy) > abs(dx) * 1.2f && puedeEmpezar(dy)) {
                    activo = true
                    y0 += sign(dy) * umbral // que el panel empiece a moverse desde donde está el dedo
                    empezar(dy)
                }
                if (activo) mover(ev.rawY - y0)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (activo) {
                    anotar(ev)
                    vt?.computeCurrentVelocity(1000)
                    soltar(if (ev.actionMasked == MotionEvent.ACTION_CANCEL) 0f else vt?.yVelocity ?: 0f)
                }
                activo = false
                vt?.recycle()
                vt = null
            }
        }
    }
}

/**
 * Un panel a pantalla completa que entra desde abajo (cajón) o desde arriba (centro de control).
 * Cerrado queda INVISIBLE (no se pinta, pero ya está preparado y abre sin esperas). Mientras se mueve usa
 * una capa de hardware: la GPU solo desplaza una imagen, que es lo más fluido en un móvil modesto.
 */
class Deslizable(
    private val vista: View,
    private val desdeArriba: Boolean,
    private val alto: () -> Int,
    private val alCambiar: (Float) -> Unit,
) {
    var progreso = 0f
        private set
    private var base = 0f
    private var anim: ValueAnimator? = null
    var alAbrir: () -> Unit = {}
    var alCerrar: () -> Unit = {}

    val abierto get() = progreso > 0f

    private fun h() = alto().takeIf { it > 0 } ?: vista.resources.displayMetrics.heightPixels

    fun fijar(p: Float) {
        progreso = p.coerceIn(0f, 1f)
        vista.visibility = if (progreso > 0f) View.VISIBLE else View.INVISIBLE
        val desp = (1 - progreso) * h()
        vista.translationY = if (desdeArriba) -desp else desp
        alCambiar(progreso)
    }

    fun empezar() {
        anim?.cancel()
        base = progreso
        if (vista.layerType != View.LAYER_TYPE_HARDWARE) vista.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        vista.visibility = View.VISIBLE
    }

    /** dy: lo que se ha movido el dedo (positivo hacia abajo). */
    fun mover(dy: Float) {
        val d = dy / h()
        fijar(base + if (desdeArriba) d else -d)
    }

    fun soltar(vy: Float) {
        val rapido = abs(vy) > vista.resources.displayMetrics.density * 600
        val abrir = if (rapido) (if (desdeArriba) vy > 0 else vy < 0) else progreso > 0.4f
        animar(if (abrir) 1f else 0f)
    }

    fun abrir() = animar(1f)
    fun cerrar(animado: Boolean = true) = if (animado) animar(0f) else { anim?.cancel(); fijar(0f); vista.setLayerType(View.LAYER_TYPE_NONE, null); alCerrar() }

    private fun animar(destino: Float) {
        anim?.cancel()
        if (progreso == destino) {
            vista.setLayerType(View.LAYER_TYPE_NONE, null)
            if (destino == 1f) alAbrir() else alCerrar()
            return
        }
        if (vista.layerType != View.LAYER_TYPE_HARDWARE) vista.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        vista.visibility = View.VISIBLE
        val distancia = abs(destino - progreso)
        anim = ValueAnimator.ofFloat(progreso, destino).apply {
            duration = (140 + 200 * distancia).toLong()
            // La curva «emphasized decelerate» de Material 3, la de los Pixel.
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener { fijar(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelada = false
                override fun onAnimationCancel(a: Animator) { cancelada = true }
                override fun onAnimationEnd(a: Animator) {
                    if (cancelada) return
                    vista.setLayerType(View.LAYER_TYPE_NONE, null)
                    if (destino == 1f) alAbrir() else alCerrar()
                }
            })
            start()
        }
    }
}

/**
 * Si el dedo (coordenadas de pantalla) está sobre algo que se desplaza dentro de un widget (la lista de un
 * calendario, un correo, una nota…), lo devuelve. Así deslizar por esa lista la mueve a ella en vez de bajar
 * las notificaciones o el centro de control.
 */
fun desplazableEnWidget(raiz: View, x: Float, y: Float): View? {
    val pos = IntArray(2)
    fun debajo(v: View): Boolean {
        if (!v.isShown) return false
        v.getLocationOnScreen(pos)
        return x >= pos[0] && x < pos[0] + v.width && y >= pos[1] && y < pos[1] + v.height
    }
    fun desplazable(v: View) = v is android.widget.AbsListView || v is android.widget.ScrollView ||
        v is android.widget.AdapterViewAnimator || v.canScrollVertically(1) || v.canScrollVertically(-1)
    fun buscar(v: View, enWidget: Boolean): View? {
        if (!debajo(v)) return null
        val dentro = enWidget || v is android.appwidget.AppWidgetHostView
        if (v is android.view.ViewGroup) {
            for (i in v.childCount - 1 downTo 0) buscar(v.getChildAt(i), dentro)?.let { return it }
        }
        return if (dentro && v !is android.appwidget.AppWidgetHostView && desplazable(v)) v else null
    }
    return buscar(raiz, false)
}
