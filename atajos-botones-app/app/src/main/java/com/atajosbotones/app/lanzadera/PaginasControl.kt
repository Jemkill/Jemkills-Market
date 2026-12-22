package com.atajosbotones.app.lanzadera

import android.animation.ValueAnimator
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import kotlin.math.abs

/** Cuántas casillas ocupa un botón del centro de control (4 por fila). */
enum class TamanoMosaico(val clave: String, val nombre: String, val w: Int, val h: Int) {
    PEQUENO("1", "Pequeño", 1, 1),
    MEDIANO("2", "Mediano", 2, 1),
    GRANDE("4", "Grande", 2, 2);

    companion object {
        fun de(s: String) = entries.firstOrNull { it.clave == s } ?: MEDIANO
    }
}

/** Un botón colocado en una página del centro de control, con su tamaño. */
class Puesto(val m: Mosaico, var tam: TamanoMosaico = TamanoMosaico.MEDIANO)

/** Rejilla de 4 columnas que coloca cada botón en el primer hueco donde cabe, en orden. */
class RejillaControl(c: Context) : ViewGroup(c) {
    private val columnas = 4
    private val alto = c.dp(68)
    private val hueco = c.dp(10)
    private val sitios = mutableListOf<IntArray>() // x, y, w, h en casillas
    private var filas = 0

    fun anadir(v: View, t: TamanoMosaico) {
        v.tag = t
        addView(v)
    }

    private fun colocar() {
        sitios.clear()
        val ocupado = mutableListOf<BooleanArray>()
        fun libre(x: Int, y: Int, w: Int, h: Int): Boolean {
            for (j in y until y + h) for (i in x until x + w) if (ocupado.getOrNull(j)?.get(i) == true) return false
            return true
        }
        for (k in 0 until childCount) {
            val t = getChildAt(k).tag as TamanoMosaico
            var y = 0
            var puesto = false
            while (!puesto) {
                for (x in 0..columnas - t.w) {
                    if (!libre(x, y, t.w, t.h)) continue
                    while (ocupado.size < y + t.h) ocupado.add(BooleanArray(columnas))
                    for (j in y until y + t.h) for (i in x until x + t.w) ocupado[j][i] = true
                    sitios.add(intArrayOf(x, y, t.w, t.h))
                    puesto = true
                    break
                }
                y++
            }
        }
        filas = ocupado.size
    }

    private fun ancho(total: Int) = (total - hueco * (columnas - 1)) / columnas.toFloat()

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        colocar()
        val cw = ancho(w)
        for (k in 0 until childCount) {
            val s = sitios[k]
            getChildAt(k).measure(
                MeasureSpec.makeMeasureSpec((cw * s[2] + hueco * (s[2] - 1)).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(alto * s[3] + hueco * (s[3] - 1), MeasureSpec.EXACTLY),
            )
        }
        setMeasuredDimension(w, if (filas == 0) 0 else filas * alto + (filas - 1) * hueco)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val cw = ancho(r - l)
        for (k in 0 until childCount) {
            val v = getChildAt(k)
            val x = (sitios[k][0] * (cw + hueco)).toInt()
            val y = sitios[k][1] * (alto + hueco)
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        }
    }
}

/**
 * Las páginas de botones del centro de control: se pasa de una a otra deslizando a los lados por cualquier parte
 * del panel. En la primera, deslizar a la derecha sigue pasando a las notificaciones ([CambioLateral]).
 */
class PaginasControl(c: Context) : ViewGroup(c) {
    var pagina = 0
        private set
    var alCambiar: (Int) -> Unit = {}

    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private val separacion = c.dp(32) // que no asome la página de al lado en los márgenes
    private var x0 = 0f
    private var y0 = 0f
    private var base = 0
    private var bloqueado = false
    private var vt: VelocityTracker? = null
    private var anim: ValueAnimator? = null
    var activo = false
        private set

    private val paso get() = width + separacion

    init {
        clipChildren = false
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        var h = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            h = maxOf(h, v.measuredHeight)
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) getChildAt(i).let { it.layout(i * paso, 0, i * paso + it.measuredWidth, it.measuredHeight) }
        if (anim == null && !activo) scrollTo(pagina * paso, 0)
    }

    fun ir(i: Int, animado: Boolean) {
        anim?.cancel()
        anim = null
        pagina = i.coerceIn(0, (childCount - 1).coerceAtLeast(0))
        alCambiar(pagina)
        if (!animado || width == 0) {
            scrollTo(pagina * paso, 0)
            return
        }
        anim = ValueAnimator.ofInt(scrollX, pagina * paso).apply {
            duration = 260
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
            start()
        }
    }

    private fun anotar(ev: MotionEvent) {
        val copia = MotionEvent.obtain(ev)
        copia.setLocation(ev.rawX, ev.rawY)
        vt?.addMovement(copia)
        copia.recycle()
    }

    /** Le llegan todos los toques del panel; devuelve si se está pasando de página. */
    fun procesar(panel: View, ev: MotionEvent): Boolean {
        if (childCount < 2) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = ev.rawX
                y0 = ev.rawY
                activo = false
                bloqueado = bloqueaLateral(panel, ev.rawX, ev.rawY)
                vt?.recycle()
                vt = VelocityTracker.obtain()
                anotar(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                anotar(ev)
                val dx = ev.rawX - x0
                val dy = ev.rawY - y0
                if (!activo && !bloqueado) {
                    if (abs(dy) > umbral && abs(dy) >= abs(dx)) bloqueado = true
                    // En la primera, hacia la derecha es para pasar a las notificaciones.
                    else if (abs(dx) > umbral && abs(dx) > abs(dy) * 1.2f && (dx < 0 || pagina > 0)) {
                        anim?.cancel()
                        anim = null
                        activo = true
                        base = scrollX
                        x0 = ev.rawX
                        panel.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                if (activo) {
                    val max = (childCount - 1) * paso
                    var x = base - (ev.rawX - x0)
                    if (x > max) x = max + (x - max) / 3f
                    if (x < 0) x /= 3f
                    scrollTo(x.toInt(), 0)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val era = activo
                if (activo) {
                    vt?.computeCurrentVelocity(1000)
                    val v = vt?.xVelocity ?: 0f
                    val rapido = resources.displayMetrics.density * 400
                    activo = false
                    ir(if (v < -rapido) pagina + 1 else if (v > rapido) pagina - 1 else (scrollX + paso / 2) / paso.coerceAtLeast(1), true)
                }
                vt?.recycle()
                vt = null
                return era
            }
        }
        return activo
    }
}
