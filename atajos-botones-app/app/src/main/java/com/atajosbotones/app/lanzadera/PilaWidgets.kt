package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.mantenerPulsado
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Pila de widgets, como en iOS: varios en el mismo hueco; deslizar arriba o abajo sobre ella pasa al siguiente
 * (y del último al primero). Solo se pinta el que se ve. Si el widget tiene una lista, primero se desplaza ella.
 */
@SuppressLint("ViewConstructor")
class PilaWidgets(c: Context, private val ids: List<Int>) : FrameLayout(c) {

    companion object {
        private const val VISTOS = "pilas_vistas"

        /** Los widgets que están a la vista en sus pilas (así cada pila sigue donde se dejó). */
        private fun vistos(c: Context) = Ajustes.s(c, VISTOS).split(',').mapNotNull { it.toIntOrNull() }

        /** El widget a la vista de una pila. */
        fun actual(c: Context, ids: List<Int>): Int = vistos(c).let { v -> ids.firstOrNull { it in v } } ?: ids.first()

        fun ver(c: Context, ids: List<Int>, id: Int) {
            val nuevo = vistos(c).filter { it !in ids } + id
            // Sin Ajustes.poner: no hace falta volver a montar la pantalla.
            Ajustes.sp(c).edit().putString(VISTOS, nuevo.takeLast(40).joinToString(",")).apply()
        }
    }

    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private var i = ids.indexOf(actual(c, ids)).coerceAtLeast(0)
    private var x0 = 0f
    private var y0 = 0f
    private var deslizando = false
    private var dentro: View? = null
    private var vt: VelocityTracker? = null
    private var anim: ValueAnimator? = null
    private var desp = 0f
    private var alfaPuntos = 0f
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    private val apagarPuntos = Runnable { animarPuntos(0f) }

    init {
        for (id in ids) {
            addView(WidgetMarco(c, Widgets.vista(c, id)).apply {
                // Mantener pulsado un widget de dentro es mantener pulsada la pila.
                mantenerPulsado { this@PilaWidgets.performLongClick() }
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        colocar(0f)
        contentDescription = "Pila de ${ids.size} widgets"
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensenarPuntos()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(apagarPuntos)
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        clipBounds = Rect(0, 0, w, h) // la rejilla no recorta: lo que entra o sale no debe verse fuera
    }

    /** Siempre se puede deslizar: así la pantalla de inicio no abre los paneles ni el cajón encima de la pila. */
    override fun canScrollVertically(direction: Int) = ids.size > 1

    private fun vecino(paso: Int) = (i + paso + ids.size) % ids.size

    /** Coloca el widget a la vista desplazado [d] y, detrás, el que entra por el otro lado. */
    private fun colocar(d: Float) {
        desp = d
        val entra = if (d == 0f || ids.size < 2) -1 else vecino(if (d < 0) 1 else -1)
        for (k in 0 until childCount) {
            val v = getChildAt(k)
            when (k) {
                i -> {
                    v.visibility = View.VISIBLE
                    v.translationY = d
                }
                entra -> {
                    v.visibility = View.VISIBLE
                    v.translationY = d + if (d < 0) height else -height
                }
                else -> v.visibility = View.INVISIBLE
            }
        }
    }

    private fun ir(paso: Int) {
        anim?.cancel()
        val destino = when (paso) {
            1 -> -height.toFloat()
            -1 -> height.toFloat()
            else -> 0f
        }
        anim = ValueAnimator.ofFloat(desp, destino).apply {
            duration = 240
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener { colocar(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelada = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelada = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    anim = null
                    if (paso != 0) {
                        i = vecino(paso)
                        ver(context, ids, ids[i])
                    }
                    if (!cancelada || paso != 0) colocar(0f)
                    ensenarPuntos()
                }
            })
            start()
        }
    }

    private fun anotar(ev: MotionEvent) {
        val copia = MotionEvent.obtain(ev)
        copia.setLocation(ev.rawX, ev.rawY)
        vt?.addMovement(copia)
        copia.recycle()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ids.size < 2) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                anim?.end()
                x0 = ev.rawX
                y0 = ev.rawY
                deslizando = false
                dentro = getChildAt(i)?.let { desplazableEnWidget(it, ev.rawX, ev.rawY) }
                vt?.recycle()
                vt = VelocityTracker.obtain()
                anotar(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                anotar(ev)
                empezarSiToca(ev)
            }
        }
        return deslizando
    }

    private fun empezarSiToca(ev: MotionEvent) {
        val dy = ev.rawY - y0
        if (deslizando || abs(dy) <= umbral || abs(dy) <= abs(ev.rawX - x0) * 1.2f) return
        if (dentro?.canScrollVertically(if (dy < 0) 1 else -1) == true) return
        deslizando = true
        y0 = ev.rawY
        parent?.requestDisallowInterceptTouchEvent(true)
        ensenarPuntos()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ids.size < 2) return super.onTouchEvent(ev)
        anotar(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                empezarSiToca(ev)
                if (deslizando) colocar((ev.rawY - y0).coerceIn(-height.toFloat(), height.toFloat()))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (deslizando) {
                    vt?.computeCurrentVelocity(1000)
                    val v = vt?.yVelocity ?: 0f
                    val rapido = abs(v) > resources.displayMetrics.density * 400 && v * desp > 0
                    val pasar = ev.actionMasked == MotionEvent.ACTION_UP && (rapido || abs(desp) > height * 0.35f)
                    ir(if (!pasar) 0 else if (desp < 0) 1 else -1)
                }
                deslizando = false
                vt?.recycle()
                vt = null
            }
        }
        return true
    }

    // ------------------------------------------------------------------ puntos (a la derecha, un momento)

    private var animPuntos: ValueAnimator? = null

    private fun ensenarPuntos() {
        if (ids.size < 2) return
        removeCallbacks(apagarPuntos)
        animPuntos?.cancel()
        alfaPuntos = 1f
        invalidate()
        postDelayed(apagarPuntos, 1500)
    }

    private fun animarPuntos(a: Float) {
        animPuntos?.cancel()
        animPuntos = ValueAnimator.ofFloat(alfaPuntos, a).apply {
            duration = 300
            addUpdateListener {
                alfaPuntos = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (alfaPuntos <= 0f || ids.size < 2) return
        val r = context.dpf(2.6f)
        val paso = context.dpf(9f)
        val x = width - context.dpf(8f)
        var y = height / 2f - paso * (ids.size - 1) / 2f
        for (k in ids.indices) {
            pincel.color = 0xFF000000.toInt()
            pincel.alpha = (70 * alfaPuntos).toInt()
            canvas.drawCircle(x, y, r + context.dpf(1f), pincel)
            pincel.color = 0xFFFFFFFF.toInt()
            pincel.alpha = ((if (k == i) 255 else 110) * alfaPuntos).toInt()
            canvas.drawCircle(x, y, r, pincel)
            y += paso
        }
    }
}
