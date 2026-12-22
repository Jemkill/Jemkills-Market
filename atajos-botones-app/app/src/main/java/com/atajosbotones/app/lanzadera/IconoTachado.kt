package com.atajosbotones.app.lanzadera

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable

/**
 * El icono de un mosaico apagado, tachado como en Material (wifi_off, bluetooth_disabled…): una raya en diagonal
 * con un hueco transparente a cada lado, para que se lea sobre cualquier fondo. Coge el tinte que le ponga el
 * ImageView igual que el icono normal.
 */
class IconoTachado(private val base: Drawable) : Drawable() {
    private val raya = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; color = 0xFFFFFFFF.toInt() }
    private val hueco = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val capa = canvas.saveLayer(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), null)
        base.bounds = b
        base.draw(canvas)
        val lado = minOf(b.width(), b.height()).toFloat()
        val grosor = lado * 0.09f
        val m = lado * 0.12f
        val x0 = b.left + m
        val y0 = b.top + m
        val x1 = b.right - m
        val y1 = b.bottom - m
        // El hueco va un poco desplazado hacia abajo, como en los iconos de Material.
        val d = grosor * 1.1f
        hueco.strokeWidth = grosor * 1.4f
        canvas.drawLine(x0 - d * 0.7f, y0 + d * 0.7f, x1 - d * 0.7f, y1 + d * 0.7f, hueco)
        raya.strokeWidth = grosor
        canvas.drawLine(x0, y0, x1, y1, raya)
        canvas.restoreToCount(capa)
    }

    override fun setAlpha(alpha: Int) {
        base.alpha = alpha
        raya.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        base.colorFilter = colorFilter
        raya.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun getIntrinsicWidth() = base.intrinsicWidth
    override fun getIntrinsicHeight() = base.intrinsicHeight
}
