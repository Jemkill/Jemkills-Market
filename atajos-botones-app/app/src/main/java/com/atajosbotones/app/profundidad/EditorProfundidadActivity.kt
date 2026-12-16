package com.atajosbotones.app.profundidad

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.atajosbotones.app.R
import com.atajosbotones.app.lanzadera.Pantalla
import com.atajosbotones.app.lanzadera.dp
import com.atajosbotones.app.lanzadera.dpf

/**
 * Editor del efecto profundidad: elegir la foto (se recorta el sujeto), encuadrarla arrastrando en la vista
 * previa, el reloj (tamaño, alargar, altura, fuente, grosor, color, fecha), encender la pantalla de bloqueo y probarla.
 */
class EditorProfundidadActivity : Pantalla() {
    override val titulo = "Efecto profundidad"

    private var vista: VistaProfundidad? = null
    private var espera: AlertDialog? = null

    private val colores = listOf(
        "Blanco" to 0xFFFFFFFF.toInt(),
        "Crema" to 0xFFFFF1D6.toInt(),
        "Negro" to 0xFF111111.toInt(),
        "Naranja" to 0xFFF57C00.toInt(),
        "Rojo" to 0xFFE53935.toInt(),
        "Rosa" to 0xFFF48FB1.toInt(),
        "Azul claro" to 0xFF90CAF9.toInt(),
        "Verde menta" to 0xFFA5D6A7.toInt(),
    )

