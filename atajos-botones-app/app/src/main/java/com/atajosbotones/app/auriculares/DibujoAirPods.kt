package com.atajosbotones.app.auriculares

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.atajosbotones.app.tema.Paleta
import com.atajosbotones.app.tema.conAlfa
import kotlin.math.min

/**
 * Dibuja el widget de baterías al estilo del de iOS: tarjeta redondeada con tres anillos (auricular
 * izquierdo, derecho y estuche), el icono dentro de cada anillo y el porcentaje debajo.
 * Se usa en el widget, en la notificación del estuche y en la vista previa de la app.
 */
object DibujoAirPods {
    private const val ROJO = 0xFFFF453A.toInt()
    private const val VERDE_CARGA = 0xFF30D158.toInt()

    /** [antiguo] = datos de hace rato y sin conexión: se pintan algo apagados. */
    fun dibujar(ancho: Int, alto: Int, estado: EstadoAirPods?, paleta: Paleta, antiguo: Boolean = false): Bitmap {
        val w = ancho.coerceAtLeast(60)
        val h = alto.coerceAtLeast(40)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Fondo.
        val radio = min(w, h) * 0.16f
        p.color = conAlfa(paleta.fondo, paleta.opacidad / 100f)
        c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radio, radio, p)

        val elementos = listOf(
            Triple(estado?.izquierdo, estado?.cargaIzquierdo == true, Icono.IZQUIERDO),
            Triple(estado?.derecho, estado?.cargaDerecho == true, Icono.DERECHO),
            Triple(estado?.estuche, estado?.cargaEstuche == true, Icono.ESTUCHE),
        )
        val columna = w / 3f
        val diametro = min(columna * 0.70f, h * 0.56f)
        val grosor = diametro * 0.085f
        val cy = h * 0.42f
        val alfa = if (antiguo) 0.55f else 1f

        elementos.forEachIndexed { i, (nivel, cargando, icono) ->
            val cx = columna * (i + 0.5f)
            val r = diametro / 2f - grosor / 2f
            val ovalo = RectF(cx - r, cy - r, cx + r, cy + r)

            // Pista del anillo.
            p.style = Paint.Style.STROKE
            p.strokeWidth = grosor
            p.strokeCap = Paint.Cap.ROUND
            p.color = conAlfa(paleta.texto, 0.18f * alfa)
            c.drawOval(ovalo, p)

            // Progreso.
            if (nivel != null && nivel > 0) {
                val color = when {
                    cargando -> VERDE_CARGA
                    nivel <= 20 -> ROJO
                    else -> paleta.acento
                }
                p.color = conAlfa(color, alfa)
                c.drawArc(ovalo, -90f, 360f * nivel / 100f, false, p)
            }

            // Icono.
            p.style = Paint.Style.FILL
            p.color = conAlfa(paleta.texto, 0.92f * alfa)
            dibujarIcono(c, p, icono, cx, cy, diametro * 0.46f, paleta)

            // Porcentaje (con rayo si carga).
            val tamTexto = diametro * 0.27f
            p.textSize = tamTexto
            p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            p.textAlign = Paint.Align.CENTER
            p.color = conAlfa(paleta.texto, alfa)
            val texto = nivel?.let { "$it %" } ?: "—"
            val ty = cy + diametro / 2f + tamTexto * 1.25f
            if (cargando && nivel != null) {
                val anchoTexto = p.measureText(texto)
                c.drawText(texto, cx + tamTexto * 0.32f, ty, p)
                p.color = conAlfa(VERDE_CARGA, alfa)
                rayo(c, p, cx - anchoTexto / 2f - tamTexto * 0.12f, ty - tamTexto * 0.38f, tamTexto * 0.78f)
            } else {
                c.drawText(texto, cx, ty, p)
            }
        }
        return bmp
    }

    private enum class Icono { IZQUIERDO, DERECHO, ESTUCHE }

    private fun dibujarIcono(c: Canvas, p: Paint, icono: Icono, cx: Float, cy: Float, s: Float, paleta: Paleta) {
        when (icono) {
            Icono.ESTUCHE -> {
                val ancho = s * 0.92f
                val alto = s * 0.70f
                val rect = RectF(cx - ancho / 2, cy - alto / 2, cx + ancho / 2, cy + alto / 2)
                c.drawRoundRect(rect, alto * 0.34f, alto * 0.34f, p)
                // Raya de la tapa y el piloto.
                val fondo = ColorUtils.setAlphaComponent(paleta.fondo, 255)
                val guardado = p.color
                p.color = fondo
                c.drawRect(rect.left, rect.top + alto * 0.30f, rect.right, rect.top + alto * 0.30f + s * 0.035f, p)
                c.drawCircle(cx, rect.top + alto * 0.58f, s * 0.045f, p)
                p.color = guardado
            }
            Icono.IZQUIERDO, Icono.DERECHO -> {
                // Cabeza redonda y tallo; el derecho es el espejo del izquierdo.
                val signo = if (icono == Icono.IZQUIERDO) 1f else -1f
                c.save()
                c.scale(signo, 1f, cx, cy)
                c.drawCircle(cx - s * 0.10f, cy - s * 0.20f, s * 0.24f, p)
                val tallo = RectF(cx + s * 0.00f, cy - s * 0.20f, cx + s * 0.16f, cy + s * 0.44f)
                c.drawRoundRect(tallo, s * 0.08f, s * 0.08f, p)
                c.restore()
                // Letra I / D pequeña abajo.
                val letra = if (icono == Icono.IZQUIERDO) "I" else "D"
                val guardado = p.color
                p.textSize = s * 0.30f
                p.textAlign = Paint.Align.CENTER
                p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                p.color = conAlfa(paleta.texto, 0.55f)
                c.drawText(letra, cx - signo * s * 0.30f, cy + s * 0.50f, p)
                p.color = guardado
            }
        }
    }

    private fun rayo(c: Canvas, p: Paint, x: Float, y: Float, alto: Float) {
        val a = alto
        val camino = Path().apply {
            moveTo(x + a * 0.15f, y - a * 0.5f)
            lineTo(x - a * 0.25f, y + a * 0.08f)
            lineTo(x + a * 0.02f, y + a * 0.08f)
            lineTo(x - a * 0.12f, y + a * 0.5f)
            lineTo(x + a * 0.28f, y - a * 0.1f)
            lineTo(x + a * 0.01f, y - a * 0.1f)
            close()
        }
        p.style = Paint.Style.FILL
        c.drawPath(camino, p)
    }
}
