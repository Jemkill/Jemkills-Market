package com.atajosbotones.app.profundidad

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.Typeface
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Las tres capas del efecto profundidad: foto, reloj y sujeto recortado (la misma foto sin fondo, del mismo
 * tamaño, así que con la misma matriz queda encima justo en su sitio). La usan la pantalla de bloqueo y la
 * vista previa del editor; el tamaño del reloj va en proporción al ancho, así que las dos se ven iguales.
 */
class VistaProfundidad(c: Context) : View(c) {

    var fondo: Bitmap? = null
        set(v) {
            field = v
            borrosa = v?.let { Profundidad.difuminada(it) }
            invalidate()
        }
    private var borrosa: Bitmap? = null
    var sujeto: Bitmap? = null
        set(v) {
            field = v
            centroSujeto = v?.let { centroOpaco(it) }
            invalidate()
        }

    /** Centro de lo que no es transparente del sujeto (en píxeles de la foto): alrededor de él se escala. */
    private var centroSujeto: android.graphics.PointF? = null
    private val matrizSujeto = Matrix()

    private fun centroOpaco(b: Bitmap): android.graphics.PointF {
        val paso = maxOf(1, maxOf(b.width, b.height) / 200)
        var x0 = b.width
        var y0 = b.height
        var x1 = 0
        var y1 = 0
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                if ((b.getPixel(x, y) ushr 24) > 40) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    if (y > y1) y1 = y
                }
                x += paso
            }
            y += paso
        }
        return if (x1 < x0) android.graphics.PointF(b.width / 2f, b.height / 2f) else android.graphics.PointF((x0 + x1) / 2f, (y0 + y1) / 2f)
    }

    /** La matriz del sujeto: la de la foto, escalada alrededor de su centro y movida. */
    private fun ajustarSujeto() {
        matrizSujeto.set(matriz)
        val c = centroSujeto ?: return
        val p = floatArrayOf(c.x, c.y)
        matriz.mapPoints(p)
        val e = estilo
        matrizSujeto.postScale(e.sujetoTam, e.sujetoTam, p[0], p[1])
        matrizSujeto.postTranslate(e.sujetoX * width, e.sujetoY * height)
    }

    /** Mover el sujeto (en el editor, con «Mover: Sujeto»). */
    fun moverSujeto(ddx: Float, ddy: Float): Profundidad.Estilo {
        val e = estilo
        val n = e.copy(
            sujetoX = (e.sujetoX + ddx / width).coerceIn(-1f, 1f),
            sujetoY = (e.sujetoY + ddy / height).coerceIn(-1f, 1f),
        )
        estilo = n
        return n
    }

    fun escalarSujeto(factor: Float): Profundidad.Estilo {
        val e = estilo
        val n = e.copy(sujetoTam = (e.sujetoTam * factor).coerceIn(SUJETO_MIN, SUJETO_MAX))
        estilo = n
        return n
    }

    companion object {
        const val SUJETO_MIN = 0.25f
        const val SUJETO_MAX = 2f
    }
    var estilo = Profundidad.Estilo()
        set(v) {
            field = v
            invalidate()
        }

    private val pintura = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /**
     * Los dos botones de abajo ([Botones]): icono, si el icono es un glifo (se pinta de blanco) y si está encendido
     * (la linterna). `null`: sin botón. Los pone quien usa la vista.
     */
    class Boton(val icono: Drawable?, val glifo: Boolean, val encendido: Boolean = false)

    var botones: List<Boton?> = listOf(null, null)

    /** Widgets debajo del reloj (los lee la pantalla de bloqueo; el editor los deja vacíos). */
    var piezas: List<WidgetsBloqueo.Pieza> = emptyList()
        set(v) {
            field = v
            invalidate()
        }

    /** El botón que se está pulsando (se dibuja más grande, como en iOS), o -1. */
    var pulsado = -1
        set(v) {
            field = v
            invalidate()
        }

    /** Dónde quedó el reloj (con la fecha) en el último dibujo, para tocarlo en el editor. */
    val zonaReloj = RectF()

    /** Hueco de los widgets bajo el reloj (en el editor se toca para elegirlos, como en iOS). */
    val zonaWidgets = RectF()

    /** Marco alrededor del reloj (el editor lo enseña mientras se cambia). */
    var marcarReloj = false
        set(v) {
            field = v
            invalidate()
        }

    private val circulo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val marco = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xCCFFFFFF.toInt()
    }

    /** Centro y radio del botón [lado] (0 izquierda, 1 derecha), como los de iOS. */
    fun centroBoton(lado: Int): Triple<Float, Float, Float> {
        val r = width * 0.068f
        val x = if (lado == 0) width * 0.19f else width * 0.81f
        return Triple(x, height - height * 0.095f, r)
    }

    /** El botón que hay en (x, y), o -1. */
    fun botonEn(x: Float, y: Float): Int {
        for (lado in 0..1) {
            if (botones.getOrNull(lado) == null) continue
            val (cx, cy, r) = centroBoton(lado)
            val dx = x - cx
            val dy = y - cy
            if (dx * dx + dy * dy <= r * r * 2.2f) return lado
        }
        return -1
    }
    private val reloj = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fecha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val matriz = Matrix()
    private val hora = SimpleDateFormat("H:mm", Locale.getDefault())
    private val dia = SimpleDateFormat("EEEE, d 'de' MMMM", Locale.getDefault())

    /** Encaja la foto llenando la vista («centerCrop») con el zoom y el encuadre elegidos. */
    private fun ajustar(b: Bitmap) {
        Profundidad.matrizFoto(b, width, height, estilo, matriz)
    }

    /** Mover el encuadre al arrastrar en la vista previa; devuelve el estilo nuevo. */
    fun arrastrar(ddx: Float, ddy: Float): Profundidad.Estilo {
        val b = fondo ?: return estilo
        val k = maxOf(width / b.width.toFloat(), height / b.height.toFloat()) *
            estilo.zoom.coerceIn(Profundidad.ZOOM_MIN, Profundidad.ZOOM_MAX)
        // Lo que sobra (foto grande, negativo) o falta (foto pequeña, positivo): en los dos casos se puede mover.
        val rx = width - b.width * k
        val ry = height - b.height * k
        var e = estilo
        if (Math.abs(rx) > 1f) e = e.copy(ox = ((rx * e.ox + ddx) / rx).coerceIn(0f, 1f))
        if (Math.abs(ry) > 1f) e = e.copy(oy = ((ry * e.oy + ddy) / ry).coerceIn(0f, 1f))
        estilo = e
        return e
    }

    /** Zoom con dos dedos: el punto ([fx], [fy]) de la foto se queda debajo de los dedos. */
    fun pellizcar(factor: Float, fx: Float, fy: Float): Profundidad.Estilo {
        val b = fondo ?: return estilo
        val base = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
        val e = estilo
        val z2 = (e.zoom * factor).coerceIn(Profundidad.ZOOM_MIN, Profundidad.ZOOM_MAX)
        val k1 = base * e.zoom.coerceIn(Profundidad.ZOOM_MIN, Profundidad.ZOOM_MAX)
        val k2 = base * z2
        fun eje(ancho: Int, lado: Int, o: Float, f: Float): Float {
            val r1 = ancho - lado * k1
            val r2 = ancho - lado * k2
            if (Math.abs(r2) < 1f) return 0.5f
            val punto = (f - r1 * o) / k1
            return ((f - punto * k2) / r2).coerceIn(0f, 1f)
        }
        val n = e.copy(zoom = z2, ox = eje(width, b.width, e.ox, fx), oy = eje(height, b.height, e.oy, fy))
        estilo = n
        return n
    }

    override fun onDraw(canvas: Canvas) {
        val f = fondo
        if (f == null) {
            canvas.drawColor(Color.BLACK)
        } else {
            ajustar(f)
            pintura.colorFilter = Profundidad.filtroFoto(estilo)
            canvas.drawColor(Color.BLACK)
            if (sujeto != null && estilo.profundidad && Profundidad.sujetoSuelto(estilo)) {
                // El sujeto va suelto: de fondo, el relleno (la foto lo tiene dentro y saldría dos veces).
                Profundidad.dibujarRelleno(canvas, width, height, f, borrosa, estilo, pintura, siempre = true)
            } else {
                Profundidad.dibujarRelleno(canvas, width, height, f, borrosa, estilo, pintura)
                canvas.drawBitmap(f, matriz, pintura)
            }
        }
        val ahora = Date()
        // Reloj (debajo del sujeto).
        val texto = hora.format(ahora)
        // La fecha, en la misma familia y seminegrita, como en iOS.
        fecha.typeface = Fuentes.conPeso(context, estilo.fuente, 600)
        reloj.color = estilo.color
        val centro = height * estilo.altura
        val r = medirReloj(texto)
        reloj.typeface = r.tipo
        reloj.textSize = r.tamano
        // Se centra la altura real de las cifras (el eje de alto no cambia las medidas de la fuente).
        reloj.getTextBounds(texto, 0, texto.length, caja)
        val alto = caja.height() * r.escalaY
        val base = centro + alto / 2f
        canvas.save()
        canvas.scale(r.escalaX, r.escalaY, width / 2f, centro)
        canvas.drawText(texto, width / 2f, centro - (caja.top + caja.bottom) / 2f, reloj)
        canvas.restore()
        // El sujeto, encima del reloj.
        val s = sujeto
        if (f != null && s != null && estilo.profundidad) {
            ajustarSujeto()
            canvas.drawBitmap(s, matrizSujeto, pintura)
        }
        // La fecha, encima de todo para que siempre se lea.
        if (estilo.fecha) {
            fecha.textSize = width * 0.048f
            fecha.color = estilo.color
            fecha.setShadowLayer(width * 0.01f, 0f, 0f, 0x55000000)
            val texto = dia.format(ahora).replaceFirstChar { it.titlecase(Locale.getDefault()) }
            canvas.drawText(texto, width / 2f, yFecha(base, alto), fecha)
        }
        // Zona del reloj (con la fecha) para el editor.
        val mitad = maxOf(reloj.measureText(texto) * r.escalaX, width * 0.3f) / 2f
        val arriba = if (estilo.fecha) yFecha(base, alto) - width * 0.048f * 1.2f else base - alto
        WidgetsBloqueo.dibujar(context, canvas, piezas, width / 2f, base + width * 0.05f, width.toFloat(), estilo.color, fecha.typeface)
        zonaReloj.set(width / 2f - mitad, arriba - width * 0.02f, width / 2f + mitad, base + width * 0.03f)
        zonaWidgets.set(width * 0.08f, base + width * 0.035f, width * 0.92f, base + width * 0.165f)
        if (marcarReloj) {
            marco.strokeWidth = width * 0.006f
            canvas.drawRoundRect(zonaReloj, width * 0.04f, width * 0.04f, marco)
            canvas.drawRoundRect(zonaWidgets, width * 0.04f, width * 0.04f, marco)
            if (piezas.isEmpty()) {
                fecha.color = estilo.color
                canvas.drawText("+ Añadir widgets", width / 2f, zonaWidgets.centerY() + fecha.textSize * 0.35f, fecha)
            }
        }
        dibujarBotones(canvas)
    }

    private fun dibujarBotones(canvas: Canvas) {
        for (lado in 0..1) {
            val b = botones.getOrNull(lado) ?: continue
            var (cx, cy, r) = centroBoton(lado)
            if (pulsado == lado) r *= 1.25f
            // Cristal oscuro, o blanco si está encendido (como la linterna de iOS).
            circulo.color = if (b.encendido) 0xF2FFFFFF.toInt() else 0x59000000
            canvas.drawCircle(cx, cy, r, circulo)
            val icono = b.icono ?: continue
            val m = (r * if (b.glifo) 0.52f else 0.62f).toInt()
            icono.setBounds((cx - m).toInt(), (cy - m).toInt(), (cx + m).toInt(), (cy + m).toInt())
            if (b.glifo) icono.setTint(if (b.encendido) 0xFF111111.toInt() else 0xFFFFFFFF.toInt())
            icono.draw(canvas)
        }
    }

    private val caja = Rect()

    /** Línea de la fecha: encima del reloj, pero nunca debajo de la barra de estado (con el reloj muy alto). */
    private fun yFecha(base: Float, alto: Float): Float {
        val t = width * 0.048f
        return maxOf(base - alto * 1.18f - t * 0.45f, height * 0.045f + t * 1.6f)
    }

    private class Reloj(val tipo: android.graphics.Typeface, val tamano: Float, val escalaX: Float, val escalaY: Float)

    /**
     * Cómo dibujar el reloj para que las cifras midan [Profundidad.Estilo.ancho] veces su ancho normal y
     * [Profundidad.Estilo.estirar] veces su alto, deformándolas lo menos posible:
     * - con eje de alto (las de HyperOS): se alargan con `HGHT`, como hace HyperOS, y el ancho con `wdth`;
     * - con eje de ancho: se dibujan más grandes y la fuente se estrecha (`wdth`) hasta el ancho pedido;
     * - sin ejes: se estiran (y se les baja un poco el grosor, para que los trazos no engorden).
     * Lo que los ejes no alcanzan, se estira.
     */
    private fun medirReloj(texto: String): Reloj {
        val e = estilo
        val n = e.fuente
        val f = Fuentes.fuente(n)
        val peso = Fuentes.peso(e.grosor)
        val s = width * e.tamano
        val k = e.estirar.coerceIn(1f, 5f)
        val normal = Fuentes.variable(context, n, peso, null, null)
        fun ancho(t: android.graphics.Typeface, tam: Float): Float {
            reloj.typeface = t
            reloj.textSize = tam
            return reloj.measureText(texto)
        }
        fun alto(t: android.graphics.Typeface, tam: Float): Float {
            reloj.typeface = t
            reloj.textSize = tam
            reloj.getTextBounds(texto, 0, texto.length, caja)
            return caja.height().toFloat()
        }
        val ancho0 = ancho(normal, s)
        val objetivo = ancho0 * e.ancho.coerceIn(0.3f, 2f)
        if (ancho0 <= 0f) return Reloj(normal, s, 1f, k)

        /** El `wdth` que deja el texto más cerca de [objetivo] a tamaño [tam]: fuente y ancho que mide. */
        fun buscarAncho(tam: Float, p: Int, hght: Float?): Pair<android.graphics.Typeface, Float> {
            val w = f.wdth ?: return Fuentes.variable(context, n, p, null, hght).let { it to ancho(it, tam) }
            var lo = w.first
            var hi = w.third
            val tLo = Fuentes.variable(context, n, p, lo, hght)
            val aLo = ancho(tLo, tam)
            if (aLo >= objetivo) return tLo to aLo
            val tHi = Fuentes.variable(context, n, p, hi, hght)
            val aHi = ancho(tHi, tam)
            if (aHi <= objetivo) return tHi to aHi
            repeat(7) {
                val medio = (lo + hi) / 2f
                if (ancho(Fuentes.variable(context, n, p, medio, hght), tam) > objetivo) hi = medio else lo = medio
            }
            val t = Fuentes.variable(context, n, p, lo, hght)
            return t to ancho(t, tam)
        }

        val hg = f.hght
        if (hg != null) {
            // Eje de alto: a la altura normal (HGHT mínimo) y a la máxima, y en medio casi lineal.
            val h0 = alto(normal, s)
            val hMax = alto(Fuentes.variable(context, n, peso, null, hg.second), s)
            val meta = h0 * k
            val (hv, resto) = when {
                hMax <= h0 + 1f -> hg.first to k
                meta >= hMax -> hg.second to meta / hMax
                else -> hg.first + (hg.second - hg.first) * (meta - h0) / (hMax - h0) to 1f
            }
            val (t, a) = buscarAncho(s, peso, hv)
            return Reloj(t, s, if (a > 0f) objetivo / a else 1f, resto)
        }
        if (f.wdth != null) {
            // Más grande y más estrecha: mide lo pedido de ancho y k veces de alto.
            val grande = s * k
            val p = (peso / Math.pow(k.toDouble(), 0.6)).toInt()
            val (t, a) = buscarAncho(grande, p, null)
            if (a <= 0f) return Reloj(t, grande, 1f, 1f)
            // Ni lo más estrecho basta: más pequeña, y lo que falta de alto se estira.
            if (a > objetivo) {
                val tam = grande * objetivo / a
                return Reloj(t, tam, 1f, grande / tam)
            }
            return Reloj(t, grande, objetivo / a, 1f)
        }
        val p = if (k > 1.01f) (peso / Math.pow(k.toDouble(), 0.5)).toInt() else peso
        return Reloj(Fuentes.variable(context, n, p, null, null), s, objetivo / ancho0, k)
    }

    // --- Al cambiar el minuto, se repinta ---

    private val tic = object : Runnable {
        override fun run() {
            invalidate()
            val ahora = System.currentTimeMillis()
            postDelayed(this, 60_000 - ahora % 60_000 + 50)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(tic)
        tic.run()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tic)
        super.onDetachedFromWindow()
    }
}
