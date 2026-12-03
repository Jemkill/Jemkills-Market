package com.atajosbotones.app.escudo

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Colores claro/oscuro, al estilo de los ajustes de iOS (como el Buscador). */
class Paleta(val oscuro: Boolean) {
    val fondo = if (oscuro) Color.BLACK else 0xFFF2F2F7.toInt()
    val tarjeta = if (oscuro) 0xFF1C1C1E.toInt() else Color.WHITE
    val texto = if (oscuro) Color.WHITE else Color.BLACK
    val secundario = if (oscuro) 0xFF98989F.toInt() else 0xFF6C6C70.toInt()
    val acento = if (oscuro) 0xFF0A84FF.toInt() else 0xFF007AFF.toInt()
    val verde = if (oscuro) 0xFF30D158.toInt() else 0xFF34C759.toInt()
    val rojo = if (oscuro) 0xFFFF453A.toInt() else 0xFFFF3B30.toInt()
    val naranja = if (oscuro) 0xFFFF9F0A.toInt() else 0xFFFF9500.toInt()
    val apagado = if (oscuro) 0xFF3A3A3C.toInt() else 0xFFD1D1D6.toInt()
    val separador = if (oscuro) 0x33FFFFFF else 0x22000000
    val pulsado = if (oscuro) 0x22FFFFFF else 0x14000000

    companion object {
        fun de(c: Context) = Paleta(
            (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES,
        )
    }
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun redondeado(color: Int, radio: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radio }

/** Pantalla con lista desplazable de tarjetas, de borde a borde. */
abstract class Pantalla : Activity() {
    lateinit var p: Paleta
    lateinit var contenido: LinearLayout
    lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Paleta.de(this)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val raiz = FrameLayout(this).apply { setBackgroundColor(p.fondo) }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            if (!p.oscuro) {
                val claro = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(claro, claro)
            }
        } else {
            @Suppress("DEPRECATION")
            raiz.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                (if (p.oscuro) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
        }
        scroll = ScrollView(this).apply { clipToPadding = false; isVerticalScrollBarEnabled = false }
        contenido = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(contenido)
        raiz.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        raiz.setOnApplyWindowInsetsListener { _, ins ->
            if (Build.VERSION.SDK_INT >= 30) {
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                alAjustarMargenes(s.top, s.bottom)
            } else {
                @Suppress("DEPRECATION")
                alAjustarMargenes(ins.systemWindowInsetTop, ins.systemWindowInsetBottom)
            }
            ins
        }
        setContentView(raiz)
    }

    open fun alAjustarMargenes(arriba: Int, abajo: Int) {
        scroll.setPadding(dp(16), arriba + dp(8), dp(16), abajo + dp(24))
    }

    fun texto(t: CharSequence, tam: Float, color: Int, negrita: Boolean = false) = TextView(this).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, tam)
        setTextColor(color)
        if (negrita) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun titulo(t: String, volver: Boolean) {
        val fila = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (volver) {
            fila.addView(texto("‹", 34f, p.acento).apply {
                setPadding(0, 0, dp(12), dp(4))
                setOnClickListener { finish() }
            })
        }
        fila.addView(texto(t, 32f, p.texto, true))
        contenido.addView(fila, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
    }

    /** Título pequeño en mayúsculas sobre una tarjeta. */
    fun cabecera(t: String) {
        contenido.addView(texto(t.uppercase(), 13f, p.secundario).apply {
            setPadding(dp(16), dp(18), dp(16), dp(6))
        })
    }

    fun nota(t: CharSequence, color: Int = p.secundario) = texto(t, 13f, color).apply {
        setPadding(dp(16), dp(6), dp(16), dp(4))
        contenido.addView(this)
    }

    fun tarjeta(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = redondeado(p.tarjeta, dp(12).toFloat())
        clipToOutline = true
        contenido.addView(this)
    }

    private fun separar(t: LinearLayout) {
        if (t.childCount > 0) {
            t.addView(View(this).apply { setBackgroundColor(p.separador) },
                LinearLayout.LayoutParams(-1, 1).apply { marginStart = dp(16) })
        }
    }

    /** Fila pulsable con título y subtítulo. Devuelve el subtítulo para poder actualizarlo. */
    fun fila(
        t: LinearLayout, titulo: String, sub: CharSequence? = null, colorTitulo: Int = p.texto,
        flecha: Boolean = true, alPulsar: (() -> Unit)? = null,
    ): TextView {
        separar(t)
        val f = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            minimumHeight = dp(48)
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(texto(titulo, 16f, colorTitulo))
        val subV = texto(sub ?: "", 13f, p.secundario).apply { visibility = if (sub.isNullOrEmpty()) View.GONE else View.VISIBLE }
        col.addView(subV)
        f.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        if (alPulsar != null) {
            if (flecha) f.addView(texto("›", 22f, p.secundario).apply { setPadding(dp(8), 0, 0, 0) })
            f.background = RippleDrawable(ColorStateList.valueOf(p.pulsado), null, ColorDrawable(Color.WHITE))
            f.setOnClickListener { alPulsar() }
        }
        t.addView(f)
        return subV
    }

    fun interruptor(t: LinearLayout, titulo: String, sub: String?, valor: Boolean, alCambiar: (Boolean) -> Unit): Switch {
        separar(t)
        val f = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(12), dp(10))
            minimumHeight = dp(48)
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(texto(titulo, 16f, p.texto))
        if (!sub.isNullOrEmpty()) col.addView(texto(sub, 13f, p.secundario))
        f.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = Switch(this).apply {
            isChecked = valor
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.WHITE, Color.WHITE))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(p.verde, p.apagado))
            setOnCheckedChangeListener { _, v -> alCambiar(v) }
        }
        f.addView(sw)
        f.setOnClickListener { sw.toggle() }
        t.addView(f)
        return sw
    }
}
