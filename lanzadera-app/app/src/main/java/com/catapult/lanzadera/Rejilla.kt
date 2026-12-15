package com.catapult.lanzadera

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.hypot

/**
 * Casillas de la pantalla de inicio o del dock. Mantener pulsado un icono saca su menú; si además se
 * arrastra, el menú se cierra y el icono se mueve (también entre la pantalla de inicio y el dock).
 */
class Rejilla(c: Context) : ViewGroup(c) {

    var columnas = 5
    var filas = 5
    var conEtiquetas = true
    var colorTexto = 0xFFFFFFFF.toInt()
    var sombra = true

    var alPulsar: (Elemento, IconoVista) -> Unit = { _, _ -> }
    var alMantener: (Elemento, IconoVista, Int) -> Unit = { _, _, _ -> }
    var alEmpezarMover: () -> Unit = {}
    var alSoltar: (origen: Rejilla, indice: Int, rawX: Float, rawY: Float) -> Unit = { _, _, _, _ -> }

    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private var arrastrada: IconoVista? = null
    private var origen = -1
    private var x0 = 0f
    private var y0 = 0f
    private var movido = false

    init {
        clipChildren = false
        clipToPadding = false
    }

    fun poner(lista: List<Elemento?>, nombre: (Elemento) -> String) {
        removeAllViews()
        lista.forEachIndexed { i, e ->
            if (e == null) return@forEachIndexed
            val v = IconoVista(context)
            v.tag = i
            v.conEtiqueta = conEtiquetas
            v.colorTexto(colorTexto, sombra)
            v.mostrar(e, nombre(e))
            v.setOnClickListener { alPulsar(e, v) }
            v.setOnLongClickListener {
                arrastrada = v
                origen = i
                movido = false
                parent?.requestDisallowInterceptTouchEvent(true)
                alMantener(e, v, i)
                true
            }
            addView(v)
        }
    }

    private fun anchoCelda() = width / columnas.coerceAtLeast(1)
    private fun altoCelda() = height / filas.coerceAtLeast(1)

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        val cw = w / columnas.coerceAtLeast(1)
        for (i in 0 until childCount) {
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec(cw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = anchoCelda()
        val ch = altoCelda()
        for (k in 0 until childCount) {
            val v = getChildAt(k)
            val i = v.tag as Int
            val x = (i % columnas) * cw
            val y = (i / columnas) * ch + (ch - v.measuredHeight) / 2
            v.layout(x, y, x + cw, y + v.measuredHeight)
        }
    }

    /** La casilla que hay bajo un punto de la pantalla, o null si está fuera. */
    fun indiceEn(rawX: Float, rawY: Float): Int? {
        val p = IntArray(2)
        getLocationOnScreen(p)
        val x = rawX - p[0]
        val y = rawY - p[1]
        if (x < 0 || y < 0 || x >= width || y >= height) return null
        val i = (y / altoCelda()).toInt() * columnas + (x / anchoCelda()).toInt()
        return i.coerceIn(0, columnas * filas - 1)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            x0 = ev.rawX
            y0 = ev.rawY
            arrastrada = null
        }
        return arrastrada != null
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        val v = arrastrada ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - x0
                val dy = ev.rawY - y0
                if (!movido && hypot(dx, dy) > umbral) {
                    movido = true
                    alEmpezarMover()
                    v.translationZ = context.dpf(8f)
                    v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).start()
                }
                if (movido) {
                    v.translationX = dx
                    v.translationY = dy
                }
            }
            MotionEvent.ACTION_UP -> {
                if (movido) alSoltar(this, origen, ev.rawX, ev.rawY)
                terminar(v)
            }
            MotionEvent.ACTION_CANCEL -> terminar(v)
        }
        return true
    }

    private fun terminar(v: View) {
        arrastrada = null
        v.translationZ = 0f
        v.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(150).start()
    }
}
