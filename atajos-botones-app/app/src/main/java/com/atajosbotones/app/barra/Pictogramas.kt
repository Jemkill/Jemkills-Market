package com.atajosbotones.app.barra

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Dibuja los pictogramas de la barra con código (sin imágenes), así se ven nítidos a cualquier
 * tamaño y en cualquier color. Las formas se definen en coordenadas de -1 a 1 (y hacia abajo) y se
 * escalan al hueco de cada botón.
 */
object Pictogramas {

    /** Dibuja la barra entera: fondo, cada botón y, si hay uno pulsado, su resalte. */
    fun dibujarBarra(c: Canvas, ancho: Float, alto: Float, a: AjustesBarra, pulsado: Int = -1, giroAtras: Float = 0f) {
        c.drawColor(a.fondoFinal, android.graphics.PorterDuff.Mode.SRC)
        huecos(ancho, alto, a).forEachIndexed { i, r -> dibujarBoton(c, r, a, i, i == pulsado, giroAtras) }
    }

    /**
     * Un botón en su hueco `r` (también se usa para las ventanas sueltas de cada botón). [giroAtras] gira
     * el pictograma de Atrás (en grados; -90 = hacia abajo, como con el teclado abierto en Android).
     */
    fun dibujarBoton(c: Canvas, r: RectF, a: AjustesBarra, i: Int, pulsado: Boolean, giroAtras: Float = 0f) {
        val boton = a.botones.getOrNull(i) ?: return
        val alto = r.height()
        if (pulsado) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = conAlfa(a.colorIcono, 0x30) }
            c.drawCircle(r.centerX(), r.centerY(), minOf(r.width(), alto) * 0.42f, p)
        }
        val lado = alto * a.tamano.coerceIn(30, 100) / 100f
        val girar = boton.accion == AccionBarra.ATRAS && giroAtras != 0f
        if (girar) {
            c.save()
            c.rotate(giroAtras, r.centerX(), r.centerY())
        }
        dibujar(c, boton.juego ?: a.juego, boton.accion, r.centerX(), r.centerY(), lado, a.colorIcono, a.colorFondo)
        if (girar) c.restore()
    }

    /** Zona táctil de cada botón. */
    fun huecos(ancho: Float, alto: Float, a: AjustesBarra): List<RectF> {
        val n = a.botones.size.coerceAtLeast(1)
        // Encima de los botones del sistema, si se sabe dónde están y hay tantos como en la nuestra.
        val c = a.centrosSistema
        if (a.alinearSistema && c.size == a.botones.size && c.size >= 2) {
            val xs = c.sorted().map { it * ancho }
            val paso = (1 until xs.size).minOf { xs[it] - xs[it - 1] }.coerceAtLeast(alto * 0.8f)
            return xs.map { RectF(it - paso / 2f, 0f, it + paso / 2f, alto) }
        }
        // «Juntos»: como la barra de Android, los botones ocupan el centro y dejan márgenes.
        val parte = a.separacion.coerceIn(20, 100) / 100f
        val usado = if (a.juntos) minOf(ancho, ancho * parte + (n - 3).coerceAtLeast(0) * ancho * 0.1f) else ancho
        val x0 = (ancho - usado) / 2f
        val w = usado / n
        return List(a.botones.size) { i -> RectF(x0 + i * w, 0f, x0 + (i + 1) * w, alto) }
    }

    /** Muestra para la pantalla de ajustes. */
    fun muestra(ancho: Int, alto: Int, a: AjustesBarra): Bitmap {
        val bmp = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        dibujarBarra(Canvas(bmp), ancho.toFloat(), alto.toFloat(), a)
        return bmp
    }

    /** Un solo pictograma sobre fondo transparente (lista de botones). */
    fun icono(lado: Int, juego: Juego, accion: AccionBarra, color: Int, fondo: Int): Bitmap {
        val bmp = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        dibujar(Canvas(bmp), juego, accion, lado / 2f, lado / 2f, lado * 0.8f, color, fondo)
        return bmp
    }

    // ------------------------------------------------------------------------------------------

    fun dibujar(c: Canvas, juego: Juego, accion: AccionBarra, cx: Float, cy: Float, lado: Float, color: Int, fondo: Int) {
        if (accion == AccionBarra.VACIO) return
        val s = lado / 2f
        when (juego) {
            Juego.PIXEL -> pixel(c, accion, cx, cy, s, color)
            Juego.BURBUJA -> {
                c.drawCircle(cx, cy, s, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
                // El dibujo va «recortado» en la burbuja, con el color del fondo (opaco para que se vea).
                val dentro = if (Color.alpha(fondo) < 0x80 || contraste(fondo, color) < 1.6) contrario(color) else fondo or 0xFF000000.toInt()
                formas(c, accion, cx, cy, s * 0.55f, dentro, Estilo.RELLENO)
            }
            Juego.PUNTOS -> puntos(c, accion, cx, cy, s, color)
            Juego.CLASICO -> formas(c, accion, cx, cy, s, color, Estilo.CLASICO)
            Juego.RELLENO -> formas(c, accion, cx, cy, s, color, Estilo.RELLENO)
            Juego.FINO -> formas(c, accion, cx, cy, s, color, Estilo.FINO)
        }
    }

    private enum class Estilo { CLASICO, RELLENO, FINO }

    /** Traduce coordenadas de -1..1 a píxeles. */
    private class Lienzo(val cx: Float, val cy: Float, val s: Float) {
        fun x(v: Float) = cx + v * s
        fun y(v: Float) = cy + v * s
        fun r(v: Float) = v * s
        fun rect(l: Float, t: Float, r: Float, b: Float) = RectF(x(l), y(t), x(r), y(b))
    }

    private fun pincel(color: Int, s: Float, estilo: Estilo, relleno: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = s * if (estilo == Estilo.FINO) 0.09f else 0.14f
        style = if (relleno) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
    }

    private fun formas(c: Canvas, accion: AccionBarra, cx: Float, cy: Float, s: Float, color: Int, estilo: Estilo) {
        val l = Lienzo(cx, cy, s)
        val llena = estilo == Estilo.RELLENO
        val p = pincel(color, s, estilo, llena)
        val linea = pincel(color, s, estilo, false)
        val fino = estilo == Estilo.FINO
        when (accion) {
            AccionBarra.ATRAS -> if (fino) {
                c.drawPath(Path().apply { moveTo(l.x(0.3f), l.y(-0.75f)); lineTo(l.x(-0.4f), l.y(0f)); lineTo(l.x(0.3f), l.y(0.75f)) }, linea)
            } else {
                c.drawPath(Path().apply {
                    moveTo(l.x(-0.7f), l.y(0f)); lineTo(l.x(0.55f), l.y(-0.72f)); lineTo(l.x(0.55f), l.y(0.72f)); close()
                }, p)
            }
            AccionBarra.INICIO -> if (fino) {
                c.drawPath(Path().apply {
                    moveTo(l.x(-0.8f), l.y(-0.05f)); lineTo(l.x(0f), l.y(-0.75f)); lineTo(l.x(0.8f), l.y(-0.05f))
                    moveTo(l.x(-0.55f), l.y(-0.25f)); lineTo(l.x(-0.55f), l.y(0.72f)); lineTo(l.x(0.55f), l.y(0.72f)); lineTo(l.x(0.55f), l.y(-0.25f))
                }, linea)
            } else {
                c.drawCircle(cx, cy, l.r(0.68f), p)
            }
            AccionBarra.RECIENTES -> if (fino) {
                for (x in listOf(-0.5f, 0f, 0.5f)) c.drawLine(l.x(x), l.y(-0.6f), l.x(x), l.y(0.6f), linea)
            } else {
                c.drawRoundRect(l.rect(-0.6f, -0.6f, 0.6f, 0.6f), l.r(0.14f), l.r(0.14f), p)
            }
            AccionBarra.NOTIFICACIONES -> {
                c.drawPath(Path().apply {
                    moveTo(l.x(-0.5f), l.y(0.42f)); lineTo(l.x(-0.5f), l.y(-0.05f))
                    cubicTo(l.x(-0.5f), l.y(-0.8f), l.x(0.5f), l.y(-0.8f), l.x(0.5f), l.y(-0.05f))
                    lineTo(l.x(0.5f), l.y(0.42f)); lineTo(l.x(0.68f), l.y(0.48f)); lineTo(l.x(-0.68f), l.y(0.48f)); close()
                }, p)
                c.drawCircle(cx, l.y(0.72f), l.r(0.12f), Paint(p).apply { style = Paint.Style.FILL })
            }
            AccionBarra.AJUSTES_RAPIDOS -> {
                c.drawRoundRect(l.rect(-0.8f, -0.62f, 0.8f, -0.1f), l.r(0.26f), l.r(0.26f), linea)
                c.drawRoundRect(l.rect(-0.8f, 0.1f, 0.8f, 0.62f), l.r(0.26f), l.r(0.26f), if (llena) p else linea)
                val bola = Paint(p).apply { style = Paint.Style.FILL }
                c.drawCircle(l.x(0.54f), l.y(-0.36f), l.r(0.16f), bola)
                c.drawCircle(l.x(-0.54f), l.y(0.36f), l.r(0.16f), if (llena) Paint(bola).apply { this.color = contrario(color) } else bola)
            }
            AccionBarra.CAPTURA -> {
                val e = 0.75f
                val k = 0.32f
                c.drawPath(Path().apply {
                    moveTo(l.x(-e), l.y(-e + k)); lineTo(l.x(-e), l.y(-e)); lineTo(l.x(-e + k), l.y(-e))
                    moveTo(l.x(e - k), l.y(-e)); lineTo(l.x(e), l.y(-e)); lineTo(l.x(e), l.y(-e + k))
                    moveTo(l.x(e), l.y(e - k)); lineTo(l.x(e), l.y(e)); lineTo(l.x(e - k), l.y(e))
                    moveTo(l.x(-e + k), l.y(e)); lineTo(l.x(-e), l.y(e)); lineTo(l.x(-e), l.y(e - k))
                }, linea)
                if (!fino) c.drawCircle(cx, cy, l.r(0.18f), Paint(p).apply { style = if (llena) Paint.Style.FILL else Paint.Style.STROKE })
            }
            AccionBarra.BLOQUEAR -> {
                c.drawArc(l.rect(-0.36f, -0.78f, 0.36f, 0.0f), 180f, 180f, false, linea)
                c.drawLine(l.x(-0.36f), l.y(-0.38f), l.x(-0.36f), l.y(-0.05f), linea)
                c.drawLine(l.x(0.36f), l.y(-0.38f), l.x(0.36f), l.y(-0.05f), linea)
                c.drawRoundRect(l.rect(-0.6f, -0.05f, 0.6f, 0.78f), l.r(0.12f), l.r(0.12f), p)
            }
            AccionBarra.BUSCADOR -> {
                c.drawCircle(l.x(-0.15f), l.y(-0.15f), l.r(0.47f), linea)
                c.drawLine(l.x(0.2f), l.y(0.2f), l.x(0.72f), l.y(0.72f), linea)
            }
            AccionBarra.VACIO -> Unit
        }
    }

    /** Estilo minimalista: puntos y anillos. */
    private fun puntos(c: Canvas, accion: AccionBarra, cx: Float, cy: Float, s: Float, color: Int) {
        val lleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val anillo = Paint(lleno).apply { style = Paint.Style.STROKE; strokeWidth = s * 0.1f }
        when (accion) {
            AccionBarra.ATRAS -> {
                c.drawCircle(cx - s * 0.28f, cy, s * 0.2f, lleno)
                c.drawCircle(cx + s * 0.28f, cy, s * 0.11f, lleno)
            }
            AccionBarra.INICIO -> c.drawCircle(cx, cy, s * 0.55f, anillo)
            AccionBarra.RECIENTES -> {
                c.drawCircle(cx - s * 0.28f, cy, s * 0.11f, lleno)
                c.drawCircle(cx + s * 0.28f, cy, s * 0.2f, lleno)
            }
            else -> formas(c, accion, cx, cy, s * 0.7f, color, Estilo.FINO)
        }
    }

    /** Pixel art de 7×7. */
    private val MAPAS = mapOf(
        AccionBarra.ATRAS to listOf("...X...", "..XX...", ".XXXXXX", "XXXXXXX", ".XXXXXX", "..XX...", "...X..."),
        AccionBarra.INICIO to listOf("...X...", "..XXX..", ".XXXXX.", "XXXXXXX", ".XX.XX.", ".XX.XX.", ".XX.XX."),
        AccionBarra.RECIENTES to listOf("XXXXXXX", "X.....X", "X.....X", "X.....X", "X.....X", "X.....X", "XXXXXXX"),
        AccionBarra.NOTIFICACIONES to listOf("...X...", "..XXX..", ".XXXXX.", ".XXXXX.", ".XXXXX.", "XXXXXXX", "...X..."),
        AccionBarra.AJUSTES_RAPIDOS to listOf("XXXXXXX", "X...XXX", "XXXXXXX", ".......", "XXXXXXX", "XXX...X", "XXXXXXX"),
        AccionBarra.CAPTURA to listOf("XX...XX", "X.....X", ".......", "...X...", ".......", "X.....X", "XX...XX"),
        AccionBarra.BLOQUEAR to listOf("..XXX..", ".X...X.", ".X...X.", "XXXXXXX", "XXX.XXX", "XXX.XXX", "XXXXXXX"),
        AccionBarra.BUSCADOR to listOf(".XXX...", "X...X..", "X...X..", "X...X..", ".XXXX..", ".....X.", "......X"),
    )

    private fun pixel(c: Canvas, accion: AccionBarra, cx: Float, cy: Float, s: Float, color: Int) {
        val mapa = MAPAS[accion] ?: return
        val p = Paint().apply { this.color = color }
        val celda = (s * 2f / 7f)
        val x0 = cx - celda * 3.5f
        val y0 = cy - celda * 3.5f
        mapa.forEachIndexed { f, fila ->
            fila.forEachIndexed { k, ch ->
                if (ch == 'X') c.drawRect(x0 + k * celda, y0 + f * celda, x0 + (k + 1) * celda + 0.5f, y0 + (f + 1) * celda + 0.5f, p)
            }
        }
    }

    // ------------------------------------------------------------------------------------------

    private fun conAlfa(color: Int, alfa: Int) = (color and 0x00FFFFFF) or (alfa shl 24)

    private fun luminancia(c: Int): Double {
        fun canal(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * canal(Color.red(c)) + 0.7152 * canal(Color.green(c)) + 0.0722 * canal(Color.blue(c))
    }

    private fun contraste(a: Int, b: Int): Double {
        val la = luminancia(a)
        val lb = luminancia(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Negro o blanco, el que más se distinga del color dado. */
    fun contrario(color: Int): Int = if (luminancia(color) > 0.4) Color.BLACK else Color.WHITE
}