    /** Tamaño real de la pantalla en vertical, para que la vista previa tenga su misma forma. */
    private fun pantalla(): Pair<Int, Int> {
        val (a, b) = if (Build.VERSION.SDK_INT >= 30) {
            val r = windowManager.maximumWindowMetrics.bounds
            r.width() to r.height()
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
        return minOf(a, b) to maxOf(a, b)
    }

    override fun construir() {
        val e = Profundidad.estilo(this)
        val (f, s) = Profundidad.capas(this)
        val hayFoto = f != null

        // Vista previa con la forma de la pantalla.
        val (pw, ph) = pantalla()
        val alto = dp(430)
        val ancho = (alto * pw.toFloat() / ph).toInt()
        val marco = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(0xFF000000.toInt())
                cornerRadius = dpf(28f)
            }
            clipToOutline = true
        }
        val v = VistaProfundidad(this).apply {
            fondo = f
            sujeto = s
            estilo = e
        }
        vista = v
        marco.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (!hayFoto) {
            marco.addView(TextView(this).apply {
                text = "Elige una foto"
                setTextColor(0xFFFFFFFF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } else {
            arrastrable(v)
        }
        contenido.addView(marco, LinearLayout.LayoutParams(ancho, alto).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(8)
        })
        if (hayFoto) {
            nota(
                if (s != null) "Arrastra la foto para encuadrarla." else
                    "Esta foto no tiene recorte (no se encontró a nadie): el reloj va encima de todo.",
            )
        }

        seccion(null)
        fila(
            if (hayFoto) "Cambiar la foto" else "Elegir una foto",
            "De la galería. El móvil recorta a la persona, animal u objeto (sin internet)",
            R.drawable.ic_widgets,
        ) { elegirFoto() }

        if (hayFoto && s == null) {
            fila("Volver a recortar", "Por si la primera vez no salió (el recortador se estaba descargando)") { reintentar() }
        }
        if (hayFoto) {
            val sw = Switch(this).apply {
                isChecked = Profundidad.encendida(this@EditorProfundidadActivity)
                isClickable = false
            }
            fila("Usarla como pantalla de bloqueo", "Sale al apagar la pantalla. Desliza hacia arriba o usa la huella para desbloquear", fin = sw) {
                sw.isChecked = !sw.isChecked
                Profundidad.encender(this, sw.isChecked)
            }
            fila("Probar", "Se ve como al encender la pantalla; desliza hacia arriba para salir") { Profundidad.abrir(this) }
            fila(
                "Poner la foto de fondo de bloqueo de HyperOS",
                "Sin reloj ni recorte: es la que se ve un instante antes de que salga la de Catapult",
            ) { ponerFondoSistema() }

            seccion("Reloj (se mantiene aunque cambies la foto)")
            deslizador("Tamaño", e.tamano, 0.18f, 0.5f) { guardar { copy(tamano = it) } }
            deslizador("Alargar", e.estirar, 1f, 3f) { guardar { copy(estirar = it) } }
            deslizador("Altura", e.altura, 0.1f, 0.7f) { guardar { copy(altura = it) } }
            val fuentes = Fuentes.lista.map { it.nombre }
            val fuente = e.fuente.coerceIn(0, fuentes.size - 1)
            fila("Fuente", fuentes[fuente]) {
                AlertDialog.Builder(this)
                    .setTitle("Fuente del reloj")
                    .setSingleChoiceItems(fuentes.toTypedArray(), fuente) { d, i ->
                        guardar { copy(fuente = i) }
                        d.dismiss()
                        pintar()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            val grosores = Fuentes.pesos.map { it.first }
            val grosor = e.grosor.coerceIn(0, grosores.size - 1)
            fila("Grosor", grosores[grosor]) {
                AlertDialog.Builder(this)
                    .setTitle("Grosor del reloj")
                    .setSingleChoiceItems(grosores.toTypedArray(), grosor) { d, i ->
                        guardar { copy(grosor = i) }
                        d.dismiss()
                        pintar()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            val actual = colores.indexOfFirst { it.second == e.color }
            fila("Color", if (actual >= 0) colores[actual].first else "Propio") {
                AlertDialog.Builder(this)
                    .setTitle("Color del reloj")
                    .setSingleChoiceItems(colores.map { it.first }.toTypedArray(), actual) { d, i ->
                        guardar { copy(color = colores[i].second) }
                        d.dismiss()
                        pintar()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
            val swFecha = Switch(this).apply {
                isChecked = e.fecha
                isClickable = false
            }
            fila("Fecha encima del reloj", null, fin = swFecha) {
                swFecha.isChecked = !swFecha.isChecked
                guardar { copy(fecha = swFecha.isChecked) }
            }
        }
        nota(
            "La pantalla de bloqueo de HyperOS sigue debajo: el PIN y la huella son los suyos. Las llamadas, " +
                "las alarmas y el modo reposo salen por encima.",
        )
    }

    /** Cambia el estilo, lo guarda y repinta la vista previa (sin reconstruir la pantalla). */
    private fun guardar(cambio: Profundidad.Estilo.() -> Profundidad.Estilo) {
        val nuevo = Profundidad.estilo(this).cambio()
        Profundidad.guardar(this, nuevo)
        vista?.estilo = nuevo
    }

    private fun deslizador(titulo: String, valor: Float, min: Float, max: Float, alCambiar: (Float) -> Unit) {
        val barra = SeekBar(this).apply {
            this.max = 1000
            progress = (((valor - min) / (max - min)) * 1000).toInt().coerceIn(0, 1000)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar, p: Int, delUsuario: Boolean) {
                    if (delUsuario) alCambiar(min + (max - min) * p / 1000f)
                }
                override fun onStartTrackingTouch(b: SeekBar) {}
                override fun onStopTrackingTouch(b: SeekBar) {}
            })
        }
        fila(titulo, null, fin = barra).also {
            barra.layoutParams = LinearLayout.LayoutParams(dp(190), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun arrastrable(v: VistaProfundidad) {
        var x0 = 0f
        var y0 = 0f
        v.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.x
                    y0 = ev.y
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    v.arrastrar(ev.x - x0, ev.y - y0)
                    x0 = ev.x
                    y0 = ev.y
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    Profundidad.guardar(this, v.estilo)
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            true
        }
    }

    // --- Foto ---

    private fun elegirFoto() {
        val i = if (Build.VERSION.SDK_INT >= 33) {
            Intent(MediaStore.ACTION_PICK_IMAGES)
        } else {
            Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            startActivityForResult(i, FOTO)
        } catch (_: Exception) {
            Toast.makeText(this, "No hay galería para elegir la foto", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != FOTO || resultCode != RESULT_OK || uri == null) return
        val dialogo = AlertDialog.Builder(this)
            .setMessage("Preparando la foto…")
            .setCancelable(false)
            .show()
        espera = dialogo
        // Foto nueva: encuadre centrado.
        Profundidad.guardar(this, Profundidad.estilo(this).copy(ox = 0.5f, oy = 0.5f))
        Profundidad.importar(this, uri, avance = { dialogo.setMessage(it) }) { error ->
            if (isDestroyed) return@importar
            dialogo.dismiss()
            espera = null
            if (error != null) {
                AlertDialog.Builder(this).setMessage(error).setPositiveButton("Vale", null).show()
            }
            pintar()
        }
    }

    private fun reintentar() {
        val dialogo = AlertDialog.Builder(this).setMessage("Recortando…").setCancelable(false).show()
        espera = dialogo
        Profundidad.recortarOtraVez(this, avance = { dialogo.setMessage(it) }) { error ->
            if (isDestroyed) return@recortarOtraVez
            dialogo.dismiss()
            espera = null
            if (error != null) AlertDialog.Builder(this).setMessage(error).setPositiveButton("Vale", null).show()
            pintar()
        }
    }

    override fun onDestroy() {
        espera?.dismiss()
        super.onDestroy()
    }

    /** La foto (con el mismo encuadre, sin reloj ni recorte) como fondo de bloqueo del sistema. */
    private fun ponerFondoSistema() {
        val f = Profundidad.capas(this).first ?: return
        val e = Profundidad.estilo(this)
        val (w, h) = pantalla()
        Thread {
            val ok = try {
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val k = maxOf(w / f.width.toFloat(), h / f.height.toFloat())
                val m = Matrix().apply {
                    setScale(k, k)
                    postTranslate((w - f.width * k) * e.ox, (h - f.height * k) * e.oy)
                }
                Canvas(out).drawBitmap(f, m, Paint(Paint.FILTER_BITMAP_FLAG))
                WallpaperManager.getInstance(this).setBitmap(out, null, true, WallpaperManager.FLAG_LOCK)
                true
            } catch (_: Exception) {
                false
            }
            runOnUiThread {
                Toast.makeText(
                    this,
                    if (ok) "Puesta de fondo de bloqueo" else "HyperOS no ha dejado cambiar el fondo de bloqueo",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }.start()
    }

    private companion object {
        const val FOTO = 61
    }
}
