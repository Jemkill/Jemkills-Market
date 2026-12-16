package com.atajosbotones.app.profundidad

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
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
            invalidate()
        }
    var sujeto: Bitmap? = null
        set(v) {
            field = v
            invalidate()
        }
    var estilo = Profundidad.Estilo()
        set(v) {
            field = v
            invalidate()
        }

    private val pintura = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val reloj = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fecha = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val matriz = Matrix()
    private val hora = SimpleDateFormat("H:mm", Locale.getDefault())
    private val dia = SimpleDateFormat("EEEE, d 'de' MMMM", Locale.getDefault())

    /** Encaja la foto llenando la vista («centerCrop») con el encuadre elegido. */
    private fun ajustar(b: Bitmap): Float {
        val k = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
        val dx = (width - b.width * k) * estilo.ox
        val dy = (height - b.height * k) * estilo.oy
        matriz.setScale(k, k)
        matriz.postTranslate(dx, dy)
        return k
    }

    /** Mover el encuadre al arrastrar en la vista previa; devuelve el estilo nuevo. */
    fun arrastrar(ddx: Float, ddy: Float): Profundidad.Estilo {
        val b = fondo ?: return estilo
        val k = maxOf(width / b.width.toFloat(), height / b.height.toFloat())
        val rx = width - b.width * k
        val ry = height - b.height * k
        var e = estilo
        if (rx < -1f) e = e.copy(ox = ((rx * e.ox + ddx) / rx).coerceIn(0f, 1f))
        if (ry < -1f) e = e.copy(oy = ((ry * e.oy + ddy) / ry).coerceIn(0f, 1f))
        estilo = e
        return e
    }

    override fun onDraw(canvas: Canvas) {
        val f = fondo
        if (f == null) {
            canvas.drawColor(Color.BLACK)
        } else {
            ajustar(f)
            canvas.drawBitmap(f, matriz, pintura)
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
        // Las cifras no tienen parte de abajo: se centra la altura de una cifra, no la de toda la línea.
        val altoDibujado = -reloj.fontMetrics.ascent * 0.72f
        val alto = altoDibujado * r.escalaY
        val base = centro + alto / 2f
        canvas.save()
        canvas.scale(1f, r.escalaY, width / 2f, centro)
        canvas.drawText(texto, width / 2f, centro + altoDibujado / 2f, reloj)
        canvas.restore()
        // El sujeto, encima del reloj.
        val s = sujeto
        if (f != null && s != null) canvas.drawBitmap(s, matriz, pintura)
        // La fecha, encima de todo para que siempre se lea.
        if (estilo.fecha) {
            fecha.textSize = width * 0.048f
            fecha.color = estilo.color
            fecha.setShadowLayer(width * 0.01f, 0f, 0f, 0x55000000)
            val texto = dia.format(ahora).replaceFirstChar { it.titlecase(Locale.getDefault()) }
            canvas.drawText(texto, width / 2f, base - alto * 1.18f - fecha.textSize * 0.45f, fecha)
        }
    }

    private class Reloj(val tipo: android.graphics.Typeface, val tamano: Float, val escalaY: Float)

    /**
     * Cómo dibujar el reloj para que mida lo mismo de ancho que sin alargar y [Profundidad.Estilo.estirar] veces
     * más de alto:
     * - con una fuente con eje de ancho, la propia fuente estrecha las cifras (`wdth`) y se dibujan más grandes,
     *   así que no se deforman; si ni lo más estrecho basta, el resto se estira;
     * - sin eje de ancho, se estira en vertical.
     * En los dos casos se baja un poco el grosor al alargar, para que los trazos no engorden.
     */
    private fun medirReloj(texto: String): Reloj {
        val e = estilo
        val f = Fuentes.fuente(e.fuente)
        val peso = Fuentes.pesos[e.grosor.coerceIn(0, Fuentes.pesos.size - 1)].second
        val s = width * e.tamano
        val k = e.estirar.coerceIn(1f, 4f)
        val normal = Fuentes.variable(context, e.fuente, peso, 100f)
        if (k < 1.01f) return Reloj(normal, s, 1f)
        reloj.typeface = normal
        reloj.textSize = s
        val ancho0 = reloj.measureText(texto)
        val minimo = f.anchoMin
        if (minimo == null || ancho0 <= 0f) {
            val p = (peso / Math.pow(k.toDouble(), 0.5)).toInt()
            return Reloj(Fuentes.variable(context, e.fuente, p, 100f), s, k)
        }
        // Ancho que tendría a tamaño s·k con el wdth normal y con el más estrecho; entre medias, casi lineal.
        val grande = s * k
        val pesoGrande = (peso / Math.pow(k.toDouble(), 0.6)).toInt()
        reloj.textSize = grande
        reloj.typeface = Fuentes.variable(context, e.fuente, pesoGrande, minimo)
        val aMin = reloj.measureText(texto)
        reloj.typeface = Fuentes.variable(context, e.fuente, pesoGrande, 100f)
        val a100 = reloj.measureText(texto)
        val w = when {
            aMin >= ancho0 -> minimo
            a100 <= ancho0 -> 100f
            else -> minimo + (100f - minimo) * (ancho0 - aMin) / (a100 - aMin)
        }
        val tipo = Fuentes.variable(context, e.fuente, pesoGrande, w)
        reloj.typeface = tipo
        val a = reloj.measureText(texto)
        // Si ni con lo más estrecho cabe, se dibuja más pequeño y lo que falta de alto se estira.
        val tam = if (a > ancho0) grande * ancho0 / a else grande
        return Reloj(tipo, tam, grande / tam)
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
