package com.atajosbotones.app.reposo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.tesela.datos.CodigosTiempo
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dibuja los widgets y los estilos del reloj de Reposo, al estilo de StandBy de iOS: grandes, sobre negro y sin
 * tarjetas. Diseños propios (sin las fuentes ni los iconos de Apple).
 */
class PintorReposo(private val ctx: Context, private val a: AjustesReposo) {
    private fun k(c: ColorReposo) = a.col(c)
    private val acento = k(ColorReposo.TITULOS)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val base = Typeface.create("sans-serif", Typeface.NORMAL)
    private val fina = Typeface.create(base, 300, false)
    private val normal = Typeface.create(base, 400, false)
    private val media = Typeface.create(base, 600, false)
    private val gruesa = Typeface.create(base, 700, false)
    private val negra = Typeface.create(base, 900, false)

    private val gris = k(ColorReposo.SECUNDARIO)
    private val grisOscuro = k(ColorReposo.PISTA)
    private val esfera = k(ColorReposo.ESFERA)
    private val blanco = k(ColorReposo.TEXTO)

    /** Zonas que se pueden tocar (controles de la música), en coordenadas de pantalla. */
    val botones = mutableListOf<Pair<RectF, () -> Unit>>()

    private val es = Locale("es", "ES")
    private fun hora(ms: Long) = DateFormat.getTimeFormat(ctx).format(ms)
    private fun formatoHora() = if (DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm"
    fun textoHora(ms: Long = System.currentTimeMillis()) = DateFormat.format(formatoHora(), ms).toString()
    private fun may(t: String) = t.uppercase(es)

    // ------------------------------------------------------------------ texto

    private fun texto(
        c: Canvas, t: String, x: Float, y: Float, tam: Float, color: Int, tipo: Typeface,
        alinear: Paint.Align = Paint.Align.LEFT, ancho: Float = Float.MAX_VALUE,
    ) {
        tp.typeface = tipo
        tp.textSize = tam
        tp.color = color
        tp.textAlign = alinear
        val s = if (ancho < Float.MAX_VALUE) TextUtils.ellipsize(t, tp, ancho, TextUtils.TruncateAt.END).toString() else t
        c.drawText(s, x, y, tp)
    }

    /** Tamaño para que [t] quepa en [ancho] sin pasar de [maximo]. */
    private fun ajustar(t: String, tipo: Typeface, ancho: Float, maximo: Float): Float {
        tp.typeface = tipo
        tp.textSize = maximo
        val m = tp.measureText(t)
        return if (m > ancho) maximo * ancho / m else maximo
    }

    // ------------------------------------------------------------------ widgets

    fun widget(c: Canvas, w: WidgetReposo, r: RectF, d: DatosReposo, ahora: Long) {
        when (w) {
            WidgetReposo.RELOJ -> {
                val rad = min(r.width(), r.height()) * 0.46f
                esferaAnalogica(c, r.centerX(), r.centerY(), rad, ahora, numeros = true)
            }
            WidgetReposo.CALENDARIO -> calendario(c, r, ahora)
            WidgetReposo.FECHA -> fecha(c, r, d, ahora)
            WidgetReposo.AGENDA -> agenda(c, r, d, ahora)
            WidgetReposo.TIEMPO -> tiempo(c, r, d, ahora)
            WidgetReposo.MUSICA -> musica(c, r, d)
            WidgetReposo.BATERIA -> bateria(c, r, d, ahora)
            WidgetReposo.ALARMA -> alarma(c, r, d, ahora)
        }
    }

    /** Esfera de reloj con números o marcas y el segundero del color elegido. */
    fun esferaAnalogica(c: Canvas, cx: Float, cy: Float, rad: Float, ahora: Long, numeros: Boolean, zona: TimeZone? = null, segundero: Boolean = true) {
        val cal = Calendar.getInstance(zona ?: TimeZone.getDefault()).apply { timeInMillis = ahora }
        p.style = Paint.Style.FILL
        p.shader = null
        p.color = esfera
        c.drawCircle(cx, cy, rad, p)
        if (numeros) {
            for (n in 1..12) {
                val a = n / 12.0 * 2 * PI
                val x = cx + sin(a).toFloat() * rad * 0.78f
                val y = cy - cos(a).toFloat() * rad * 0.78f
                tp.typeface = media
                tp.textSize = rad * 0.2f
                val alto = tp.textSize * 0.36f
                texto(c, n.toString(), x, y + alto, rad * 0.2f, k(ColorReposo.NUMEROS), media, Paint.Align.CENTER)
            }
        } else {
            p.strokeCap = Paint.Cap.ROUND
            for (i in 0 until 60) {
                val a = i / 60.0 * 2 * PI
                val largo = if (i % 5 == 0) 0.12f else 0.05f
                p.color = if (i % 5 == 0) k(ColorReposo.NUMEROS) else k(ColorReposo.MARCAS_FINAS)
                p.strokeWidth = if (i % 5 == 0) rad * 0.025f else rad * 0.01f
                c.drawLine(
                    cx + sin(a).toFloat() * rad * (0.93f - largo), cy - cos(a).toFloat() * rad * (0.93f - largo),
                    cx + sin(a).toFloat() * rad * 0.93f, cy - cos(a).toFloat() * rad * 0.93f, p,
                )
            }
        }
        val seg = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f
        val min = cal.get(Calendar.MINUTE) + seg / 60f
        val h = cal.get(Calendar.HOUR) + min / 60f
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        aguja(c, cx, cy, h / 12f, rad * 0.5f, 0f, rad * 0.06f, k(ColorReposo.AGUJAS))
        aguja(c, cx, cy, min / 60f, rad * 0.8f, 0f, rad * 0.045f, k(ColorReposo.AGUJAS))
        if (segundero) aguja(c, cx, cy, seg / 60f, rad * 0.88f, rad * 0.16f, rad * 0.018f, k(ColorReposo.SEGUNDERO))
        p.style = Paint.Style.FILL
        p.color = if (segundero) k(ColorReposo.SEGUNDERO) else k(ColorReposo.AGUJAS)
        c.drawCircle(cx, cy, rad * 0.045f, p)
        p.color = esfera
        c.drawCircle(cx, cy, rad * 0.018f, p)
    }

    private fun aguja(c: Canvas, cx: Float, cy: Float, vuelta: Float, largo: Float, cola: Float, grosor: Float, color: Int) {
        val a = vuelta * 2 * PI
        p.color = color
        p.strokeWidth = grosor
        c.drawLine(
            cx - sin(a).toFloat() * cola, cy + cos(a).toFloat() * cola,
            cx + sin(a).toFloat() * largo, cy - cos(a).toFloat() * largo, p,
        )
    }

    private fun calendario(c: Canvas, r: RectF, ahora: Long) {
        val hoy = Calendar.getInstance().apply { timeInMillis = ahora }
        val u = min(r.height() / 100f, r.width() / 92f)
        val ancho = u * 92
        val x0 = r.centerX() - ancho / 2
        val y0 = r.centerY() - u * 46
        texto(c, may(DateFormat.format("MMMM", hoy).toString()), x0 + u * 3, y0 + u * 9, u * 9, acento, gruesa)
        val letras = listOf("L", "M", "X", "J", "V", "S", "D")
        val col = ancho / 7
        letras.forEachIndexed { i, l -> texto(c, l, x0 + col * (i + 0.5f), y0 + u * 22, u * 6.5f, gris, media, Paint.Align.CENTER) }
        val primero = (hoy.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val hueco = (primero.get(Calendar.DAY_OF_WEEK) + 5) % 7 // lunes = 0
        val dias = hoy.getActualMaximum(Calendar.DAY_OF_MONTH)
        val filas = (hueco + dias + 6) / 7
        val fila = min(u * 12.5f, (u * 70) / filas)
        for (dia in 1..dias) {
            val pos = hueco + dia - 1
            val x = x0 + col * (pos % 7 + 0.5f)
            val y = y0 + u * 36 + fila * (pos / 7)
            val esHoy = dia == hoy.get(Calendar.DAY_OF_MONTH)
            if (esHoy) {
                p.style = Paint.Style.FILL
                p.color = k(ColorReposo.HOY)
                c.drawCircle(x, y - u * 2.8f, min(col, fila) * 0.46f, p)
            }
            val finde = pos % 7 >= 5
            texto(c, dia.toString(), x, y, u * 7.5f, if (esHoy) k(ColorReposo.NUMERO_HOY) else if (finde) k(ColorReposo.FINDE) else blanco, gruesa, Paint.Align.CENTER)
        }
    }

    private fun fecha(c: Canvas, r: RectF, d: DatosReposo, ahora: Long) {
        val u = r.height() / 100f
        texto(c, may(DateFormat.format("EEEE", ahora).toString()), r.centerX(), r.top + u * 20, u * 10, acento, gruesa, Paint.Align.CENTER)
        val dia = DateFormat.format("d", ahora).toString()
        texto(c, dia, r.centerX(), r.top + u * 72, ajustar(dia, fina, r.width() * 0.8f, u * 56), k(ColorReposo.FECHA_GRANDE), fina, Paint.Align.CENTER)
        val siguiente = d.eventos.firstOrNull { !it.todoElDia && it.inicio > ahora && mismoDia(it.inicio, ahora) }
        val linea = siguiente?.let { "${hora(it.inicio)} · ${it.titulo}" } ?: "Sin más eventos hoy"
        texto(c, linea, r.centerX(), r.top + u * 90, u * 7, gris, normal, Paint.Align.CENTER, r.width() * 0.9f)
    }

    private fun mismoDia(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    private fun agenda(c: Canvas, r: RectF, d: DatosReposo, ahora: Long) {
        val u = r.height() / 100f
        val x = r.left + u * 6
        val ancho = r.width() - u * 12
        texto(c, may(DateFormat.format("EEEE d", ahora).toString()), x, r.top + u * 14, u * 8, acento, gruesa, ancho = ancho)
        if (d.eventos.isEmpty()) {
            texto(c, "Sin eventos", x, r.top + u * 34, u * 10, blanco, media)
            texto(c, "Hoy y mañana tienes la agenda libre", x, r.top + u * 46, u * 6.5f, gris, normal, ancho = ancho)
            return
        }
        var y = r.top + u * 24
        var ultimoDia = ahora
        for (e in d.eventos) {
            if (y > r.bottom - u * 16) break
            if (!mismoDia(e.inicio, ultimoDia) && !mismoDia(e.inicio, ahora) && !e.todoElDia) {
                ultimoDia = e.inicio
                texto(c, "MAÑANA", x, y + u * 7, u * 6, gris, gruesa)
                y += u * 10
            }
            p.style = Paint.Style.FILL
            p.color = e.color
            c.drawRoundRect(RectF(x, y, x + u * 1.6f, y + u * 17), u, u, p)
            texto(c, e.titulo, x + u * 5, y + u * 7.5f, u * 8, blanco, media, ancho = ancho - u * 5)
            val cuando = if (e.todoElDia) "Todo el día" else "${hora(e.inicio)} – ${hora(e.fin)}"
            texto(c, cuando, x + u * 5, y + u * 15.5f, u * 6.5f, gris, normal, ancho = ancho - u * 5)
            y += u * 23
        }
    }

    private fun tiempo(c: Canvas, r: RectF, d: DatosReposo, ahora: Long) {
        val u = r.height() / 100f
        val x = r.left + u * 6
        val ancho = r.width() - u * 12
        val t = d.tiempo
        if (t == null) {
            texto(c, "Tiempo", x, r.top + u * 30, u * 10, blanco, media)
            texto(c, "Elige tu ciudad en Widgets › Tiempo", x, r.top + u * 42, u * 6.5f, gris, normal, ancho = ancho)
            return
        }
        texto(c, d.lugar ?: "Mi ubicación", x, r.top + u * 12, u * 8, blanco, media, ancho = ancho * 0.6f)
        texto(c, t.temperaturaTexto, x - u, r.top + u * 46, u * 34, k(ColorReposo.TEMPERATURA), fina)
        icono(c, CodigosTiempo.icono(t.codigo, t.esDeDia), RectF(r.right - u * 30, r.top + u * 4, r.right - u * 6, r.top + u * 28))
        texto(c, CodigosTiempo.descripcion(t.codigo), x, r.top + u * 57, u * 7, blanco, media, ancho = ancho)
        t.minMaxTexto?.let { texto(c, it, x, r.top + u * 66, u * 6.5f, gris, normal, ancho = ancho) }
        val horas = t.horasDesde(ahora).take(5)
        if (horas.isEmpty()) return
        val col = ancho / horas.size
        horas.forEachIndexed { i, hh ->
            val cx = x + col * (i + 0.5f)
            texto(c, DateFormat.format("H", hh.instante).toString(), cx, r.top + u * 77, u * 5.5f, gris, media, Paint.Align.CENTER)
            icono(c, CodigosTiempo.icono(hh.codigo, hh.esDeDia), RectF(cx - u * 4.5f, r.top + u * 80, cx + u * 4.5f, r.top + u * 89))
            texto(c, hh.temperaturaTexto, cx, r.top + u * 97, u * 6f, blanco, media, Paint.Align.CENTER)
        }
    }

    private fun icono(c: Canvas, res: Int, r: RectF) {
        val dr = try {
            ContextCompat.getDrawable(ctx, res)
        } catch (_: Exception) {
            null
        } ?: return
        dr.setBounds(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
        dr.draw(c)
    }

    private fun musica(c: Canvas, r: RectF, d: DatosReposo) {
        val u = r.height() / 100f
        val x = r.left + u * 6
        val ancho = r.width() - u * 12
        val m = d.musica
        val lado = u * 40
        val portada = RectF(x, r.top + u * 6, x + lado, r.top + u * 6 + lado)
        dibujarPortada(c, m?.portada, portada, u * 5)
        if (m == null) {
            texto(c, "No suena nada", x, r.top + u * 62, u * 9, blanco, media, ancho = ancho)
            texto(c, "Pon música y aparecerá aquí", x, r.top + u * 72, u * 6.5f, gris, normal, ancho = ancho)
            return
        }
        texto(c, m.titulo, x, r.top + u * 62, u * 9, blanco, gruesa, ancho = ancho)
        texto(c, m.artista, x, r.top + u * 72, u * 7, gris, normal, ancho = ancho)
        // Anterior, reproducir o pausa, siguiente.
        val y = r.top + u * 88
        val paso = ancho / 3
        val tc = m.controlador.transportControls
        controles(c, x + paso * 0.5f, y, u * 5, 0)
        controles(c, x + paso * 1.5f, y, u * 6.5f, if (m.sonando) 1 else 2)
        controles(c, x + paso * 2.5f, y, u * 5, 3)
        val zona = { cx: Float -> RectF(cx - paso / 2, y - u * 10, cx + paso / 2, y + u * 10) }
        botones += zona(x + paso * 0.5f) to { tc.skipToPrevious() }
        botones += zona(x + paso * 1.5f) to { if (m.sonando) tc.pause() else tc.play() }
        botones += zona(x + paso * 2.5f) to { tc.skipToNext() }
    }

    private fun dibujarPortada(c: Canvas, bm: Bitmap?, r: RectF, radio: Float) {
        p.style = Paint.Style.FILL
        if (bm == null) {
            p.shader = null
            p.color = grisOscuro
            c.drawRoundRect(r, radio, radio, p)
            texto(c, "♪", r.centerX(), r.centerY() + r.height() * 0.15f, r.height() * 0.45f, gris, normal, Paint.Align.CENTER)
            return
        }
        val sh = BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val esc = max(r.width() / bm.width, r.height() / bm.height)
        sh.setLocalMatrix(Matrix().apply {
            setScale(esc, esc)
            postTranslate(r.centerX() - bm.width * esc / 2, r.centerY() - bm.height * esc / 2)
        })
        p.shader = sh
        c.drawRoundRect(r, radio, radio, p)
        p.shader = null
    }

    /** 0 anterior, 1 pausa, 2 reproducir, 3 siguiente. */
    private fun controles(c: Canvas, cx: Float, cy: Float, t: Float, cual: Int) {
        p.style = Paint.Style.FILL
        p.color = k(ColorReposo.CONTROLES)
        fun triangulo(x: Float, derecha: Boolean, tam: Float) {
            val path = Path()
            if (derecha) {
                path.moveTo(x - tam * 0.5f, cy - tam); path.lineTo(x + tam * 0.9f, cy); path.lineTo(x - tam * 0.5f, cy + tam)
            } else {
                path.moveTo(x + tam * 0.5f, cy - tam); path.lineTo(x - tam * 0.9f, cy); path.lineTo(x + tam * 0.5f, cy + tam)
            }
            path.close()
            c.drawPath(path, p)
        }
        when (cual) {
            0 -> { triangulo(cx - t * 0.7f, false, t * 0.75f); triangulo(cx + t * 0.5f, false, t * 0.75f) }
            3 -> { triangulo(cx - t * 0.5f, true, t * 0.75f); triangulo(cx + t * 0.7f, true, t * 0.75f) }
            1 -> {
                c.drawRoundRect(RectF(cx - t * 0.7f, cy - t, cx - t * 0.2f, cy + t), t * 0.15f, t * 0.15f, p)
                c.drawRoundRect(RectF(cx + t * 0.2f, cy - t, cx + t * 0.7f, cy + t), t * 0.15f, t * 0.15f, p)
            }
            else -> triangulo(cx + t * 0.1f, true, t)
        }
    }

    private fun bateria(c: Canvas, r: RectF, d: DatosReposo, ahora: Long) {
        val u = r.height() / 100f
        val rad = min(r.width(), r.height()) * 0.3f
        val cx = r.centerX()
        val cy = r.top + u * 40
        val nivel = d.bateria.coerceAtLeast(0)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = rad * 0.2f
        p.color = grisOscuro
        c.drawCircle(cx, cy, rad, p)
        p.color = if (nivel <= 20) k(ColorReposo.BATERIA_BAJA) else k(ColorReposo.BATERIA)
        c.drawArc(RectF(cx - rad, cy - rad, cx + rad, cy + rad), -90f, 360f * nivel / 100f, false, p)
        p.style = Paint.Style.FILL
        p.color = if (nivel <= 20 && !a.colores.containsKey(ColorReposo.RAYO)) k(ColorReposo.BATERIA_BAJA) else k(ColorReposo.RAYO)
        if (d.cargando) {
            // Rayo.
            val s = rad * 0.5f
            val path = Path().apply {
                moveTo(cx + s * 0.15f, cy - s)
                lineTo(cx - s * 0.55f, cy + s * 0.12f)
                lineTo(cx - s * 0.02f, cy + s * 0.12f)
                lineTo(cx - s * 0.15f, cy + s)
                lineTo(cx + s * 0.55f, cy - s * 0.12f)
                lineTo(cx + s * 0.02f, cy - s * 0.12f)
                close()
            }
            c.drawPath(path, p)
        }
        texto(c, if (d.bateria >= 0) "$nivel %" else "—", cx, r.top + u * 86, u * 13, blanco, gruesa, Paint.Align.CENTER)
        val pie = when {
            nivel >= 100 -> "Cargado"
            d.faltaCarga > 0 -> "Al 100 % a las ${hora(ahora + d.faltaCarga)}"
            d.cargando -> "Cargando"
            else -> "Sin cargar"
        }
        texto(c, pie, cx, r.top + u * 96, u * 6, gris, normal, Paint.Align.CENTER, r.width() * 0.9f)
    }

    private fun alarma(c: Canvas, r: RectF, d: DatosReposo, ahora: Long) {
        val u = r.height() / 100f
        val x = r.left + u * 6
        relojito(c, x + u * 5, r.top + u * 14, u * 5)
        texto(c, "ALARMA", x + u * 13, r.top + u * 17, u * 8, acento, gruesa)
        val a = d.alarma
        if (a == null) {
            texto(c, "Sin alarmas", x, r.top + u * 52, u * 13, blanco, media)
            return
        }
        val t = textoHora(a)
        texto(c, t, x - u, r.top + u * 62, ajustar(t, fina, r.width() - u * 10, u * 40), k(ColorReposo.ALARMA), fina)
        val dias = diasHasta(a, ahora)
        val cuando = when (dias) {
            0 -> "Hoy"
            1 -> "Mañana"
            else -> DateFormat.format("EEEE", a).toString().replaceFirstChar { it.titlecase(es) }
        }
        val falta = (a - ahora) / 60_000
        texto(c, "$cuando · dentro de ${falta / 60} h ${falta % 60} min", x, r.top + u * 76, u * 7, gris, normal, ancho = r.width() - u * 12)
    }

    private fun diasHasta(ms: Long, ahora: Long): Int {
        val a = Calendar.getInstance().apply { timeInMillis = ahora }
        val b = Calendar.getInstance().apply { timeInMillis = ms }
        return b.get(Calendar.DAY_OF_YEAR) - a.get(Calendar.DAY_OF_YEAR) + 365 * (b.get(Calendar.YEAR) - a.get(Calendar.YEAR))
    }

    /** Despertador pequeño (círculo con dos campanas). */
    private fun relojito(c: Canvas, cx: Float, cy: Float, r: Float, color: Int = acento) {
        p.shader = null
        p.color = color
        p.style = Paint.Style.STROKE
        p.strokeWidth = r * 0.28f
        p.strokeCap = Paint.Cap.ROUND
        c.drawCircle(cx, cy, r, p)
        c.drawLine(cx, cy, cx, cy - r * 0.55f, p)
        c.drawLine(cx, cy, cx + r * 0.4f, cy + r * 0.2f, p)
        c.drawLine(cx - r * 0.95f, cy - r * 1.05f, cx - r * 0.45f, cy - r * 1.35f, p)
        c.drawLine(cx + r * 0.95f, cy - r * 1.05f, cx + r * 0.45f, cy - r * 1.35f, p)
        p.style = Paint.Style.FILL
    }

    // ------------------------------------------------------------------ relojes a pantalla completa

    fun reloj(c: Canvas, e: EstiloReloj, w: Float, h: Float, d: DatosReposo, ahora: Long) {
        when (e) {
            EstiloReloj.DIGITAL -> digital(c, w, h, d, ahora)
            EstiloReloj.ANALOGICO -> analogico(c, w, h, d, ahora)
            EstiloReloj.MUNDIAL -> mundial(c, w, h, ahora)
            EstiloReloj.SOLAR -> solar(c, w, h, ahora)
            EstiloReloj.FLOTANTE -> flotante(c, w, h, ahora)
        }
    }

    private fun digital(c: Canvas, w: Float, h: Float, d: DatosReposo, ahora: Long) {
        val t = textoHora(ahora)
        val tam = ajustar(t, gruesa, w * 0.92f, h * 0.95f)
        texto(c, t, w / 2, h * 0.55f + tam * 0.36f, tam, k(ColorReposo.DIGITAL), gruesa, Paint.Align.CENTER)
        val fecha = DateFormat.format("EEE d MMM", ahora).toString().replace(".", "").replaceFirstChar { it.titlecase(es) }
        texto(c, fecha, w * 0.05f, h * 0.1f, h * 0.06f, k(ColorReposo.DIGITAL_ARRIBA), media)
        d.alarma?.let {
            texto(c, textoHora(it), w * 0.95f, h * 0.1f, h * 0.06f, k(ColorReposo.DIGITAL_ARRIBA), media, Paint.Align.RIGHT)
            tp.typeface = media
            tp.textSize = h * 0.06f
            relojito(c, w * 0.95f - tp.measureText(textoHora(it)) - h * 0.05f, h * 0.08f, h * 0.022f, k(ColorReposo.DIGITAL_ARRIBA))
        }
    }

    private fun analogico(c: Canvas, w: Float, h: Float, d: DatosReposo, ahora: Long) {
        val rad = h * 0.44f
        val cx = w * 0.05f + rad
        esferaAnalogica(c, cx, h / 2, rad, ahora, numeros = false)
        val x = cx + rad + w * 0.07f
        val ancho = w * 0.95f - x
        texto(c, may(DateFormat.format("EEEE", ahora).toString()), x, h * 0.3f, h * 0.08f, acento, gruesa, ancho = ancho)
        val dia = DateFormat.format("d", ahora).toString()
        texto(c, dia, x - h * 0.01f, h * 0.66f, h * 0.36f, blanco, fina)
        texto(c, DateFormat.format("MMMM", ahora).toString().replaceFirstChar { it.titlecase(es) }, x, h * 0.78f, h * 0.07f, gris, media, ancho = ancho)
        d.tiempo?.let { texto(c, "${it.temperaturaTexto}  ${CodigosTiempo.descripcion(it.codigo)}", x, h * 0.88f, h * 0.055f, gris, normal, ancho = ancho) }
    }

    private val ciudades = listOf(
        "Londres" to "Europe/London",
        "Nueva York" to "America/New_York",
        "Tokio" to "Asia/Tokyo",
        "Sídney" to "Australia/Sydney",
    )

    private fun mundial(c: Canvas, w: Float, h: Float, ahora: Long) {
        // Aquí, grande a la izquierda; las ciudades, con su esfera, a la derecha.
        val t = textoHora(ahora)
        texto(c, "Aquí", w * 0.05f, h * 0.22f, h * 0.07f, acento, gruesa)
        texto(c, t, w * 0.045f, h * 0.55f, ajustar(t, fina, w * 0.4f, h * 0.36f), k(ColorReposo.MUNDIAL), fina)
        texto(c, DateFormat.format("EEEE d", ahora).toString().replaceFirstChar { it.titlecase(es) }, w * 0.05f, h * 0.68f, h * 0.06f, gris, media)
        val aqui = TimeZone.getDefault().getOffset(ahora)
        val x0 = w * 0.5f
        val celda = (w * 0.47f) / 2
        ciudades.forEachIndexed { i, (nombre, id) ->
            val zona = TimeZone.getTimeZone(id)
            val cx = x0 + celda * (i % 2) + celda * 0.25f
            val cy = h * 0.29f + (i / 2) * h * 0.42f
            val rad = h * 0.12f
            esferaAnalogica(c, cx, cy, rad, ahora, numeros = false, zona = zona, segundero = false)
            val horas = (zona.getOffset(ahora) - aqui) / 3_600_000f
            val dif = when {
                horas == 0f -> "Igual"
                horas % 1f == 0f -> (if (horas > 0) "+" else "") + horas.toInt() + " h"
                else -> (if (horas > 0) "+" else "") + String.format(es, "%.1f", horas) + " h"
            }
            val df = java.text.SimpleDateFormat(formatoHora(), es).apply { timeZone = zona }
            val x = cx + rad + h * 0.04f
            texto(c, nombre, x, cy - h * 0.03f, h * 0.055f, blanco, media, ancho = celda - rad * 1.3f)
            texto(c, df.format(ahora) + " · " + dif, x, cy + h * 0.06f, h * 0.05f, gris, normal, ancho = celda - rad * 1.3f)
        }
    }

    // Colores del cielo a lo largo del día: (hora, arriba, abajo).
    private val cielo = listOf(
        Triple(0f, 0xFF050A1C.toInt(), 0xFF141B3A.toInt()),
        Triple(5.5f, 0xFF0D1538.toInt(), 0xFF2A2350.toInt()),
        Triple(7.5f, 0xFF3B5BA5.toInt(), 0xFFF2A25E.toInt()),
        Triple(10f, 0xFF2F7ED8.toInt(), 0xFF9CCBF5.toInt()),
        Triple(15f, 0xFF2B74CF.toInt(), 0xFFA6D2F7.toInt()),
        Triple(18.5f, 0xFF4B4C9A.toInt(), 0xFFF0895A.toInt()),
        Triple(20.5f, 0xFF1A1B48.toInt(), 0xFF5B3466.toInt()),
        Triple(24f, 0xFF050A1C.toInt(), 0xFF141B3A.toInt()),
    )

    private fun mezcla(a: Int, b: Int, f: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * f).roundToInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * f).roundToInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).roundToInt(),
    )

    private fun solar(c: Canvas, w: Float, h: Float, ahora: Long) {
        val cal = Calendar.getInstance().apply { timeInMillis = ahora }
        val hora = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
        val i = cielo.indexOfLast { it.first <= hora }.coerceIn(0, cielo.size - 2)
        val (h0, a0, b0) = cielo[i]
        val (h1, a1, b1) = cielo[i + 1]
        val f = ((hora - h0) / (h1 - h0)).coerceIn(0f, 1f)
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, h, mezcla(a0, a1, f), mezcla(b0, b1, f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        // El sol (o la luna) recorre un arco de 7 a 19 h.
        val dia = hora in 7f..19f
        val avance = if (dia) (hora - 7f) / 12f else ((hora + 5f) % 24f) / 12f
        val sx = w * (0.08f + 0.84f * avance)
        val sy = h * (0.85f - 0.65f * sin(avance * PI).toFloat())
        val radio = h * 0.09f
        if (dia) {
            p.shader = RadialGradient(sx, sy, radio * 4, 0x66FFE9A8, 0x00FFE9A8, Shader.TileMode.CLAMP)
            c.drawCircle(sx, sy, radio * 4, p)
            p.shader = null
            p.color = k(ColorReposo.SOL)
        } else {
            p.shader = null
            p.color = k(ColorReposo.LUNA)
        }
        c.drawCircle(sx, sy, radio, p)
        p.shader = null
        val t = textoHora(ahora)
        texto(c, DateFormat.format("EEEE d MMMM", ahora).toString().replaceFirstChar { it.titlecase(es) }, w * 0.05f, h * 0.5f, h * 0.065f, k(ColorReposo.SOLAR) and 0x00FFFFFF or (0xCC shl 24), media)
        texto(c, t, w * 0.045f, h * 0.83f, ajustar(t, media, w * 0.55f, h * 0.34f), k(ColorReposo.SOLAR), media)
    }

    /** Colores de cada cifra del estilo flotante, a partir del elegido. */
    private val colores: List<Int> = run {
        val hsv = FloatArray(3)
        Color.colorToHSV(k(ColorReposo.FLOTANTE), hsv)
        val gris = hsv[1] < 0.15f
        List(5) { i ->
            if (gris) Color.HSVToColor(floatArrayOf((i * 72f) % 360f, 0.55f, 1f))
            else Color.HSVToColor(floatArrayOf((hsv[0] + i * 38f) % 360f, max(0.6f, hsv[1]), 1f))
        }
    }

    private fun flotante(c: Canvas, w: Float, h: Float, ahora: Long) {
        val t = textoHora(ahora)
        val tam = ajustar(t, negra, w * 0.86f, h * 0.8f)
        tp.typeface = negra
        tp.textSize = tam
        tp.textAlign = Paint.Align.LEFT
        var x = (w - tp.measureText(t)) / 2
        val seg = (System.currentTimeMillis() % 60_000) / 1000f
        t.forEachIndexed { i, ch ->
            val s = ch.toString()
            val ancho = tp.measureText(s)
            val dy = sin(seg * 1.3f + i * 1.1f) * h * 0.02f
            val giro = sin(seg * 0.9f + i * 0.7f) * 3f
            c.save()
            c.rotate(giro, x + ancho / 2, h / 2)
            tp.color = if (ch == ':') k(ColorReposo.FLOTANTE_PUNTOS) else colores[i % colores.size]
            c.drawText(s, x, h / 2 + tam * 0.36f + dy, tp)
            c.restore()
            x += ancho
        }
    }
}
