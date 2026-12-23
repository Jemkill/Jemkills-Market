package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.mantenerPulsado
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import kotlin.math.abs
import kotlin.math.hypot

/**
 * La rejilla de la pantalla de inicio o del dock. Cada [Pieza] ocupa una o varias casillas (carpetas y
 * widgets se pueden agrandar). Mantener pulsado saca el menú; si además se arrastra, el menú se cierra y
 * la pieza se mueve (también entre la pantalla de inicio y el dock, o encima de otra para hacer carpeta).
 */
class Rejilla(c: Context) : ViewGroup(c) {

    var columnas = 5
    var filas = 5
    var conEtiquetas = true
    var colorTexto = 0xFFFFFFFF.toInt()
    var sombra = true
    var tamIcono = c.dp(52)

    var alMantener: (Pieza, View) -> Unit = { _, _ -> }
    /** Con la pantalla de inicio bloqueada, mantener pulsado saca el menú pero no deja arrastrar. */
    var fija: () -> Boolean = { false }
    var alEmpezarMover: () -> Unit = {}
    var alSoltar: (origen: Rejilla, p: Pieza, v: View, rawX: Float, rawY: Float) -> Unit = { _, _, _, _, _ -> }

    var piezas: List<Pieza> = emptyList()
        private set

    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private var arrastrada: View? = null
    private var pieza: Pieza? = null
    private var x0 = 0f
    private var y0 = 0f
    private var movido = false

    init {
        clipChildren = false
        clipToPadding = false
    }

    /** Pone las piezas; [crear] hace la vista de cada una (la rejilla solo añade mantener pulsado y arrastrar). */
    fun poner(lista: List<Pieza>, crear: (Pieza) -> View) {
        removeAllViews()
        piezas = lista
        for (p in lista) {
            if (p.fuera || p.x + p.w > columnas || p.y + p.h > filas) continue
            val v = crear(p)
            v.tag = p
            v.mantenerPulsado {
                if (fija()) {
                    alMantener(p, v)
                    return@mantenerPulsado true
                }
                arrastrada = v
                pieza = p
                movido = false
                parent?.requestDisallowInterceptTouchEvent(true)
                alMantener(p, v)
                true
            }
            addView(v)
        }
    }

    /** La vista de una pieza (para el menú o para cambiarle el tamaño). */
    fun vistaDe(p: Pieza): View? = (0 until childCount).map { getChildAt(it) }.firstOrNull { it.tag === p }

    fun anchoCelda() = (width - paddingLeft - paddingRight) / columnas.coerceAtLeast(1)
    fun altoCelda() = (height - paddingTop - paddingBottom) / filas.coerceAtLeast(1)

