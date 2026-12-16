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

    private fun letra(grosor: Int): Typeface = when (grosor) {
        0 -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
        1 -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        2 -> Typeface.create("sans-serif", Typeface.NORMAL)
        else -> Typeface.create("sans-serif-black", Typeface.NORMAL)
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
        reloj.typeface = letra(estilo.grosor)
        reloj.textSize = width * estilo.tamano
        reloj.color = estilo.color
        val centro = height * estilo.altura
        // Las cifras no tienen parte de abajo: se centra la altura de una cifra, no la de toda la línea.
        val altoNormal = -reloj.fontMetrics.ascent * 0.72f
        val estirar = estilo.estirar.coerceIn(1f, 4f)
        val alto = altoNormal * estirar
        val base = centro + alto / 2f
        // Alargado: se escala solo en vertical alrededor del centro del reloj.
        canvas.save()
        canvas.scale(1f, estirar, width / 2f, centro)
        canvas.drawText(hora.format(ahora), width / 2f, centro + altoNormal / 2f, reloj)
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
