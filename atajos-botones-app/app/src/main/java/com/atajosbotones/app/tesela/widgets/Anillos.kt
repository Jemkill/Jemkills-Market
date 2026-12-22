package com.atajosbotones.app.tesela.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Build
import com.atajosbotones.app.tesela.datos.Paleta
import com.atajosbotones.app.tesela.datos.c
import com.atajosbotones.app.tesela.datos.conAlfa
import kotlin.math.cos
import kotlin.math.sin

/** Los tres anillos concéntricos de los widgets de actividad: calorías, ejercicio y pasos. */
object Anillos {
    private const val LADO = 320

    /** Color de principio y de final de cada anillo. */
    class Colores(val inicio: Int, val fin: Int)

    fun colores(contexto: Context, paleta: Paleta): List<Colores> {
        if (paleta.dinamico != 0 && Build.VERSION.SDK_INT >= 31) {
            fun col(id: Int) = contexto.getColor(id)
            // Los tonos se eligen según el fondo ya resuelto, para que se lean en claro y en oscuro.
            val claro = Color.luminance(paleta.fondo) > 0.5f
            return if (claro) listOf(
                Colores(col(android.R.color.system_accent1_700), col(android.R.color.system_accent1_500)),
                Colores(col(android.R.color.system_accent3_700), col(android.R.color.system_accent3_500)),
                Colores(col(android.R.color.system_accent2_700), col(android.R.color.system_accent2_500)),
            ) else listOf(
                Colores(col(android.R.color.system_accent1_400), col(android.R.color.system_accent1_200)),
                Colores(col(android.R.color.system_accent3_400), col(android.R.color.system_accent3_200)),
                Colores(col(android.R.color.system_accent2_400), col(android.R.color.system_accent2_200)),
            )
        }
        return listOf(
            Colores(c(0xFFE0103F), c(0xFFFF3D85)),
            Colores(c(0xFF5FD400), c(0xFFB8FF2E)),
            Colores(c(0xFF00B8D9), c(0xFF2BF5E3)),
        )
    }

    /** [partes]: cuánto llevas de cada objetivo (1 = cumplido; de más, el anillo da otra vuelta por encima). */
    fun dibujar(partes: List<Float>, colores: List<Colores>): Bitmap {
        val b = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(b)
        val grosor = LADO * 0.118f
        val hueco = LADO * 0.014f
        partes.forEachIndexed { i, parte ->
            anillo(lienzo, LADO / 2f - grosor / 2 - i * (grosor + hueco), grosor, parte.coerceIn(0f, 5f), colores[i])
        }
        return b
    }

    private fun anillo(lienzo: Canvas, radio: Float, grosor: Float, parte: Float, col: Colores) {
        val m = LADO / 2f
        val caja = RectF(m - radio, m - radio, m + radio, m + radio)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = grosor
            strokeCap = Paint.Cap.ROUND
        }
        p.color = conAlfa(col.inicio, 0.24f)
        lienzo.drawCircle(m, m, radio, p)
        if (parte <= 0.002f) return
        // El degradado se pinta con la transparencia del pincel: hay que quitarle la del carril.
        p.color = Color.BLACK

        val vuelta = if (parte <= 1f) parte else 1f
        val giro = if (parte <= 1f) 0f else (parte % 1f) * 360f
        // El degradado acaba en la punta; el trozo de antes del principio es del color inicial (el tope redondo).
        val fin = vuelta.coerceIn(0.01f, 0.9f)
        p.shader = SweepGradient(
            m, m,
            intArrayOf(col.inicio, col.fin, col.fin, col.inicio, col.inicio),
            floatArrayOf(0f, fin, 0.93f, 0.935f, 1f),
        ).takeIf { vuelta < 0.93f } ?: SweepGradient(m, m, intArrayOf(col.inicio, col.fin), null)
        p.shader?.setLocalMatrix(Matrix().apply { setRotate(-90f + giro, m, m) })
        lienzo.drawArc(caja, -90f + giro, 360f * vuelta, false, p)

        if (vuelta >= 0.93f) {
            // Casi cerrado o más: la punta se dibuja encima, con sombra, para que se vea dónde acaba.
            val ang = Math.toRadians((-90f + giro + 360f * vuelta).toDouble())
            val x = m + radio * cos(ang).toFloat()
            val y = m + radio * sin(ang).toFloat()
            val punta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.fin }
            if (parte >= 1f) punta.setShadowLayer(grosor * 0.3f, -sin(ang).toFloat() * grosor * 0.18f, cos(ang).toFloat() * grosor * 0.18f, 0x99000000.toInt())
            lienzo.drawCircle(x, y, grosor / 2, punta)
        }
    }
}