    /** Los iconos sueltos (y las carpetas de una casilla) miden lo suyo y van centrados en su casilla. */
    private fun natural(v: View) = v is IconoVista || (v is CarpetaVista && v.pequena)

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        val cw = (w - paddingLeft - paddingRight) / columnas.coerceAtLeast(1)
        val ch = (h - paddingTop - paddingBottom) / filas.coerceAtLeast(1)
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            val p = v.tag as Pieza
            v.measure(
                MeasureSpec.makeMeasureSpec(cw * p.w, MeasureSpec.EXACTLY),
                if (natural(v)) MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
                else MeasureSpec.makeMeasureSpec(ch * p.h, MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = anchoCelda()
        val ch = altoCelda()
        for (k in 0 until childCount) {
            val v = getChildAt(k)
            val p = v.tag as Pieza
            val x = paddingLeft + p.x * cw
            val alto = ch * p.h
            val y = paddingTop + p.y * ch + if (natural(v)) (alto - v.measuredHeight) / 2 else 0
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        }
    }

    // ------------------------------------------------------------------ geometría (en coordenadas de pantalla)

    private fun origen(): IntArray {
        val p = IntArray(2)
        getLocationOnScreen(p)
        p[0] += paddingLeft
        p[1] += paddingTop
        return p
    }

    fun dentro(rawX: Float, rawY: Float): Boolean {
        val p = IntArray(2)
        getLocationOnScreen(p)
        return rawX >= p[0] && rawY >= p[1] && rawX < p[0] + width && rawY < p[1] + height
    }

    /** La casilla bajo un punto (sin comprobar si está fuera: se ajusta a la rejilla). */
    fun celdaEn(rawX: Float, rawY: Float): Pair<Int, Int> {
        val o = origen()
        val cx = ((rawX - o[0]) / anchoCelda().coerceAtLeast(1)).toInt().coerceIn(0, columnas - 1)
        val cy = ((rawY - o[1]) / altoCelda().coerceAtLeast(1)).toInt().coerceIn(0, filas - 1)
        return cx to cy
    }

    fun piezaEn(rawX: Float, rawY: Float): Pieza? {
        if (!dentro(rawX, rawY)) return null
        val (cx, cy) = celdaEn(rawX, rawY)
        return piezas.firstOrNull { it.ocupa(cx, cy) }
    }

    /** El dedo está cerca del centro de su casilla (soltar ahí un icono sobre otro hace una carpeta). */
    fun cercaDelCentro(rawX: Float, rawY: Float): Boolean {
        val o = origen()
        val cw = anchoCelda()
        val ch = altoCelda()
        val (cx, cy) = celdaEn(rawX, rawY)
        val dx = rawX - (o[0] + cx * cw + cw / 2f)
        val dy = rawY - (o[1] + cy * ch + ch / 2f)
        return abs(dx) < cw * 0.32f && abs(dy) < ch * 0.32f
    }

    /**
     * Dónde quedaría la casilla de arriba a la izquierda de [p] al soltarla. Los iconos van a la casilla del
     * dedo; lo que ocupa varias, según dónde está su vista (se ajusta para que quepa entera).
     */
    fun destinoPara(p: Pieza, v: View, rawX: Float, rawY: Float): Pair<Int, Int> {
        if (p.w == 1 && p.h == 1) return celdaEn(rawX, rawY)
        val o = origen()
        val cw = anchoCelda().coerceAtLeast(1)
        val ch = altoCelda().coerceAtLeast(1)
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val centroX = loc[0] + v.width * v.scaleX / 2f
        val centroY = loc[1] + v.height * v.scaleY / 2f
        val x = Math.round((centroX - p.w * cw / 2f - o[0]) / cw).coerceIn(0, (columnas - p.w).coerceAtLeast(0))
        val y = Math.round((centroY - p.h * ch / 2f - o[1]) / ch).coerceIn(0, (filas - p.h).coerceAtLeast(0))
        return x to y
    }

    /** Las casillas de una pieza, en coordenadas de pantalla. */
    fun rectDe(x: Int, y: Int, w: Int, h: Int): Rect {
        val o = origen()
        val cw = anchoCelda()
        val ch = altoCelda()
        return Rect(o[0] + x * cw, o[1] + y * ch, o[0] + (x + w) * cw, o[1] + (y + h) * ch)
    }

    /** Borde de casilla más cercano a un punto (para estirar una pieza con el dedo). */
    fun bordeX(rawX: Float) = Math.round((rawX - origen()[0]) / anchoCelda().coerceAtLeast(1).toFloat()).coerceIn(0, columnas)
    fun bordeY(rawY: Float) = Math.round((rawY - origen()[1]) / altoCelda().coerceAtLeast(1).toFloat()).coerceIn(0, filas)

    // ------------------------------------------------------------------ arrastrar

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
                    val escala = if (natural(v)) 1.12f else 1.04f
                    v.animate().scaleX(escala).scaleY(escala).setDuration(120).start()
                }
                if (movido) {
                    v.translationX = dx
                    v.translationY = dy
                }
            }
            MotionEvent.ACTION_UP -> {
                val p = pieza
                if (movido && p != null) alSoltar(this, p, v, ev.rawX, ev.rawY)
                terminar(v)
            }
            MotionEvent.ACTION_CANCEL -> terminar(v)
        }
        return true
    }

    private fun terminar(v: View) {
        arrastrada = null
        pieza = null
        v.translationZ = 0f
        v.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(150).start()
    }
}
