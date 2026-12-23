package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.Haptica
import com.atajosbotones.app.logica.golpe
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Las páginas de la pantalla de inicio, una al lado de otra: deslizar a los lados pasa de página. Solo se
 * pinta la página a la vista (las demás quedan INVISIBLE hasta que se empieza a deslizar), así lo que se
 * arrastra puede salirse de la rejilla hacia el dock sin que asomen las páginas vecinas.
 */
class Paginador(c: Context) : ViewGroup(c) {

    var pagina = 0
        private set

    /** Se llama al cambiar de página (ya colocada). */
    var alCambiar: (Int) -> Unit = {}

    /** Pantalla −1: deslizar a la derecha en la primera página la va sacando (null: no hay). */
    var menosUno: MenosUno? = null
    private var haciaMenosUno = false

    /** Tocar o mantener pulsado un hueco (donde no hay nada). */
    var alTocarHueco: () -> Unit = {}
    var alMantenerHueco: () -> Unit = {}

    private val mantener = Runnable {
        mantenido = true
        golpe(Haptica.Golpe.MEDIO)
        alMantenerHueco()
    }
    private var mantenido = false

    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private val minimaFling = ViewConfiguration.get(c).scaledMinimumFlingVelocity * 4
    private var x0 = 0f
    private var y0 = 0f
    private var ultimoX = 0f
    private var deslizando = false
    private var vt: VelocityTracker? = null
    private var animacion: ValueAnimator? = null

    init {
        clipChildren = false
        clipToPadding = false
    }

    val paginas get() = childCount

    /** Páginas que ahora no se ven (su horario o su modo no toca): se saltan al deslizar. */
    var ocultas: Set<Int> = emptySet()
        set(v) {
            if (field == v) return
            field = v
            ajustar()
        }

    /** Las que se ven, en orden. */
    private fun visibles(): List<Int> {
        val l = (0 until childCount).filter { it !in ocultas }
        return l.ifEmpty { (0 until childCount).toList() }
    }

    val cuantas get() = visibles().size

    /** En qué puesto queda una página entre las que se ven (si está oculta, el de la visible más cercana). */
    fun puesto(i: Int): Int {
        val l = visibles()
        val k = l.indexOf(i)
        return if (k >= 0) k else l.indices.minByOrNull { abs(l[it] - i) } ?: 0
    }

    private fun enPuesto(k: Int): Int {
        val l = visibles()
        return if (l.isEmpty()) 0 else l[k.coerceIn(0, l.size - 1)]
    }

