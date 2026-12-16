package com.atajosbotones.app.lanzadera

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * Base de las pantallas de ajustes, al estilo de los Ajustes de un Pixel (título grande, grupos en
 * tarjetas redondeadas). Todo con vistas normales: abre al instante y no usa librerías.
 */
abstract class Pantalla : Activity() {

    protected lateinit var col: Colores
    protected lateinit var raiz: FrameLayout
    protected lateinit var contenido: LinearLayout
    protected lateinit var scroll: ScrollView
    private var tarjeta: LinearLayout? = null

    abstract val titulo: String
    abstract fun construir()

    /** Si la pantalla usa su propio contenido (una lista larga), lo pone aquí en vez del de por defecto. */
    open fun usaScroll() = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        col = Colores(this)
        window.decorView
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (col.oscuro) 0 else m, m)
        }
        raiz = FrameLayout(this).apply { setBackgroundColor(col.fondo) }
        contenido = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll = ScrollView(this).apply {
            clipToPadding = false
            isVerticalScrollBarEnabled = false
        }
        if (usaScroll()) {
            scroll.addView(contenido)
            raiz.addView(scroll)
        } else {
            raiz.addView(contenido)
        }
        raiz.setOnApplyWindowInsetsListener { _, ins ->
            val (a, b) = if (Build.VERSION.SDK_INT >= 30) {
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                s.top to s.bottom
            } else {
                antiguos(ins)
            }
            // En horizontal, los botones del sistema van a un lado: que no tapen el contenido.
            val (izq, der) = if (Build.VERSION.SDK_INT >= 30) {
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                s.left to s.right
            } else {
                0 to 0
            }
            raiz.setPadding(izq, a, der, 0)
            if (usaScroll()) scroll.setPadding(dp(16), 0, dp(16), b + dp(24)) else contenido.setPadding(0, 0, 0, b)
            ins
        }
        setContentView(raiz)
    }

    @Suppress("DEPRECATION")
    private fun antiguos(ins: WindowInsets) = ins.systemWindowInsetTop to ins.systemWindowInsetBottom

    override fun onResume() {
        super.onResume()
        if (usaScroll()) pintar()
    }

    protected fun pintar() {
        val y = scroll.scrollY
        contenido.removeAllViews()
        tarjeta = null
        contenido.addView(TextView(this).apply {
            text = titulo
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            setPadding(dp(8), dp(48), dp(8), dp(24))
        })
        construir()
        scroll.post { scroll.scrollTo(0, y) }
    }

    protected fun seccion(texto: String?) {
        if (texto != null) {
            contenido.addView(TextView(this).apply {
                text = texto
                setTextColor(col.acento)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(16), dp(16), dp(16), dp(8))
            })
        }
        tarjeta = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(col.mosaicoOff)
                cornerRadius = dpf(24f)
            }
            clipToOutline = true
        }
        contenido.addView(tarjeta, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
    }

    protected fun nota(texto: String) {
        contenido.addView(TextView(this).apply {
            text = texto
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(16), dp(4), dp(16), dp(8))
        })
    }

    /** Una fila con título, subtítulo, icono a la izquierda (opcional) y algo a la derecha (opcional). */
    protected fun fila(
        titulo: String,
        sub: String? = null,
        icono: Int? = null,
        fin: View? = null,
        accion: (() -> Unit)? = null,
    ): LinearLayout {
        val f = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(dp(20), dp(10), dp(16), dp(10))
            if (accion != null) {
                background = RippleDrawable(ColorStateList.valueOf(col.campo), null, ColorDrawable(0xFFFFFFFF.toInt()))
                setOnClickListener { accion() }
            }
        }
        if (icono != null) {
            f.addView(ImageView(this).apply {
                setImageResource(icono)
                setColorFilter(col.texto)
            }, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(18) })
        }
        val textos = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textos.addView(TextView(this).apply {
            text = titulo
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        if (sub != null) {
            textos.addView(TextView(this).apply {
                text = sub
                setTextColor(col.textoSec)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            })
        }
        f.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (fin != null) f.addView(fin)
        (tarjeta ?: contenido).addView(f)
        return f
    }

    protected fun interruptor(titulo: String, sub: String?, clave: String, alCambiar: (Boolean) -> Unit = {}) {
        val sw = Switch(this).apply {
            isChecked = Ajustes.b(this@Pantalla, clave)
            isClickable = false
        }
        fila(titulo, sub, fin = sw) {
            val v = !sw.isChecked
            sw.isChecked = v
            Ajustes.poner(this, clave, v)
            alCambiar(v)
        }
    }

    /** Elegir una opción de una lista (se guarda su posición). */
    protected fun elegir(titulo: String, opciones: List<String>, valores: List<Int>, clave: String, alCambiar: () -> Unit = {}) {
        val actual = Ajustes.i(this, clave)
        val indice = valores.indexOf(actual).coerceAtLeast(0)
        fila(titulo, opciones[indice]) {
            AlertDialog.Builder(this)
                .setTitle(titulo)
                .setSingleChoiceItems(opciones.toTypedArray(), indice) { d, i ->
                    Ajustes.poner(this, clave, valores[i])
                    d.dismiss()
                    alCambiar()
                    pintar()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }
}
