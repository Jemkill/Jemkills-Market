package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.Haptica
import com.atajosbotones.app.logica.golpe
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import kotlin.math.hypot

/**
 * Cambiar el tamaño de una carpeta o de un widget en la propia pantalla de inicio, como en HyperOS: un marco
 * con cuatro tiradores; al arrastrar uno, la pieza crece o encoge casilla a casilla (sin pisar otras).
 * Tocar fuera del marco termina.
 */
@SuppressLint("ViewConstructor")
class MarcoTamano(
    private val act: InicioActivity,
    private val rejilla: Rejilla,
    private val pieza: Pieza,
    private val piezas: List<Pieza>,
    private val minimoW: Int,
    private val minimoH: Int,
    private val alCambiar: () -> Unit,
    private val alTerminar: () -> Unit,
) : View(act) {

    private enum class Lado { IZQUIERDA, ARRIBA, DERECHA, ABAJO }

    private val acento = Colores(act).acento
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = act.dpf(2.5f)
        color = acento
    }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val radioTirador = act.dpf(9f)
    private val alcance = act.dpf(36f)
    private val r = RectF()
    private var lado: Lado? = null
    private var terminado = false

    init {
        isClickable = true
    }

    /** El marco, en coordenadas de esta vista. */
    private fun calcular() {
        val c = rejilla.rectDe(pieza.x, pieza.y, pieza.w, pieza.h)
        val yo = IntArray(2)
        getLocationOnScreen(yo)
        val m = act.dpf(2f)
        r.set(c.left - yo[0] + m, c.top - yo[1] + m, c.right - yo[0] - m, c.bottom - yo[1] - m)
    }

    private fun tiradores(): List<Pair<Lado, Pair<Float, Float>>> = listOf(
        Lado.IZQUIERDA to (r.left to r.centerY()),
        Lado.ARRIBA to (r.centerX() to r.top),
        Lado.DERECHA to (r.right to r.centerY()),
        Lado.ABAJO to (r.centerX() to r.bottom),
    )

    override fun onDraw(canvas: Canvas) {
        calcular()
        val radio = act.dpf(20f)
        canvas.drawRoundRect(r, radio, radio, borde)
        for ((_, p) in tiradores()) {
            canvas.drawCircle(p.first, p.second, radioTirador, relleno)
            canvas.drawCircle(p.first, p.second, radioTirador, borde)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                calcular()
                lado = tiradores().minByOrNull { hypot(ev.x - it.second.first, ev.y - it.second.second) }
                    ?.takeIf { hypot(ev.x - it.second.first, ev.y - it.second.second) < alcance }?.first
                if (lado == null && !r.contains(ev.x, ev.y)) terminar()
            }
            MotionEvent.ACTION_MOVE -> lado?.let { estirar(it, ev.rawX, ev.rawY) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> lado = null
        }
        return true
    }

    private fun estirar(l: Lado, rawX: Float, rawY: Float) {
        var x = pieza.x
        var y = pieza.y
        var w = pieza.w
        var h = pieza.h
        when (l) {
            Lado.IZQUIERDA -> {
                val nx = rejilla.bordeX(rawX).coerceAtMost(pieza.x + pieza.w - minimoW)
                w = pieza.x + pieza.w - nx
                x = nx
            }
            Lado.DERECHA -> w = (rejilla.bordeX(rawX) - pieza.x).coerceAtLeast(minimoW)
            Lado.ARRIBA -> {
                val ny = rejilla.bordeY(rawY).coerceAtMost(pieza.y + pieza.h - minimoH)
                h = pieza.y + pieza.h - ny
                y = ny
            }
            Lado.ABAJO -> h = (rejilla.bordeY(rawY) - pieza.y).coerceAtLeast(minimoH)
        }
        if (w < 1 || h < 1) return
        if (x == pieza.x && y == pieza.y && w == pieza.w && h == pieza.h) return
        if (!Escritorio.cabe(piezas, x, y, w, h, rejilla.columnas, rejilla.filas, pieza)) return
        pieza.x = x
        pieza.y = y
        pieza.w = w
        pieza.h = h
        golpe(Haptica.Golpe.LIGERO)
        alCambiar()
        invalidate()
    }

    fun terminar() {
        if (terminado) return
        terminado = true
        (parent as? ViewGroup)?.removeView(this)
        alTerminar()
    }
}
