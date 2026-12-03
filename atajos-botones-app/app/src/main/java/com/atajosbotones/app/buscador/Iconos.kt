package com.atajosbotones.app.buscador

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Colores al estilo iOS según el modo claro u oscuro. */
class Paleta(val oscuro: Boolean) {
    val texto = if (oscuro) Color.WHITE else Color.BLACK
    val secundario = if (oscuro) 0xFF98989F.toInt() else 0xFF6C6C70.toInt()
    val acento = if (oscuro) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
    val verde = if (oscuro) 0xFF30D158.toInt() else 0xFF34C759.toInt()
    val naranja = if (oscuro) 0xFFFF9F0A.toInt() else 0xFFFF9500.toInt()
    val rojo = if (oscuro) 0xFFFF453A.toInt() else 0xFFFF3B30.toInt()

    /** Tarjetas sobre el fondo desenfocado. */
    val tarjeta = if (oscuro) 0x99262628.toInt() else 0xB3FFFFFF.toInt()
    val campo = if (oscuro) 0x99343438.toInt() else 0x99FFFFFF.toInt()
    val separador = if (oscuro) 0x33FFFFFF else 0x22000000
    val pulsado = if (oscuro) 0x22FFFFFF else 0x14000000

    /** Velo sobre el launcher: con desenfoque es ligero; sin él, casi opaco. */
    val veloDesenfoque = if (oscuro) 0x73000000 else 0x4DF2F2F7
    val veloOpaco = if (oscuro) 0xEB101012.toInt() else 0xF2F2F2F7.toInt()

    /** Pantalla de ajustes (opaca, estilo «Ajustes» de iOS). */
    val fondoAjustes = if (oscuro) Color.BLACK else 0xFFF2F2F7.toInt()
    val tarjetaAjustes = if (oscuro) 0xFF1C1C1E.toInt() else Color.WHITE

    companion object {
        fun de(c: Context): Paleta {
            val oscuro = when (Prefs.i(c, Prefs.TEMA)) {
                1 -> false
                2 -> true
                else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            return Paleta(oscuro)
        }
    }
}

fun redondeado(color: Int, radio: Float): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radio
}

fun circulo(color: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

/** Base para los iconos dibujados a mano (sin recursos ni AndroidX). */
abstract class IconoBase : Drawable() {
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Glifos lineales: lupa, engranaje, aspa, globo, teléfono, mensaje, flecha. */
class Glifo(private val forma: Forma, color: Int) : IconoBase() {
    enum class Forma { LUPA, ENGRANAJE, BORRAR, GLOBO, TELEFONO, MENSAJE, AJUSTE, CHEVRON, CHECK, ALERTA }

    init {
        p.color = color
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val path = Path()
        p.strokeWidth = s * 0.1f
        when (forma) {
            Forma.LUPA -> {
                p.style = Paint.Style.STROKE
                val r = s * 0.3f
                canvas.drawCircle(cx - s * 0.08f, cy - s * 0.08f, r, p)
                canvas.drawLine(cx + s * 0.14f, cy + s * 0.14f, cx + s * 0.4f, cy + s * 0.4f, p)
            }
            Forma.ENGRANAJE, Forma.AJUSTE -> {
                p.style = Paint.Style.FILL
                val dientes = 8
                val rExt = s * 0.46f
                val rInt = s * 0.34f
                for (k in 0 until dientes * 2) {
                    val ang = Math.PI * k / dientes - Math.PI / (dientes * 2)
                    val r = if (k % 2 == 0) rExt else rInt
                    val a2 = ang + Math.PI / dientes
                    val x1 = cx + r * cos(ang).toFloat()
                    val y1 = cy + r * sin(ang).toFloat()
                    val x2 = cx + r * cos(a2).toFloat()
                    val y2 = cy + r * sin(a2).toFloat()
                    if (k == 0) path.moveTo(x1, y1) else path.lineTo(x1, y1)
                    path.lineTo(x2, y2)
                }
                path.close()
                path.addCircle(cx, cy, s * 0.14f, Path.Direction.CCW)
                path.fillType = Path.FillType.EVEN_ODD
                canvas.drawPath(path, p)
            }
            Forma.BORRAR -> {
                p.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, s * 0.48f, p)
                val c = p.color
                p.color = Color.WHITE
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.09f
                val d = s * 0.16f
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, p)
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, p)
                p.color = c
            }
            Forma.GLOBO -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.07f
                val r = s * 0.42f
                canvas.drawCircle(cx, cy, r, p)
                canvas.drawOval(RectF(cx - r * 0.45f, cy - r, cx + r * 0.45f, cy + r), p)
                canvas.drawLine(cx - r, cy, cx + r, cy, p)
            }
            Forma.TELEFONO -> {
                p.style = Paint.Style.FILL
                // Auricular simplificado.
                path.moveTo(cx - s * 0.32f, cy - s * 0.36f)
                path.quadTo(cx - s * 0.42f, cy + s * 0.05f, cx + s * 0.02f, cy + s * 0.36f)
                path.lineTo(cx + s * 0.2f, cy + s * 0.4f)
                path.lineTo(cx + s * 0.38f, cy + s * 0.24f)
                path.lineTo(cx + s * 0.18f, cy + s * 0.08f)
                path.lineTo(cx + s * 0.06f, cy + s * 0.16f)
                path.quadTo(cx - s * 0.12f, cy + s * 0.04f, cx - s * 0.18f, cy - s * 0.1f)
                path.lineTo(cx - s * 0.08f, cy - s * 0.2f)
                path.lineTo(cx - s * 0.22f, cy - s * 0.42f)
                path.close()
                canvas.drawPath(path, p)
            }
            Forma.MENSAJE -> {
                p.style = Paint.Style.FILL
                canvas.drawOval(RectF(cx - s * 0.42f, cy - s * 0.34f, cx + s * 0.42f, cy + s * 0.26f), p)
                path.moveTo(cx - s * 0.26f, cy + s * 0.12f)
                path.lineTo(cx - s * 0.34f, cy + s * 0.4f)
                path.lineTo(cx - s * 0.04f, cy + s * 0.22f)
                path.close()
                canvas.drawPath(path, p)
            }
            Forma.CHEVRON -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.12f
                path.moveTo(cx - s * 0.12f, cy - s * 0.3f)
                path.lineTo(cx + s * 0.16f, cy)
                path.lineTo(cx - s * 0.12f, cy + s * 0.3f)
                canvas.drawPath(path, p)
            }
            Forma.CHECK -> {
                p.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, s * 0.48f, p)
                val c = p.color
                p.color = Color.WHITE
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.1f
                path.moveTo(cx - s * 0.2f, cy + s * 0.01f)
                path.lineTo(cx - s * 0.05f, cy + s * 0.16f)
                path.lineTo(cx + s * 0.22f, cy - s * 0.14f)
                canvas.drawPath(path, p)
                p.color = c
            }
            Forma.ALERTA -> {
                p.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, s * 0.48f, p)
                val c = p.color
                p.color = Color.WHITE
                p.style = Paint.Style.STROKE
                p.strokeWidth = s * 0.1f
                canvas.drawLine(cx, cy - s * 0.22f, cx, cy + s * 0.04f, p)
                p.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy + s * 0.2f, s * 0.06f, p)
                p.color = c
            }
        }
    }
}

