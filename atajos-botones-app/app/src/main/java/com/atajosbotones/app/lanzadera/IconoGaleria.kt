package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.atajosbotones.app.iconos.Forma
import com.atajosbotones.app.iconos.Iconos as IconosPropios
import java.io.File
import java.io.FileOutputStream

/**
 * Icono de una app de la pantalla de inicio sacado de una **imagen de la galería**, con el mismo encuadre que
 * la sección Iconos de Catapult (forma, zoom y arrastrar para colocarla; `iconos/Iconos.componer`).
 * Se guarda como PNG en `files/iconos_inicio/` y en los ajustes queda «@galeria|archivo.png» bajo
 * `Ajustes.ICONO + clave` (los de paquete de iconos son «paquete|dibujo»).
 */
object IconoGaleria {
    const val PREFIJO = "@galeria|"

    private fun carpeta(c: Context) = File(c.filesDir, "iconos_inicio").apply { mkdirs() }

    /** Guarda el icono ya compuesto y devuelve el valor para los ajustes. */
    fun guardar(c: Context, clave: String, icono: Bitmap): String {
        val nombre = "i" + Integer.toHexString(clave.hashCode()) + "_" + System.currentTimeMillis() + ".png"
        FileOutputStream(File(carpeta(c), nombre)).use { icono.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return PREFIJO + nombre
    }

    /** El icono guardado, al tamaño [lado] (null si el valor no es de la galería o el archivo no está). */
    fun leer(c: Context, valor: String, lado: Int): Bitmap? {
        if (!valor.startsWith(PREFIJO)) return null
        val f = File(carpeta(c), valor.removePrefix(PREFIJO))
        if (!f.exists()) return null
        val b = BitmapFactory.decodeFile(f.path) ?: return null
        return if (b.width == lado) b else Bitmap.createScaledBitmap(b, lado, lado, true)
    }

    /** Borra el archivo de un valor que ya no se usa. */
    fun borrar(c: Context, valor: String?) {
        if (valor == null || !valor.startsWith(PREFIJO)) return
        File(carpeta(c), valor.removePrefix(PREFIJO)).delete()
    }

    /** Diálogo de encuadre: vista previa (arrastrar para mover), zoom y forma. */
    fun encuadrar(act: Activity, col: Colores, origen: Bitmap, alAceptar: (Bitmap) -> Unit) {
        val d = act.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        var forma = Forma.REDONDEADO
        var zoom = 1f
        val previa = Previa(act, origen) { forma }.apply { this.zoom = zoom }

        val caja = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(12), dp(20), 0)
        }
        caja.addView(previa, LinearLayout.LayoutParams(dp(180), dp(180)))
        caja.addView(TextView(act).apply {
            text = "Arrastra la imagen para colocarla"
            setTextColor(col.textoSec)
            setPadding(0, dp(8), 0, dp(8))
        })
        caja.addView(TextView(act).apply {
            text = "Zoom"
            setTextColor(col.texto)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        caja.addView(SeekBar(act).apply {
            max = 300 // de 1× a 4×
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, deUsuario: Boolean) {
                    zoom = 1f + p / 100f
                    previa.zoom = zoom
                    previa.invalidate()
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val fichas = LinearLayout(act).apply { setPadding(0, dp(8), 0, dp(4)) }
        fun pintarFichas() {
            for (i in 0 until fichas.childCount) {
                val t = fichas.getChildAt(i) as TextView
                val sel = t.tag == forma
                t.setTextColor(if (sel) col.textoOn else col.texto)
                t.background = GradientDrawable().apply {
                    setColor(if (sel) col.mosaicoOn else col.campo)
                    cornerRadius = 18 * d
                }
            }
        }
        Forma.entries.forEach { f ->
            fichas.addView(TextView(act).apply {
                text = f.titulo
                tag = f
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener {
                    forma = f
                    pintarFichas()
                    previa.invalidate()
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(8)
            })
        }
        pintarFichas()
        caja.addView(HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false
            addView(fichas)
        })

        AlertDialog.Builder(act)
            .setTitle("Encuadrar el icono")
            .setView(caja)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Usar") { _, _ ->
                alAceptar(IconosPropios.componer(origen, forma, zoom, previa.dx, previa.dy, IconosPropios.TAM))
            }
            .show()
    }

    /** La vista previa del icono; arrastrar mueve la imagen dentro de la forma. */
    @SuppressLint("ViewConstructor")
    private class Previa(c: Context, private val origen: Bitmap, private val forma: () -> Forma) : View(c) {
        var zoom = 1f
        var dx = 0f
        var dy = 0f
        private var x0 = 0f
        private var y0 = 0f

        override fun onDraw(canvas: Canvas) {
            if (width == 0) return
            canvas.drawBitmap(IconosPropios.componer(origen, forma(), zoom, dx, dy, width), 0f, 0f, null)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    x0 = ev.x
                    y0 = ev.y
                }
                MotionEvent.ACTION_MOVE -> {
                    dx = (dx + (ev.x - x0) / width).coerceIn(-1f, 1f)
                    dy = (dy + (ev.y - y0) / height).coerceIn(-1f, 1f)
                    x0 = ev.x
                    y0 = ev.y
                    invalidate()
                }
            }
            return true
        }
    }
}
