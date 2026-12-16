package com.atajosbotones.app.lanzadera

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.LruCache
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.atajosbotones.app.buscador.normalizar
import java.util.concurrent.Executors

/**
 * Cambiar el icono de una sola app eligiéndolo de cualquier paquete de iconos instalado. Los paquetes
 * traen miles de dibujos: solo se cargan los que se ven, pequeños, y se sueltan al salir.
 */
class ElegirIconoActivity : Pantalla() {

    companion object {
        const val CLAVE = "clave"
        private const val GALERIA = 41
    }

    override val titulo = "Cambiar icono"
    override fun usaScroll() = false
    override fun construir() {}

    private lateinit var clave: String
    private var paquete: PaqueteIconos? = null
    private var todos: List<String> = emptyList()
    private var filtrados: List<String> = emptyList()
    private val hilo = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(k: String, b: Bitmap) = b.byteCount
    }
    private var generacion = 0
    private val lado by lazy { dp(48) }
    private lateinit var lista: RecyclerView
    private lateinit var aviso: TextView
    private lateinit var busqueda: EditText
    private lateinit var chips: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clave = intent.getStringExtra(CLAVE) ?: run { finish(); return }
        val e = Elemento.de(clave) as? Elemento.App ?: run { finish(); return }
        val nombreApp = Apps.etiqueta(e.cn)

        contenido.addView(TextView(this).apply {
            text = titulo
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            setPadding(dp(24), dp(40), dp(24), 0)
        })
        contenido.addView(TextView(this).apply {
            text = nombreApp
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(24), 0, dp(24), dp(12))
        })

        // Una imagen de la galería, encuadrada como en la sección Iconos de Catapult.
        contenido.addView(TextView(this).apply {
            text = "Imagen de la galería…"
            setTextColor(col.acento)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(24), dp(8), dp(24), dp(8))
            setOnClickListener { abrirGaleria() }
        })

        // Volver al icono normal.
        contenido.addView(TextView(this).apply {
            text = "Usar el icono normal"
            setTextColor(col.acento)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(24), dp(8), dp(24), dp(12))
            setOnClickListener {
                quitarAnterior()
                Ajustes.sp(this@ElegirIconoActivity).edit().remove(Ajustes.ICONO + clave).apply()
                aplicar()
            }
        })

        // Paquetes instalados, como fichas.
        chips = LinearLayout(this).apply { setPadding(dp(16), 0, dp(16), dp(8)) }
        contenido.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        })

        busqueda = EditText(this).apply {
            hint = "Buscar icono"
            setTextColor(col.texto)
            setHintTextColor(col.textoSec)
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            background = GradientDrawable().apply {
                setColor(col.campo)
                cornerRadius = dpf(24f)
            }
            setPadding(dp(20), 0, dp(20), 0)
            setText(normalizar(nombreApp).split(' ').firstOrNull() ?: "")
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filtrar()
            })
        }
        contenido.addView(busqueda, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).apply {
            setMargins(dp(16), dp(4), dp(16), dp(8))
        })

        aviso = TextView(this).apply {
            setTextColor(col.textoSec)
            setPadding(dp(24), dp(16), dp(24), dp(16))
            visibility = View.GONE
        }
        contenido.addView(aviso)

        lista = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@ElegirIconoActivity, 5)
            setHasFixedSize(true)
            itemAnimator = null
            clipToPadding = false
            setPadding(dp(8), 0, dp(8), dp(16))
            adapter = Adaptador()
        }
        contenido.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val paquetes = PaqueteIconos.instalados(this)
        if (paquetes.isEmpty()) {
            aviso.text = "No tienes paquetes de iconos. Instala uno de Play Store (los compatibles con Nova o Lawnchair sirven)."
            aviso.visibility = View.VISIBLE
            aviso.setOnClickListener {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=icon pack")))
                } catch (_: Exception) {
                }
            }
            busqueda.visibility = View.GONE
            return
        }
        val preferido = Ajustes.s(this, Ajustes.PAQUETE_ICONOS).takeIf { p -> paquetes.any { it.first == p } } ?: paquetes.first().first
        paquetes.forEach { (p, nombre) ->
            chips.addView(TextView(this).apply {
                text = nombre
                tag = p
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                setOnClickListener { elegirPaquete(p) }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        elegirPaquete(preferido)
    }

    override fun onDestroy() {
        hilo.shutdownNow()
        cache.evictAll()
        PaqueteIconos.soltarOtros()
        super.onDestroy()
    }

    private fun elegirPaquete(p: String) {
        for (i in 0 until chips.childCount) {
            val t = chips.getChildAt(i) as TextView
            val sel = t.tag == p
            t.setTextColor(if (sel) col.textoOn else col.texto)
            t.background = GradientDrawable().apply {
                setColor(if (sel) col.mosaicoOn else col.campo)
                cornerRadius = dpf(18f)
            }
        }
        val gen = ++generacion
        cache.evictAll()
        aviso.text = "Cargando…"
        aviso.visibility = View.VISIBLE
        hilo.execute {
            val pi = PaqueteIconos.de(this, p)
            val nombres = pi?.nombres() ?: emptyList()
            principal.post {
                if (gen != generacion || isDestroyed) return@post
                paquete = pi
                todos = nombres
                filtrar()
            }
        }
    }

    private fun filtrar() {
        val q = normalizar(busqueda.text.toString()).replace(" ", "")
        filtrados = if (q.isEmpty()) todos else todos.filter { normalizar(it).replace("_", "").contains(q) }
        aviso.visibility = if (filtrados.isEmpty()) View.VISIBLE else View.GONE
        aviso.text = if (todos.isEmpty()) "Este paquete no trae lista de iconos" else "Ningún icono con ese nombre"
        lista.adapter?.notifyDataSetChanged()
    }

    private fun abrirGaleria() {
        val i = if (android.os.Build.VERSION.SDK_INT >= 33) {
            Intent(android.provider.MediaStore.ACTION_PICK_IMAGES)
        } else {
            Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            startActivityForResult(i, GALERIA)
        } catch (_: Exception) {
            android.widget.Toast.makeText(this, "No hay galería para elegir la imagen", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(peticion: Int, resultado: Int, datos: Intent?) {
        super.onActivityResult(peticion, resultado, datos)
        if (peticion != GALERIA || resultado != RESULT_OK) return
        val uri = datos?.data ?: return
        val origen = com.atajosbotones.app.iconos.Iconos.leerImagen(this, uri) ?: run {
            android.widget.Toast.makeText(this, "No se ha podido leer la imagen", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        IconoGaleria.encuadrar(this, col, origen) { icono ->
            quitarAnterior()
            Ajustes.poner(this, Ajustes.ICONO + clave, IconoGaleria.guardar(this, clave, icono))
            aplicar()
        }
    }

    /** Si el icono anterior era una imagen de la galería, se borra su archivo. */
    private fun quitarAnterior() {
        IconoGaleria.borrar(this, Ajustes.s(this, Ajustes.ICONO + clave))
    }

    private fun aplicar() {
        Ajustes.cambios++
        Iconos.olvidar(clave)
        Apps.avisar()
        finish()
    }

    private inner class Adaptador : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = filtrados.size

        override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
            val iv = ImageView(this@ElegirIconoActivity).apply {
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(72))
                setPadding(dp(12), dp(12), dp(12), dp(12))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            return object : RecyclerView.ViewHolder(iv) {}
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
            val iv = h.itemView as ImageView
            val nombre = filtrados[pos]
            val pi = paquete ?: return
            iv.tag = nombre
            iv.contentDescription = nombre
            val guardado = cache.get(nombre)
            iv.setImageBitmap(guardado)
            if (guardado == null) {
                val gen = generacion
                hilo.execute {
                    if (gen != generacion) return@execute
                    val b = pi.dibujo(nombre)?.let { PaqueteIconos.aBitmap(it, lado) } ?: return@execute
                    cache.put(nombre, b)
                    principal.post { if (iv.tag == nombre) iv.setImageBitmap(b) }
                }
            }
            iv.setOnClickListener {
                quitarAnterior()
                Ajustes.poner(this@ElegirIconoActivity, Ajustes.ICONO + clave, pi.paquete + "|" + nombre)
                aplicar()
            }
        }
    }
}