/** Cuadrado redondeado de color con un glifo blanco dentro (como los iconos de Ajustes de iOS). */
class IconoCuadrado(private val fondo: Int, forma: Glifo.Forma) : IconoBase() {
    private val glifo = Glifo(forma, Color.WHITE)

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        p.color = fondo
        canvas.drawRoundRect(RectF(b), s * 0.24f, s * 0.24f, p)
        val m = (s * 0.2f).toInt()
        glifo.setBounds(b.left + m, b.top + m, b.right - m, b.bottom - m)
        glifo.draw(canvas)
    }
}

/** Círculo gris degradado con las iniciales, como los contactos de iOS. */
class IconoIniciales(nombre: String) : IconoBase() {
    private val iniciales = nombre.split(' ', '-').filter { it.isNotBlank() }
        .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()).toFloat()
        p.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), 0xFFA5ABB8.toInt(), 0xFF858994.toInt(), Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), s / 2f, p)
        p.shader = null
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        p.textSize = s * 0.4f
        val y = b.exactCenterY() - (p.descent() + p.ascent()) / 2
        canvas.drawText(iniciales, b.exactCenterX(), y, p)
    }
}

/** Hoja de documento con la esquina doblada y la extensión, coloreada por tipo. */
class IconoDocumento(private val ext: String) : IconoBase() {
    private val color = when (ext) {
        "PDF" -> 0xFFE5443A.toInt()
        "DOC", "DOCX", "ODT", "RTF" -> 0xFF2B6CD9.toInt()
        "XLS", "XLSX", "CSV", "ODS" -> 0xFF1E8E4E.toInt()
        "PPT", "PPTX", "ODP", "KEY" -> 0xFFE8752A.toInt()
        "JPG", "JPEG", "PNG", "HEIC", "WEBP", "GIF" -> 0xFF9B59D0.toInt()
        "MP4", "MKV", "MOV", "AVI", "3GP" -> 0xFFD6336C.toInt()
        "MP3", "M4A", "WAV", "OGG", "FLAC", "OPUS" -> 0xFFF0428A.toInt()
        "ZIP", "RAR", "7Z", "APK" -> 0xFF7A7F87.toInt()
        "TXT", "MD" -> 0xFF8E8E93.toInt()
        else -> 0xFF5E7CE2.toInt()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val h = b.height().toFloat()
        val w = h * 0.78f
        val l = b.exactCenterX() - w / 2
        val t = b.top.toFloat()
        val dobl = w * 0.3f
        val hoja = Path().apply {
            moveTo(l + h * 0.06f, t)
            lineTo(l + w - dobl, t)
            lineTo(l + w, t + dobl)
            lineTo(l + w, t + h - h * 0.06f)
            quadTo(l + w, t + h, l + w - h * 0.06f, t + h)
            lineTo(l + h * 0.06f, t + h)
            quadTo(l, t + h, l, t + h - h * 0.06f)
            lineTo(l, t + h * 0.06f)
            quadTo(l, t, l + h * 0.06f, t)
            close()
        }
        p.style = Paint.Style.FILL
        p.color = color
        canvas.drawPath(hoja, p)
        p.color = 0x55FFFFFF
        canvas.drawPath(Path().apply {
            moveTo(l + w - dobl, t); lineTo(l + w - dobl, t + dobl); lineTo(l + w, t + dobl); close()
        }, p)
        if (ext.isNotEmpty()) {
            p.color = Color.WHITE
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.DEFAULT_BOLD
            p.textSize = w * (if (ext.length > 3) 0.26f else 0.32f)
            canvas.drawText(ext, l + w / 2, t + h * 0.74f, p)
        }
    }
}
