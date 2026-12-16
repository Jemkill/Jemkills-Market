package com.atajosbotones.app.profundidad

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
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
                if (s != null) "Arrastra la foto para encuadrarla; con dos dedos, zoom (para poder bajar o subir al sujeto)." else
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
            deslizador("Zoom de la foto", e.zoom, 1f, 3f) { guardar { copy(zoom = it) } }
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
            deslizador("Alargar", e.estirar, 1f, 5f) { guardar { copy(estirar = it) } }
            deslizador("Ancho de las cifras", e.ancho, 0.4f, 1.5f) { guardar { copy(ancho = it) } }
            deslizador("Altura", e.altura, 0.1f, 0.7f) { guardar { copy(altura = it) } }
            // Solo las que hay en este móvil (las de HyperOS se leen del sistema).
            val posiciones = Fuentes.disponibles()
            val fuentes = posiciones.map { Fuentes.lista[it].nombre }
            val fuente = posiciones.indexOf(e.fuente).coerceAtLeast(0)
            fila("Fuente", fuentes[fuente]) {
                AlertDialog.Builder(this)
                    .setTitle("Fuente del reloj")
                    .setSingleChoiceItems(fuentes.toTypedArray(), fuente) { d, i ->
                        guardar { copy(fuente = posiciones[i]) }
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
            fila("Color", String.format("#%06X", e.color and 0xFFFFFF)) {
                // Arriba del todo, para ver el reloj encima del menú mientras se elige.
                scroll.smoothScrollTo(0, 0)
                SelectorColor.mostrar(
                    this, "Color del reloj", e.color,
                    alCambiar = { c -> guardar { copy(color = c) } },
                    alTerminar = { pintar() },
                )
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
    /** Arrastrar con un dedo mueve la foto; con dos, zoom. Se guarda al soltar. */
    private fun arrastrable(v: VistaProfundidad) {
        var x0 = 0f
        var y0 = 0f
        var dosDedos = false
        val zoom0 = floatArrayOf(1f)
        val escala = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                v.pellizcar(d.scaleFactor, d.focusX, d.focusY)
                return true
            }
        })
        v.setOnTouchListener { _, ev ->
            escala.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.x
                    y0 = ev.y
                    dosDedos = false
                    zoom0[0] = v.estilo.zoom
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                }
                // Con dos dedos no se arrastra (hasta soltar todos), para que el zoom no dé saltos.
                MotionEvent.ACTION_POINTER_DOWN -> dosDedos = true
                MotionEvent.ACTION_MOVE -> if (!dosDedos) {
                    v.arrastrar(ev.x - x0, ev.y - y0)
                    x0 = ev.x
                    y0 = ev.y
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    Profundidad.guardar(this, v.estilo)
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    // Para que el deslizador del zoom marque el nuevo.
                    if (v.estilo.zoom != zoom0[0]) pintar()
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
        Profundidad.guardar(this, Profundidad.estilo(this).copy(ox = 0.5f, oy = 0.5f, zoom = 1f))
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
                val m = Profundidad.matrizFoto(f, w, h, e)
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
