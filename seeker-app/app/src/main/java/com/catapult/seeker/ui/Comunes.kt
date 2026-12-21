package com.catapult.seeker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.catapult.seeker.buscar.Revisor
import com.catapult.seeker.datos.Punto

/** «hace 5 min», «hace 3 h», «hace 2 días». */
fun haceCuanto(ms: Long): String {
    if (ms <= 0) return "sin revisar"
    val s = (System.currentTimeMillis() - ms) / 1000
    return when {
        s < 60 -> "ahora mismo"
        s < 3600 -> "hace ${s / 60} min"
        s < 86_400 -> "hace ${s / 3600} h"
        else -> "hace ${s / 86_400} día${if (s / 86_400 > 1) "s" else ""}"
    }
}

/** Etiqueta de color con la valoración del precio. */
@Composable
fun EtiquetaMomento(m: Revisor.Momento) {
    val color = when (m) {
        Revisor.Momento.MINIMO -> Baja
        Revisor.Momento.BUENO -> Color(0xFF86EFAC)
        Revisor.Momento.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
        Revisor.Momento.CARO -> Sube
    }
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(m.texto, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun Hueco(ancho: Int = 8) = Spacer(Modifier.width(ancho.dp))

/**
 * Gráfica del historial de precios. Con [detalle] pinta el área bajo la línea, la línea del precio
 * objetivo y el punto mínimo.
 */
@Composable
fun Grafica(puntos: List<Punto>, modifier: Modifier, detalle: Boolean = false, objetivo: Double? = null) {
    val linea = MaterialTheme.colorScheme.primary
    val guia = MaterialTheme.colorScheme.secondary
    Canvas(modifier) {
        if (puntos.size < 2) return@Canvas
        val precios = puntos.map { it.precio }
        var min = precios.min()
        var max = precios.max()
        if (objetivo != null && detalle) { min = minOf(min, objetivo); max = maxOf(max, objetivo) }
        if (max - min < 0.01) { max += 1; min -= 1 }
        val margen = if (detalle) 8.dp.toPx() else 2.dp.toPx()
        val alto = size.height - margen * 2
        val t0 = puntos.first().fecha.toDouble()
        val t1 = puntos.last().fecha.toDouble().coerceAtLeast(t0 + 1)
        fun x(p: Punto) = ((p.fecha - t0) / (t1 - t0) * size.width).toFloat()
        fun y(v: Double) = (margen + (1 - (v - min) / (max - min)) * alto).toFloat()
        // Escalones: el precio se mantiene hasta la siguiente revisión.
        val camino = Path().apply {
            moveTo(x(puntos[0]), y(puntos[0].precio))
            for (i in 1 until puntos.size) {
                lineTo(x(puntos[i]), y(puntos[i - 1].precio))
                lineTo(x(puntos[i]), y(puntos[i].precio))
            }
        }
        if (detalle) {
            val area = Path().apply {
                addPath(camino)
                lineTo(x(puntos.last()), size.height)
                lineTo(x(puntos.first()), size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(linea.copy(alpha = 0.30f), Color.Transparent)))
            if (objetivo != null) {
                val yo = y(objetivo)
                var xi = 0f
                while (xi < size.width) {
                    drawLine(guia, Offset(xi, yo), Offset(minOf(xi + 10f, size.width), yo), strokeWidth = 2f)
                    xi += 20f
                }
            }
        }
        drawPath(camino, linea, style = Stroke(width = if (detalle) 3.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round))
        if (detalle) {
            val minimo = puntos.minBy { it.precio }
            drawCircle(Baja, 5.dp.toPx(), Offset(x(minimo), y(minimo.precio)))
            drawCircle(linea, 5.dp.toPx(), Offset(x(puntos.last()), y(puntos.last().precio)))
        }
    }
}
