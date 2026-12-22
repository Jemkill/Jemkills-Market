package com.atajosbotones.app.profundidad

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.atajosbotones.app.logica.Momento
import com.atajosbotones.app.logica.Momentos
import java.util.concurrent.Executors

/**
 * Las pantallas de bloqueo guardadas ([Galeria]), como al mantener pulsado el bloqueo de iOS: se deslizan a los
 * lados, tocar una la pone, y debajo de cada una se personaliza, se elige cuándo sale sola o se quita.
 */
class GaleriaActivity : Activity() {

    private lateinit var fila: LinearLayout
    private lateinit var scroll: HorizontalScrollView
    private val hilo = Executors.newSingleThreadExecutor()
    private var primeraVez = true

    /** La que se acaba de crear: si se le pone foto, pasa a ser la elegida. */
    private var recienHecha: String? = null
    private val blanco = 0xFFFFFFFF.toInt()
    private val gris = 0xB3FFFFFF.toInt()

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF111114.toInt())
        }
        raiz.addView(TextView(this).apply {
            text = "Pantallas de bloqueo"
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(2))
        })
        raiz.addView(TextView(this).apply {
            text = "Toca una para usarla"
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
        })
        fila = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(28), 0, dp(28), 0)
        }
        scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            isFillViewport = true
            addView(fila, FrameLayout.LayoutParams(-2, -1))
        }
        raiz.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        ViewCompat.setOnApplyWindowInsetsListener(raiz) { _, ins ->
            val b = ins.getInsets(WindowInsetsCompat.Type.systemBars())
            raiz.setPadding(0, b.top, 0, b.bottom + dp(12))
            ins
        }
        setContentView(raiz)
    }

    override fun onResume() {
        super.onResume()
        // Una nueva a la que al final no se le puso foto no se queda.
        val l = Galeria.lista(this)
        if (l.size > 1) {
            val vacias = l.filter { !Profundidad.fondo(this, it).exists() }
            vacias.take(if (vacias.size == l.size) l.size - 1 else vacias.size).forEach { Galeria.borrar(this, it) }
        }
        recienHecha?.let { if (it in Galeria.lista(this)) Galeria.elegir(this, it) }
        recienHecha = null
        Galeria.revisar(this)
        pintar()
    }

    override fun onDestroy() {
        hilo.shutdownNow()
        super.onDestroy()
    }

    private fun pintar() {
        val x = scroll.scrollX
        fila.removeAllViews()
        val dm = resources.displayMetrics
        val ancho = (dm.widthPixels * 0.6f).toInt()
        val alto = ancho * maxOf(dm.heightPixels, dm.widthPixels) / minOf(dm.heightPixels, dm.widthPixels)
        val ids = Galeria.lista(this)
        val puesta = Galeria.puesta(this)
        for (id in ids) fila.addView(tarjeta(id, id == puesta, ancho, alto, ids.size > 1), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(18) })
        if (ids.size < Galeria.MAX && Profundidad.fondo(this, ids.first()).exists()) fila.addView(mas(ancho, alto))
        if (primeraVez) {
            primeraVez = false
            val i = ids.indexOf(puesta).coerceAtLeast(0)
            fila.post { scroll.scrollTo(i * (ancho + dp(18)) + dp(28) + ancho / 2 - scroll.width / 2, 0) }
        } else {
            fila.post { scroll.scrollTo(x, 0) }
        }
    }

    private fun recortar(v: View) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, o: Outline) = o.setRoundRect(0, 0, view.width, view.height, dp(24).toFloat())
        }
        v.clipToOutline = true
    }

    private fun tarjeta(id: String, usada: Boolean, ancho: Int, alto: Int, quitable: Boolean): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val v = VistaProfundidad(this).apply {
            estilo = Profundidad.estilo(this@GaleriaActivity, id)
            botones = (0..1).map { lado ->
                val a = Botones.leer(this@GaleriaActivity, lado, id)
                if (a == Botones.NADA) null else VistaProfundidad.Boton(Botones.icono(this@GaleriaActivity, a), Botones.esGlifo(a))
            }
            contentDescription = if (usada) "Pantalla de bloqueo en uso" else "Usar esta pantalla de bloqueo"
        }
        recortar(v)
        val marco = FrameLayout(this).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setStroke(dp(3), if (usada) blanco else Color.TRANSPARENT)
            }
            addView(v, FrameLayout.LayoutParams(-1, -1))
        }
        v.setOnClickListener { usar(id) }
        c.addView(marco, LinearLayout.LayoutParams(ancho, alto))
        val hayFoto = Profundidad.fondo(this, id).exists()
        c.addView(TextView(this).apply {
            text = if (!hayFoto) "Elige una foto" else if (usada) "✓ En uso" else ""
            gravity = Gravity.CENTER
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(8), 0, 0)
        })
        c.addView(TextView(this).apply {
            text = Momentos.describir(Galeria.momento(this@GaleriaActivity, id), "Sin horario")
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(8))
        }, LinearLayout.LayoutParams(ancho, -2))
        c.addView(pildora("Personalizar", true) { personalizar(id) })
        val abajo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        abajo.addView(pildora("Cuándo sale", false) { cuando(id) })
        if (quitable) abajo.addView(pildora("Quitar", false) { quitar(id) }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
        c.addView(abajo, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        if (hayFoto) cargar(id, ancho, v)
        return c
    }

    /** La foto y el recorte, reducidos a lo que ocupa la tarjeta, en segundo plano. */
    private fun cargar(id: String, ancho: Int, v: VistaProfundidad) {
        val app = applicationContext
        hilo.execute {
            val f = Profundidad.fondo(app, id).path
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f, o)
            var k = 1
            while (minOf(o.outWidth, o.outHeight) / (k * 2) >= ancho) k *= 2
            fun leer(ruta: String): Bitmap? = BitmapFactory.decodeFile(ruta, BitmapFactory.Options().apply { inSampleSize = k })
            val foto = leer(f)
            val s = Profundidad.sujeto(app, id).takeIf { it.exists() }?.let { leer(it.path) }
            val piezas = WidgetsBloqueo.leer(app, WidgetsBloqueo.elegidos(app, id))
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                v.fondo = foto
                v.sujeto = s
                v.piezas = piezas
            }
        }
    }

    private fun mas(ancho: Int, alto: Int): View = TextView(this).apply {
        text = "+\nNueva"
        setTextColor(blanco)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            setColor(0x22FFFFFF)
            cornerRadius = dp(28).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(ancho * 2 / 3, alto * 2 / 3)
        setOnClickListener {
            Galeria.nueva(this@GaleriaActivity)?.let {
                recienHecha = it
                personalizar(it)
            }
        }
    }

    private fun usar(id: String) {
        if (!Profundidad.fondo(this, id).exists()) {
            personalizar(id)
            return
        }
        Galeria.elegir(this, id)
        val texto = when {
            !Profundidad.encendida(this) -> "Elegida. Para que salga al bloquear: Personalizar › ⋯ › «Usarla como pantalla de bloqueo»"
            Galeria.puesta(this) == id -> "Esta es ahora tu pantalla de bloqueo"
            Galeria.momento(this, id) !is Momento.Siempre -> "Esta sale sola en su momento. Para usarla siempre, quítale el horario"
            else -> "Elegida. Saldrá cuando termine el momento de la que está en uso"
        }
        Toast.makeText(this, texto, Toast.LENGTH_LONG).show()
        pintar()
    }

    private fun personalizar(id: String) {
        Galeria.fijar(this, id)
        startActivity(Intent(this, EditorProfundidadActivity::class.java))
    }

    private fun cuando(id: String) {
        Momentos.elegir(this, "Cuándo sale sola", Galeria.momento(this, id), "Sin horario (cuando la elija)") { m ->
            Galeria.ponerMomento(this, id, m)
            pintar()
        }
    }

    private fun quitar(id: String) {
        AlertDialog.Builder(this)
            .setTitle("Quitar esta pantalla de bloqueo")
            .setMessage("Se borran su recorte y sus ajustes. La foto de tu galería no se toca.")
            .setPositiveButton("Quitar") { _, _ ->
                Galeria.borrar(this, id)
                pintar()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun pildora(texto: String, marcada: Boolean, alTocar: () -> Unit) = TextView(this).apply {
        text = texto
        setTextColor(if (marcada) 0xFF111111.toInt() else blanco)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = GradientDrawable().apply {
            setColor(if (marcada) blanco else 0x33FFFFFF)
            cornerRadius = dp(20).toFloat()
        }
        layoutParams = ViewGroup.LayoutParams(-2, -2)
        setOnClickListener { alTocar() }
    }
}