    fun pagina(i: Int): View? = getChildAt(i)

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val h = MeasureSpec.getSize(hSpec)
        for (i in 0 until childCount) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        for (i in 0 until childCount) puesto(i).let { k -> getChildAt(i).layout(k * w, 0, (k + 1) * w, b - t) }
        if (animacion == null && !deslizando) scrollTo(puesto(pagina) * w, 0)
    }

    /** Va a una página (con animación o de golpe). */
    fun ir(i: Int, animado: Boolean = true) {
        val destino = enPuesto(puesto(i.coerceIn(0, (childCount - 1).coerceAtLeast(0))))
        animacion?.cancel()
        animacion = null
        if (!animado || width == 0) {
            pagina = destino
            scrollTo(puesto(destino) * width, 0)
            soloLaActual()
            alCambiar(pagina)
            return
        }
        todasVisibles()
        val a = ValueAnimator.ofInt(scrollX, puesto(destino) * width)
        a.duration = 260
        a.interpolator = DecelerateInterpolator(1.6f)
        a.addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
        a.addListener(object : android.animation.AnimatorListenerAdapter() {
            private var cancelada = false
            override fun onAnimationCancel(animation: android.animation.Animator) {
                cancelada = true
            }

            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (cancelada) return
                animacion = null
                pagina = destino
                soloLaActual()
                alCambiar(pagina)
            }
        })
        animacion = a
        a.start()
    }

    /** Tras cambiar las páginas (añadir, quitar): se queda en una que exista. */
    fun ajustar() {
        pagina = if (childCount == 0) 0 else enPuesto(puesto(pagina.coerceIn(0, childCount - 1)))
        requestLayout()
        soloLaActual()
    }

    private fun todasVisibles() {
        val l = visibles()
        for (i in 0 until childCount) getChildAt(i).visibility = if (i in l) View.VISIBLE else View.INVISIBLE
    }

    private fun soloLaActual() {
        for (i in 0 until childCount) getChildAt(i).visibility = if (i == pagina) View.VISIBLE else View.INVISIBLE
    }

    private fun puedeMenosUno(dx: Float) = menosUno != null && puesto(pagina) == 0 && dx > 0 && animacion == null && scrollX <= 0

    private fun empezarMenosUno() {
        haciaMenosUno = true
        menosUno?.empezar()
        parent?.requestDisallowInterceptTouchEvent(true)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (cuantas < 2 && menosUno == null) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = ev.rawX
                y0 = ev.rawY
                ultimoX = ev.rawX
                deslizando = false
                vt?.recycle()
                vt = VelocityTracker.obtain()
                anotar(ev)
                if (animacion != null) {
                    // Se coge la página al vuelo.
                    animacion?.cancel()
                    animacion = null
                    deslizando = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                anotar(ev)
                val dx = ev.rawX - x0
                val dy = ev.rawY - y0
                if (!deslizando && abs(dx) > umbral && abs(dx) > abs(dy) * 1.2f && puedeMenosUno(dx)) {
                    deslizando = true
                    empezarMenosUno()
                } else if (!deslizando && cuantas > 1 && abs(dx) > umbral && abs(dx) > abs(dy) * 1.2f) {
                    deslizando = true
                    ultimoX = ev.rawX
                    todasVisibles()
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (!deslizando) {
                vt?.recycle()
                vt = null
            }
        }
        return deslizando
    }

    /** Aquí solo llegan los toques que no ha cogido ninguna pieza: huecos y deslizar de página. */
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        anotar(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = ev.rawX
                y0 = ev.rawY
                ultimoX = ev.rawX
                mantenido = false
                if (vt == null) vt = VelocityTracker.obtain()
                postDelayed(mantener, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!deslizando) {
                    val lejos = abs(ev.rawX - x0) > umbral || abs(ev.rawY - y0) > umbral
                    if (lejos) removeCallbacks(mantener)
                    if (mantenido || abs(ev.rawX - x0) <= umbral) return true
                    if (puedeMenosUno(ev.rawX - x0) && abs(ev.rawX - x0) > abs(ev.rawY - y0)) {
                        deslizando = true
                        empezarMenosUno()
                        return true
                    }
                    if (cuantas < 2) return true
                    deslizando = true
                    ultimoX = ev.rawX
                    todasVisibles()
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (haciaMenosUno) {
                    menosUno?.mover((ev.rawX - x0).coerceAtLeast(0f))
                    return true
                }
                val max = (cuantas - 1) * width
                var nuevo = scrollX - (ev.rawX - ultimoX)
                // En los extremos se resiste un poco.
                if (nuevo < 0) nuevo = scrollX - (ev.rawX - ultimoX) / 3f
                if (nuevo > max) nuevo = scrollX - (ev.rawX - ultimoX) / 3f
                scrollTo(nuevo.roundToInt(), 0)
                ultimoX = ev.rawX
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(mantener)
                if (!deslizando && !mantenido && ev.actionMasked == MotionEvent.ACTION_UP &&
                    abs(ev.rawX - x0) <= umbral && abs(ev.rawY - y0) <= umbral
                ) {
                    alTocarHueco()
                }
                if (haciaMenosUno) {
                    vt?.computeCurrentVelocity(1000)
                    menosUno?.soltar(if (ev.actionMasked == MotionEvent.ACTION_UP) vt?.xVelocity ?: 0f else -1f)
                    haciaMenosUno = false
                    deslizando = false
                } else if (deslizando) {
                    vt?.computeCurrentVelocity(1000)
                    val v = vt?.xVelocity ?: 0f
                    val w = width.coerceAtLeast(1)
                    val destino = when {
                        v < -minimaFling -> puesto(pagina) + 1
                        v > minimaFling -> puesto(pagina) - 1
                        else -> ((scrollX + w / 2) / w)
                    }
                    deslizando = false
                    ir(enPuesto(destino))
                }
                vt?.recycle()
                vt = null
            }
        }
        return true
    }

    private fun anotar(ev: MotionEvent) {
        val copia = MotionEvent.obtain(ev)
        copia.setLocation(ev.rawX, ev.rawY)
        vt?.addMovement(copia)
        copia.recycle()
    }
}

/** Los puntos de las páginas (el de la página a la vista, más marcado). */
class Puntos(c: Context) : View(c) {
    var total = 1
        set(v) {
            field = v
            invalidate()
        }
    var actual = 0
        set(v) {
            field = v
            invalidate()
        }
    var color = 0xFFFFFFFF.toInt()
        set(v) {
            field = v
            invalidate()
        }

    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        if (total < 2) return
        val r = context.dpf(3.2f)
        val paso = context.dpf(14f)
        val inicioX = width / 2f - paso * (total - 1) / 2f
        for (i in 0 until total) {
            pincel.color = color
            pincel.alpha = if (i == actual) 255 else 90
            canvas.drawCircle(inicioX + i * paso, height / 2f, r, pincel)
        }
    }
}
