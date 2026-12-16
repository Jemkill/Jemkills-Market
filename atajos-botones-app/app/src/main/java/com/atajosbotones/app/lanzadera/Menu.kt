package com.atajosbotones.app.lanzadera

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView

/** Menú de mantener pulsado, como el de un Pixel: arriba los accesos de la app y debajo las opciones. */
class Menu(private val act: Activity, private val col: Colores) {

    private val caja = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(col.fondo)
            cornerRadius = act.dpf(24f)
        }
        clipToOutline = true
        setPadding(0, act.dp(6), 0, act.dp(6))
    }
    private val ventana = PopupWindow(caja, act.dp(248), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
        setBackgroundDrawable(ColorDrawable(0))
        elevation = act.dpf(8f)
        isOutsideTouchable = true
        animationStyle = android.R.style.Animation_Dialog
    }
    private var hayAtajos = false

    val mostrando get() = ventana.isShowing

    fun alCerrar(f: () -> Unit) = ventana.setOnDismissListener { f() }

    fun atajo(icono: Drawable?, texto: CharSequence, accion: () -> Unit) {
        hayAtajos = true
        caja.addView(fila(icono, texto, false, accion))
    }

    fun opcion(icono: Int, texto: String, accion: () -> Unit) {
        if (hayAtajos) {
            hayAtajos = false
            caja.addView(View(act).apply { setBackgroundColor(col.campo) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, act.dp(1)).apply {
                topMargin = act.dp(4)
                bottomMargin = act.dp(4)
            })
        }
        caja.addView(fila(act.getDrawable(icono)?.mutate()?.apply { setTint(col.texto) }, texto, true, accion))
    }

    private fun fila(icono: Drawable?, texto: CharSequence, glifo: Boolean, accion: () -> Unit): View {
        val f = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = act.dp(48)
            setPadding(act.dp(16), 0, act.dp(16), 0)
            background = RippleDrawable(ColorStateList.valueOf(col.campo), null, ColorDrawable(0xFFFFFFFF.toInt()))
            setOnClickListener {
                ventana.dismiss()
                accion()
            }
        }
        val tam = act.dp(if (glifo) 22 else 28)
        f.addView(ImageView(act).apply { setImageDrawable(icono) }, LinearLayout.LayoutParams(tam, tam))
        f.addView(TextView(act).apply {
            text = texto
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(act.dp(14), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return f
    }

    /** Lo pone encima del icono (o debajo si no cabe), sin salirse de la pantalla. */
    fun mostrar(raiz: View, ancla: View) {
        val p = IntArray(2)
        ancla.getLocationOnScreen(p)
        mostrarEn(raiz, p[0] + ancla.width / 2, p[1], p[1] + ancla.height)
    }

    fun mostrarEn(raiz: View, centroX: Int, arriba: Int, abajo: Int) {
        caja.measure(
            View.MeasureSpec.makeMeasureSpec(act.dp(248), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val w = act.dp(248)
        val h = caja.measuredHeight
        val margen = act.dp(8)
        val pantalla = raiz.rootView
        val x = (centroX - w / 2).coerceIn(margen, (pantalla.width - w - margen).coerceAtLeast(margen))
        val y = if (arriba - h - margen > act.dp(32)) arriba - h - margen else (abajo + margen).coerceAtMost(pantalla.height - h - margen)
        ventana.showAtLocation(raiz, Gravity.TOP or Gravity.START, x, y)
    }

    fun cerrar() = ventana.dismiss()
}
