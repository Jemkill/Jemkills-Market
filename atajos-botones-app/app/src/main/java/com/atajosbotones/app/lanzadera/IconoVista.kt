package com.atajosbotones.app.lanzadera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.view.View

/**
 * Un icono con su nombre debajo, pintado directamente (una sola vista, sin ImageView ni TextView
 * dentro): es lo más barato para el cajón y la pantalla de inicio.
 */
class IconoVista(c: Context) : View(c) {

    var elemento: Elemento? = null
    var bitmap: Bitmap? = null
        set(v) {
            field = v
            invalidate()
        }
    var etiqueta: String = ""
        set(v) {
            if (field != v) {
                field = v
                cortada = null
                contentDescription = v
                invalidate()
            }
        }
    var conEtiqueta = true
        set(v) {
            field = v
            requestLayout()
        }
    var tamIcono = c.dp(52)
        set(v) {
            if (field != v) {
                field = v
                requestLayout()
            }
        }
    private val hueco = c.dp(6)
    private val relleno = c.dp(4)

    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val letra = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = c.dpf(12.5f)
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    private var cortada: CharSequence? = null
    private val rect = RectF()

    /** Globo de notificaciones (ver [Insignias]). */
    var conGlobo = true
    private val globo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF57C00.toInt() }
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val cifra = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    fun colorTexto(color: Int, sombra: Boolean) {
        letra.color = color
        if (sombra) letra.setShadowLayer(context.dpf(2f), 0f, context.dpf(0.5f), 0x8A000000.toInt()) else letra.clearShadowLayer()
        invalidate()
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        val texto = if (conEtiqueta) hueco + (letra.fontMetricsInt.let { it.bottom - it.top }) else 0
        setMeasuredDimension(w, relleno * 2 + tamIcono + texto)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        cortada = null
    }

    override fun onDraw(canvas: Canvas) {
        val x = (width - tamIcono) / 2f
        val y = if (conEtiqueta) relleno.toFloat() else (height - tamIcono) / 2f
        bitmap?.let {
            rect.set(x, y, x + tamIcono, y + tamIcono)
            canvas.drawBitmap(it, null, rect, pincel)
        }
        if (conEtiqueta && etiqueta.isNotEmpty()) {
            val t = cortada ?: TextUtils.ellipsize(etiqueta, letra, (width - relleno * 2).toFloat(), TextUtils.TruncateAt.END)
                .also { cortada = it }
            canvas.drawText(t, 0, t.length, width / 2f, y + tamIcono + hueco - letra.fontMetrics.top, letra)
        }
        val n = if (conGlobo && bitmap != null) Insignias.de(context, elemento) else 0
        if (n > 0) {
            val texto = if (n > 99) "99+" else n.toString()
            val r = tamIcono * 0.2f
            cifra.textSize = r * (if (texto.length > 2) 0.9f else 1.15f)
            val ancho = maxOf(r * 2, cifra.measureText(texto) + r)
            val cx = x + tamIcono - r * 0.55f
            val cy = y + r * 0.55f
            rect.set(cx - ancho / 2, cy - r, cx + ancho / 2, cy + r)
            borde.strokeWidth = r * 0.22f
            canvas.drawRoundRect(rect, r, r, globo)
            canvas.drawRoundRect(rect, r, r, borde)
            canvas.drawText(texto, cx, cy - (cifra.ascent() + cifra.descent()) / 2, cifra)
        }
    }

    // Como en un Pixel: al pulsar el icono se encoge un poco.
    override fun setPressed(pressed: Boolean) {
        if (pressed != isPressed) {
            animate().scaleX(if (pressed) 0.9f else 1f).scaleY(if (pressed) 0.9f else 1f).setDuration(110).start()
        }
        super.setPressed(pressed)
    }

    /** Pone el icono de [e] (al momento si ya está dibujado; si no, en cuanto lo esté). */
    fun mostrar(e: Elemento, nombre: String) {
        elemento = e
        etiqueta = nombre
        bitmap = Iconos.pedir(e) { b -> if (elemento?.clave == e.clave) bitmap = b }
    }
}
