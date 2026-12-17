package com.atajosbotones.app.profundidad

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.atajosbotones.app.lanzadera.dp
import com.atajosbotones.app.tesela.datos.COLORES_SUGERIDOS

/**
 * El mismo menú de color que los widgets de Tesela (`tesela/ui/EditorPaleta.kt`, `SelectorColor`): muestras
 * sugeridas, matiz, saturación, brillo y código hexadecimal. Hecho con vistas normales porque la pantalla de
 * inicio no usa Compose. Cada cambio llega al momento a [alCambiar] (para ver la vista previa); «Cancelar»
 * devuelve el color inicial.
 */
object SelectorColor {
    fun mostrar(
        a: Activity,
        titulo: String,
        inicial: Int,
        alCambiar: (Int) -> Unit,
        alTerminar: () -> Unit,
        /** Solo al pulsar «Aceptar», con el color elegido. */
        alAceptar: ((Int) -> Unit)? = null,
    ) {
        val b = AlertDialog.Builder(a)
        val ctx = b.context
        val hsv = FloatArray(3).also { Color.colorToHSV(inicial, it) }
        var color = inicial or 0xFF000000.toInt()
        var cambiando = false

        val raiz = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(20), 0)
        }

        // Muestras, 6 por fila.
        val muestras = ArrayList<Pair<View, Int>>()
        COLORES_SUGERIDOS.chunked(6).forEach { fila ->
            val f = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            fila.forEach { c ->
                val v = View(ctx)
                f.addView(v, LinearLayout.LayoutParams(0, ctx.dp(36), 1f).apply {
                    setMargins(ctx.dp(4), ctx.dp(4), ctx.dp(4), ctx.dp(4))
                })
                muestras += v to c
            }
            raiz.addView(f)
        }

        fun deslizador(etiqueta: String, max: Int): SeekBar {
            val f = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            f.addView(TextView(ctx).apply { text = etiqueta }, LinearLayout.LayoutParams(ctx.dp(92), -2))
            val s = SeekBar(ctx).apply { this.max = max }
            f.addView(s, LinearLayout.LayoutParams(0, ctx.dp(44), 1f))
            raiz.addView(f)
            return s
        }
        val matiz = deslizador("Matiz", 360)
        val saturacion = deslizador("Saturación", 1000)
        val brillo = deslizador("Brillo", 1000)

        val hex = EditText(ctx).apply {
            hint = "Código de color (#RRGGBB)"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        raiz.addView(hex)

        val acento = 0xFFF57C00.toInt()
        fun refrescar(desdeHex: Boolean) {
            cambiando = true
            muestras.forEach { (v, c) ->
                val elegida = (c or 0xFF000000.toInt()) == color
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    setStroke(ctx.dp(if (elegida) 3 else 1), if (elegida) acento else 0x66888888)
                }
            }
            matiz.progress = hsv[0].toInt()
            saturacion.progress = (hsv[1] * 1000).toInt()
            brillo.progress = (hsv[2] * 1000).toInt()
            if (!desdeHex) hex.setText(String.format("#%06X", color and 0xFFFFFF))
            cambiando = false
        }
        fun poner(c: Int, desdeHsv: Boolean = false, desdeHex: Boolean = false) {
            color = c or 0xFF000000.toInt()
            if (!desdeHsv) Color.colorToHSV(color, hsv)
            refrescar(desdeHex)
            alCambiar(color)
        }

        muestras.forEach { (v, c) -> v.setOnClickListener { poner(c) } }
        val alMover = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, delUsuario: Boolean) {
                if (cambiando || !delUsuario) return
                when (s) {
                    matiz -> hsv[0] = p.toFloat()
                    saturacion -> hsv[1] = p / 1000f
                    else -> hsv[2] = p / 1000f
                }
                poner(Color.HSVToColor(hsv), desdeHsv = true)
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        }
        listOf(matiz, saturacion, brillo).forEach { it.setOnSeekBarChangeListener(alMover) }
        hex.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, an: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (cambiando) return
                leerHex(s?.toString() ?: "")?.let { poner(it, desdeHex = true) }
            }
        })
        refrescar(false)

        val d = b.setTitle(titulo)
            .setView(raiz)
            .setPositiveButton("Aceptar") { _, _ -> alAceptar?.invoke(color) }
            .setNegativeButton("Cancelar") { _, _ -> alCambiar(inicial) }
            .setOnCancelListener { alCambiar(inicial) }
            .setOnDismissListener { alTerminar() }
            .create()
        // Abajo y sin oscurecer, para ver el reloj de la vista previa mientras se elige.
        d.window?.let {
            it.setGravity(Gravity.BOTTOM)
            it.setDimAmount(0f)
        }
        d.show()
    }

    private fun leerHex(texto: String): Int? {
        val limpio = texto.trim().removePrefix("#")
        if (limpio.length != 6) return null
        return limpio.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
    }
}
