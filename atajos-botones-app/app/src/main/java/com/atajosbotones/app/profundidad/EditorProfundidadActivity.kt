package com.atajosbotones.app.profundidad

import com.atajosbotones.app.logica.atrasComoSiempre
import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.R
import com.atajosbotones.app.lanzadera.dp
import com.atajosbotones.app.tesela.datos.COLORES_SUGERIDOS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Editor de la pantalla de bloqueo, a imitación del de iOS: la pantalla de bloqueo a tamaño real y se toca lo que
 * se quiere cambiar.
 * - Tocar el **reloj** abre «Fuente y color» (fuente, grosor, color, tamaño, alargar, ancho, altura, fecha); con el
 *   panel abierto, arrastrar el reloj arriba o abajo lo alarga, como en iOS 26.
 * - Tocar un **botón de abajo** deja elegir qué hace ([Botones]).
 * - La foto se mueve con un dedo y se amplía con dos. Abajo: «Foto» (cambiarla, zoom, estilo, profundidad), el
 *   estilo actual y «⋯» (encenderla, probarla, ponerla de fondo de HyperOS).
 * - Los cambios se ven y se guardan al momento; «Cancelar» deja todo como estaba al entrar (salvo la foto).
 * Se abre desde el menú lateral de Catapult › «Pantalla de bloqueo».
 */
class EditorProfundidadActivity : Activity() {
    private lateinit var raiz: FrameLayout
    private lateinit var vista: VistaProfundidad
    private lateinit var barraArriba: LinearLayout
    private lateinit var barraAbajo: LinearLayout
    private lateinit var hueco: FrameLayout
    private lateinit var pastilla: TextView
    private var sinFoto: View? = null
    private var espera: AlertDialog? = null

    /** Lo que había al entrar, para «Cancelar». */
    private lateinit var inicial: Profundidad.Estilo

    /** La pantalla de bloqueo que se edita ([Galeria]). */
    private var mia = Galeria.PRIMERA
    private val botonesIniciales = arrayOf("", "")

    /** Panel abierto: "reloj", "foto", "mas" o null. */
    private var panel: String? = null
    private var scrollPanel = 0
    private var scrollFuentes = 0

    /** «Mover: Sujeto»: arrastrar y pellizcar mueven y cambian de tamaño solo al sujeto recortado. */
    private var moverSujeto = false

    private val blanco = 0xFFFFFFFF.toInt()
    private val gris = 0xB3FFFFFF.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        atrasComoSiempre()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        mia = Galeria.puesta(this)
        inicial = Profundidad.estilo(this)
        for (l in 0..1) botonesIniciales[l] = Botones.leer(this, l)

        raiz = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        vista = VistaProfundidad(this).apply {
            estilo = inicial
            marcarReloj = true
        }
        raiz.addView(vista, FrameLayout.LayoutParams(-1, -1))
        tactil()

        // Arriba: Cancelar · Foto · ⋯ · OK (abajo están los botones de la pantalla de bloqueo).
        barraArriba = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        barraArriba.addView(pildora("Cancelar", false) { cancelar() })
        barraArriba.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        barraArriba.addView(redondo(R.drawable.ic_widgets) { abrir("foto") })
        barraArriba.addView(View(this), LinearLayout.LayoutParams(dp(12), 1))
        barraArriba.addView(TextView(this).apply {
            text = "⋯"
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
            background = fondoCristal(dp(22).toFloat())
            setOnClickListener { abrir("mas") }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        barraArriba.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        barraArriba.addView(pildora("OK", true) { finish() })
        raiz.addView(barraArriba, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        // Abajo, entre los dos botones: el estilo de la foto, como en iOS.
        barraAbajo = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        pastilla = pildora("", false) { abrir("foto") }
        barraAbajo.addView(pastilla)
        raiz.addView(barraAbajo, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        // Hueco para el panel que sube desde abajo.
        hueco = FrameLayout(this)
        raiz.addView(hueco, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        ViewCompat.setOnApplyWindowInsetsListener(raiz) { _, ins ->
            val b = ins.getInsets(WindowInsetsCompat.Type.systemBars())
            barraArriba.setPadding(dp(14), b.top + dp(6), dp(14), dp(6))

            ins
        }
        // La pastilla del estilo, centrada a la altura de los botones de abajo ([VistaProfundidad.centroBoton]).
        vista.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            val cy = vista.centroBoton(0).second
            barraAbajo.post { barraAbajo.translationY = -(v.height - cy - barraAbajo.height / 2f) }
        }
        setContentView(raiz)
        verWidgets()
        cargar()
    }

    override fun onResume() {
        super.onResume()
        // Al apagar la pantalla puede haberse puesto otra (la de su horario): aquí se sigue con esta.
        if (Galeria.puesta(this) != mia && mia in Galeria.lista(this)) Galeria.fijar(this, mia)
        ponerBotones()
        vista.invalidate()
    }

    override fun onDestroy() {
        espera?.dismiss()
        super.onDestroy()
    }

    /** Atrás: cierra el panel abierto o sale guardando (como «OK»). */
    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (panel != null) cerrarPanel() else super.onBackPressed()
    }

    // ---------------------------------------------------------------- foto y estado

    private fun cargar() {
        val (f, s) = Profundidad.capas(this)
        vista.fondo = f
        vista.sujeto = s
        vista.estilo = Profundidad.estilo(this)
        sinFoto?.let { raiz.removeView(it) }
        sinFoto = null
        if (f == null) {
            val b = pildora("Elegir una foto", true) { elegirFoto() }
            sinFoto = b
            raiz.addView(b, 1, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        rotular()
        ponerBotones()
    }

    private fun rotular() {
        pastilla.text = Profundidad.FILTROS.getOrElse(vista.estilo.filtro) { "Natural" } + "  ·  Estilo"
    }

    private fun ponerBotones() {
        vista.botones = (0..1).map { l ->
            val a = Botones.leer(this, l)
            // En el editor siempre se ven los dos, para poder tocarlos (vacío = «+»).
            if (a == Botones.NADA) {
                VistaProfundidad.Boton(ContextCompat.getDrawable(this, R.drawable.bloqueo_mas)?.mutate(), true)
            } else {
                VistaProfundidad.Boton(Botones.icono(this, a), Botones.esGlifo(a))
            }
        }
    }

    private fun guardar(cambio: Profundidad.Estilo.() -> Profundidad.Estilo) {
        val nuevo = Profundidad.estilo(this).cambio()
        Profundidad.guardar(this, nuevo)
        vista.estilo = nuevo
        rotular()
    }

    private fun cancelar() {
        Profundidad.guardar(this, inicial)
        for (l in 0..1) Botones.guardar(this, l, botonesIniciales[l])
        finish()
    }

    // ---------------------------------------------------------------- gestos en la vista

    private fun tactil() {
        val tope = ViewConfiguration.get(this).scaledTouchSlop
        var x0 = 0f
        var y0 = 0f
        var xi = 0f
        var yi = 0f
        var t0 = 0L
        var dosDedos = false
        var moviendo = false
        var alargando = false
        val escala = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                if (vista.fondo == null) return true
                if (moverSujeto) vista.escalarSujeto(d.scaleFactor) else vista.pellizcar(d.scaleFactor, d.focusX, d.focusY)
                return true
            }
        })
        vista.setOnTouchListener { _, ev ->
            escala.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.x; y0 = ev.y; xi = ev.x; yi = ev.y
                    t0 = ev.eventTime
                    dosDedos = false
                    moviendo = false
                    // Con «Fuente y color» abierto, arrastrar el reloj lo alarga (como en iOS 26).
                    alargando = panel == "reloj" && vista.zonaReloj.contains(ev.x, ev.y)
                }
                MotionEvent.ACTION_POINTER_DOWN -> dosDedos = true
                MotionEvent.ACTION_MOVE -> {
                    if (!moviendo && (Math.abs(ev.x - xi) > tope || Math.abs(ev.y - yi) > tope)) moviendo = true
                    if (moviendo && !dosDedos) {
                        if (alargando) {
                            // Hacia arriba alarga, hacia abajo encoge.
                            val e = vista.estilo
                            val k = (e.estirar + (y0 - ev.y) / (vista.height * 0.12f)).coerceIn(1f, 5f)
                            vista.estilo = e.copy(estirar = k)
                        } else if (vista.fondo != null) {
                            if (moverSujeto) vista.moverSujeto(ev.x - x0, ev.y - y0) else vista.arrastrar(ev.x - x0, ev.y - y0)
                        }
                    }
                    x0 = ev.x; y0 = ev.y
                }
                MotionEvent.ACTION_UP -> {
                    if (!moviendo && !dosDedos && ev.eventTime - t0 < 400) {
                        tocar(ev.x, ev.y)
                    } else {
                        Profundidad.guardar(this, vista.estilo)
                        // Para que los deslizadores del panel marquen lo nuevo.
                        panel?.takeIf { it != "mas" }?.let { abrir(it) }
                    }
                }
                MotionEvent.ACTION_CANCEL -> Profundidad.guardar(this, vista.estilo)
            }
            true
        }
    }

    private fun tocar(x: Float, y: Float) {
        val lado = vista.botonEn(x, y)
        when {
            lado >= 0 -> elegirBoton(lado)
            vista.zonaReloj.contains(x, y) -> abrir("reloj")
            vista.zonaWidgets.contains(x, y) -> abrir("widgets")
            panel != null -> cerrarPanel()
        }
    }

    // ---------------------------------------------------------------- paneles

    private fun cerrarPanel() {
        panel = null
        moverSujeto = false
        hueco.removeAllViews()
        barraAbajo.visibility = View.VISIBLE
    }

    private fun abrir(cual: String) {
        val mismo = panel == cual
        if (cual != "foto") moverSujeto = false
        val anterior = hueco.getChildAt(0) as? ScrollView
        scrollPanel = if (mismo) anterior?.scrollY ?: 0 else 0
        if (!mismo) scrollFuentes = 0
        panel = cual
        hueco.removeAllViews()
        barraAbajo.visibility = View.INVISIBLE
        val cont = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(16) + (ViewCompat.getRootWindowInsets(raiz)
                ?.getInsets(WindowInsetsCompat.Type.systemBars())?.bottom ?: 0))
        }
        // Asa y título, como las hojas de iOS.
        cont.addView(View(this).apply {
            background = GradientDrawable().apply {
                setColor(0x66FFFFFF)
                cornerRadius = dp(3).toFloat()
            }
        }, LinearLayout.LayoutParams(dp(36), dp(5)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(10)
        })
        val cab = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        cab.addView(TextView(this).apply {
            text = when (cual) {
                "reloj" -> "Fuente y color"
                "foto" -> "Foto"
                "widgets" -> "Widgets"
                else -> "Pantalla de bloqueo"
            }
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        cab.addView(TextView(this).apply {
            text = "✕"
            setTextColor(blanco)
            gravity = Gravity.CENTER
            background = fondoCristal(dp(15).toFloat())
            setOnClickListener { cerrarPanel() }
        }, LinearLayout.LayoutParams(dp(30), dp(30)))
        cont.addView(cab, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        when (cual) {
            "reloj" -> panelReloj(cont)
            "foto" -> panelFoto(cont)
            "widgets" -> panelWidgets(cont)
            else -> panelMas(cont)
        }
        val sc = ScrollView(this).apply {
            background = GradientDrawable().apply {
                setColor(0xF2202024.toInt())
                val r = dp(22).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            addView(cont)
            isVerticalScrollBarEnabled = false
        }
        // Que se siga viendo el reloj encima: como mucho, algo menos de la mitad de la pantalla.
        val alto = (resources.displayMetrics.heightPixels * 0.46f).toInt()
        hueco.addView(sc, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        sc.post {
            if (sc.height > alto) sc.layoutParams = FrameLayout.LayoutParams(-1, alto, Gravity.BOTTOM)
            sc.post { sc.scrollTo(0, scrollPanel) }
        }
    }

    private fun panelReloj(c: LinearLayout) {
        val e = Profundidad.estilo(this)
        // Fuentes: un «12» en cada una, como en iOS.
        val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val hs = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(fila)
        }
        for (i in Fuentes.disponibles()) {
            val f = Fuentes.lista[i]
            val sel = i == e.fuente
            val celda = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(if (sel) 0x40FFFFFF else 0x1FFFFFFF)
                    cornerRadius = dp(14).toFloat()
                    if (sel) setStroke(dp(2), blanco)
                }
                setOnClickListener {
                    scrollFuentes = hs.scrollX
                    guardar { copy(fuente = i) }
                    abrir("reloj")
                }
            }
            celda.addView(TextView(this).apply {
                text = "12"
                setTextColor(blanco)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
                typeface = Fuentes.variable(
                    this@EditorProfundidadActivity, i, Fuentes.peso(e.grosor), null,
                    f.hght?.let { it.first + (it.second - it.first) * 0.4f },
                )
                includeFontPadding = false
                gravity = Gravity.CENTER
            })
            celda.addView(TextView(this).apply {
                text = f.nombre.substringBefore(" ·").substringBefore(" (")
                setTextColor(gris)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                maxLines = 1
                gravity = Gravity.CENTER
            })
            fila.addView(celda, LinearLayout.LayoutParams(dp(84), dp(84)).apply { marginEnd = dp(8) })
        }
        c.addView(hs)
        hs.post { hs.scrollTo(scrollFuentes, 0) }

        deslizador(c, "Grosor", e.grosor.toFloat(), 0f, (Fuentes.pesos.size - 1).toFloat(), pasos = Fuentes.pesos.size - 1) {
            guardar { copy(grosor = Math.round(it)) }
        }

        // Colores, como la fila de iOS; el del arcoíris abre el menú completo (el de Tesela).
        etiqueta(c, "Color")
        val colores = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        colores.addView(TextView(this).apply {
            text = "+"
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFFF44336.toInt(), 0xFFFFEB3B.toInt(), 0xFF4CAF50.toInt(), 0xFF2196F3.toInt(), 0xFF9C27B0.toInt()),
            ).apply { shape = GradientDrawable.OVAL }
            setOnClickListener {
                SelectorColor.mostrar(
                    this@EditorProfundidadActivity, "Color del reloj", Profundidad.estilo(this@EditorProfundidadActivity).color,
                    alCambiar = { col -> guardar { copy(color = col) } },
                    alTerminar = { abrir("reloj") },
                )
            }
        }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(8) })
        val sugeridos = listOf(
            0xFFFFFFFF, 0xFFFFF1D6, 0xFFF57C00, 0xFFFF8A65, 0xFFF44336, 0xFFF48FB1,
            0xFF9C27B0, 0xFF3F51B5, 0xFF90CAF9, 0xFF4CAF50, 0xFFFFEB3B, 0xFF111111,
        ).map { it.toInt() }
        for (col in sugeridos) {
            colores.addView(circulo(col, (e.color or 0xFF000000.toInt()) == col) {
                guardar { copy(color = col) }
                abrir("reloj")
            })
        }
        c.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(colores)
        })

        deslizador(c, "Tamaño", e.tamano, 0.18f, 0.5f) { guardar { copy(tamano = it) } }
        deslizador(c, "Alargar (o arrastra el reloj hacia arriba)", e.estirar, 1f, 5f) { guardar { copy(estirar = it) } }
        deslizador(c, "Ancho de las cifras", e.ancho, 0.4f, 1.5f) { guardar { copy(ancho = it) } }
        deslizador(c, "Altura en la pantalla", e.altura, 0.1f, 0.7f) { guardar { copy(altura = it) } }
        interruptor(c, "Fecha encima del reloj", e.fecha) { si -> guardar { copy(fecha = si) } }
    }

    private fun panelFoto(c: LinearLayout) {
        val e = Profundidad.estilo(this)
        val (f, s) = Profundidad.capas(this)
        boton(c, if (f == null) "Elegir una foto" else "Cambiar la foto") { elegirFoto() }
        if (f != null && s == null) boton(c, "Volver a recortar al sujeto") { reintentar() }
        if (f == null) return
        etiqueta(c, "Estilo")
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Profundidad.FILTROS.forEachIndexed { i, n ->
            chips.addView(pildora(n, i == e.filtro) {
                guardar { copy(filtro = i) }
                abrir("foto")
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        c.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        })
        if (e.filtro >= 2) {
            etiqueta(c, "Tono")
            val tonos = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in COLORES_SUGERIDOS.drop(6)) {
                tonos.addView(circulo(col, (e.tinte or 0xFF000000.toInt()) == (col or 0xFF000000.toInt())) {
                    guardar { copy(tinte = col) }
                    abrir("foto")
                })
            }
            c.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(tonos)
            })
        }
        if (s != null && e.profundidad) {
            etiqueta(c, "Al arrastrar o pellizcar, mover…")
            val modos = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("La foto", "El sujeto").forEachIndexed { i, n ->
                modos.addView(pildora(n, (i == 1) == moverSujeto) {
                    moverSujeto = i == 1
                    abrir("foto")
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
            }
            c.addView(modos)
            deslizador(
                c, "Tamaño del sujeto (el que tapa el reloj)", e.sujetoTam, VistaProfundidad.SUJETO_MIN, VistaProfundidad.SUJETO_MAX,
                alSoltar = { abrir("foto") },
            ) { guardar { copy(sujetoTam = it) } }
            if (Profundidad.sujetoSuelto(e)) {
                nota(c, "Con el sujeto movido o de otro tamaño, el fondo es la foto difuminada o un color (en la foto el sujeto ya está, y saldría dos veces).")
                boton(c, "Volver a ponerlo como en la foto") {
                    guardar { copy(sujetoTam = 1f, sujetoX = 0f, sujetoY = 0f) }
                    moverSujeto = false
                    abrir("foto")
                }
            }
        }
        // Por debajo de 1, la foto queda más pequeña que la pantalla y el resto se rellena.
        deslizador(
            c, "Tamaño de la foto (o pellizca la foto)", e.zoom, Profundidad.ZOOM_MIN, 3f,
            // Al soltar, para que salgan (o se quiten) las opciones del relleno.
            alSoltar = { abrir("foto") },
        ) { guardar { copy(zoom = it) } }
        if (e.zoom < 1f || (s != null && e.profundidad && Profundidad.sujetoSuelto(e))) {
            etiqueta(c, "Relleno del fondo")
            val ops = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Foto difuminada", "Color").forEachIndexed { i, n ->
                ops.addView(pildora(n, i == e.relleno) {
                    guardar { copy(relleno = i) }
                    abrir("foto")
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
            }
            c.addView(ops)
            if (e.relleno == 1) {
                val cols = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(10), 0, 0)
                }
                for (col in COLORES_SUGERIDOS) {
                    cols.addView(circulo(col, (e.colorRelleno or 0xFF000000.toInt()) == (col or 0xFF000000.toInt())) {
                        guardar { copy(colorRelleno = col) }
                        abrir("foto")
                    })
                }
                c.addView(HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(cols)
                })
            }
        }
        interruptor(
            c,
            if (s != null) "Efecto profundidad (el sujeto tapa el reloj)" else "Efecto profundidad (esta foto no tiene recorte)",
            e.profundidad,
        ) { si -> guardar { copy(profundidad = si) } }
        nota(c, "Arrastra la foto con un dedo para encuadrarla.")
    }

    /** Los widgets de debajo del reloj (se abre tocando su hueco, como en iOS). */
    private fun panelWidgets(c: LinearLayout) {
        val wid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val elegidos = WidgetsBloqueo.elegidos(this)
        WidgetsBloqueo.TODOS.forEach { (clave, nombre) ->
            wid.addView(pildora(nombre, clave in elegidos) {
                val nuevos = if (clave in elegidos) elegidos - clave else elegidos + clave
                WidgetsBloqueo.poner(this, WidgetsBloqueo.TODOS.map { it.first }.filter { it in nuevos })
                verWidgets()
                abrir("widgets")
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
        c.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(wid)
        })
        nota(c, "Como en iOS: pastillas pequeñas debajo de la hora. Se miran al encender la pantalla y cada minuto. El próximo evento necesita el permiso del calendario; el tiempo, la ciudad de Widgets › Tiempo. Si suena música, sale su reproductor encima de las notificaciones.")
    }

    private fun panelMas(c: LinearLayout) {
        val hayFoto = Profundidad.capas(this).first != null
        if (hayFoto) {
            interruptor(c, "Usarla como pantalla de bloqueo", Profundidad.encendida(this)) { si -> Profundidad.encender(this, si) }
            nota(
                c,
                "Sale al apagar la pantalla. Desliza hacia arriba o usa la huella para desbloquear; los botones de " +
                    "abajo se mantienen pulsados para usarlos.",
            )
            boton(c, "Probar") { Profundidad.abrir(this) }
            boton(c, "Poner la foto de fondo de bloqueo de HyperOS") { ponerFondoSistema() }
            nota(c, "Sin reloj ni recorte: es la que se ve un instante antes de que salga la de Catapult.")
        } else {
            nota(c, "Primero elige una foto.")
        }
        boton(c, "Widgets debajo del reloj") { abrir("widgets") }
        etiqueta(c, "Notificaciones")
        val modos = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val actual = NotifBloqueo.modo(this)
        NotifBloqueo.NOMBRES.forEachIndexed { i, n ->
            modos.addView(pildora(n, i == actual) {
                NotifBloqueo.ponerModo(this, i)
                abrir("mas")
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
        c.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(modos)
        })
        etiqueta(c, "Enseñar lo que dicen")
        val ver = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val verActual = NotifBloqueo.contenido(this)
        NotifBloqueo.NOMBRES_CONTENIDO.forEachIndexed { i, n ->
            ver.addView(pildora(n, i == verActual) {
                NotifBloqueo.ponerContenido(this, i)
                abrir("mas")
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
        c.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(ver)
        })
        nota(
            c,
            "Como en iOS: abajo, encima de los botones. Apiladas se ve la última y, al tocarla, todas; tocar una pide " +
                "desbloquear y la abre; deslizarla a un lado la quita. «Al reconocerte»: hasta que el móvil te reconoce " +
                "con la cara o la huella solo sale de qué app es (también se ven en los segundos en que el móvil sigue " +
                "desbloqueado tras apagar la pantalla).",
        )
        nota(
            c,
            "La pantalla de bloqueo de HyperOS sigue debajo: el PIN y la huella son los suyos. Las llamadas, las " +
                "alarmas y el modo reposo salen por encima.",
        )
    }

    // ---------------------------------------------------------------- botones de abajo

    private fun elegirBoton(lado: Int) {
        val actual = Botones.leer(this, lado)
        val opciones = mutableListOf<Pair<String, () -> Unit>>()
        opciones += "Nada" to { poner(lado, Botones.NADA) }
        Botones.funciones.forEach { f -> opciones += f.nombre to { poner(lado, f.clave) } }
        opciones += "Abrir una app…" to { elegirApp(lado) }
        opciones += "Un atajo de Catapult…" to { elegirAtajo(lado) }
        val marcado = when {
            actual == Botones.NADA -> 0
            Botones.funcion(actual) != null -> 1 + Botones.funciones.indexOfFirst { it.clave == actual }
            actual.startsWith("app:") -> opciones.size - 2
            else -> opciones.size - 1
        }
        val titulo = (if (lado == 0) "Botón de la izquierda" else "Botón de la derecha") +
            if (actual != Botones.NADA) " · " + Botones.nombre(this, actual) else ""
        AlertDialog.Builder(this)
            .setTitle(titulo)
            .setSingleChoiceItems(opciones.map { it.first }.toTypedArray(), marcado) { d, i ->
                d.dismiss()
                opciones[i].second()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun poner(lado: Int, accion: String) {
        Botones.guardar(this, lado, accion)
        ponerBotones()
    }

    private fun elegirApp(lado: Int) {
        val pm = packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo }
            .filter { it.packageName != packageName }
            .map { it.loadLabel(pm).toString() to "app:" + ComponentName(it.packageName, it.name).flattenToString() }
            .sortedBy { it.first.lowercase() }
        AlertDialog.Builder(this)
            .setTitle("Abrir una app")
            .setItems(apps.map { it.first }.toTypedArray()) { _, i -> poner(lado, apps[i].second) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun elegirAtajo(lado: Int) {
        val app = application as AtajosApp
        app.alcance.launch {
            val lista = withContext(Dispatchers.IO) { app.repo.mapeos.first() }
            withContext(Dispatchers.Main) {
                if (isDestroyed) return@withContext
                if (lista.isEmpty()) {
                    Toast.makeText(this@EditorProfundidadActivity, "No tienes atajos en Catapult", Toast.LENGTH_SHORT).show()
                    return@withContext
                }
                AlertDialog.Builder(this@EditorProfundidadActivity)
                    .setTitle("Un atajo de Catapult")
                    .setItems(lista.map { it.nombre }.toTypedArray()) { _, i ->
                        val m = lista[i]
                        poner(lado, "atajo:${m.id}|${m.nombre.replace("|", " ")}")
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }
    }

    // ---------------------------------------------------------------- piezas de interfaz

    private fun fondoCristal(radio: Float) = GradientDrawable().apply {
        setColor(0x66000000)
        cornerRadius = radio
    }

    /** Enseña los widgets elegidos en la vista previa. */
    private fun verWidgets() {
        Thread {
            val p = WidgetsBloqueo.leer(applicationContext)
            runOnUiThread { vista.piezas = p; vista.invalidate() }
        }.start()
    }

    private fun pildora(texto: String, marcada: Boolean, alTocar: () -> Unit) = TextView(this).apply {
        text = texto
        setTextColor(if (marcada) 0xFF111111.toInt() else blanco)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(16), dp(9), dp(16), dp(9))
        background = GradientDrawable().apply {
            setColor(if (marcada) blanco else 0x66000000)
            cornerRadius = dp(20).toFloat()
        }
        setOnClickListener { alTocar() }
    }

    private fun redondo(icono: Int, alTocar: () -> Unit) = ImageView(this).apply {
        setImageResource(icono)
        setColorFilter(blanco)
        setPadding(dp(11), dp(11), dp(11), dp(11))
        background = fondoCristal(dp(22).toFloat())
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        setOnClickListener { alTocar() }
    }

    private fun circulo(color: Int, elegido: Boolean, alTocar: () -> Unit) = View(this).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setStroke(dp(if (elegido) 3 else 1), if (elegido) blanco else 0x55FFFFFF)
        }
        layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(8) }
        setOnClickListener { alTocar() }
    }

    private fun etiqueta(c: LinearLayout, texto: String) {
        c.addView(TextView(this).apply {
            text = texto
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14)
            bottomMargin = dp(6)
        })
    }

    private fun nota(c: LinearLayout, texto: String) {
        c.addView(TextView(this).apply {
            text = texto
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun boton(c: LinearLayout, texto: String, alTocar: () -> Unit) {
        c.addView(TextView(this).apply {
            text = texto
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable().apply {
                setColor(0x1FFFFFFF)
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { alTocar() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun interruptor(c: LinearLayout, texto: String, si: Boolean, alCambiar: (Boolean) -> Unit) {
        val f = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        val sw = Switch(this).apply { isChecked = si }
        f.addView(TextView(this).apply {
            text = texto
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        f.addView(sw)
        sw.setOnCheckedChangeListener { _, b -> alCambiar(b) }
        f.setOnClickListener { sw.isChecked = !sw.isChecked }
        c.addView(f)
    }

    /** Deslizador con su nombre encima; con [pasos] pocos, va a saltos (el grosor). */
    private fun deslizador(
        c: LinearLayout, texto: String, valor: Float, min: Float, max: Float, pasos: Int = 1000,
        alSoltar: (() -> Unit)? = null, alCambiar: (Float) -> Unit,
    ) {
        etiqueta(c, texto)
        c.addView(SeekBar(this).apply {
            this.max = pasos
            progress = (((valor - min) / (max - min)) * pasos).toInt().coerceIn(0, pasos)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(b: SeekBar, p: Int, delUsuario: Boolean) {
                    if (delUsuario) alCambiar(min + (max - min) * p / pasos)
                }
                override fun onStartTrackingTouch(b: SeekBar) {}
                override fun onStopTrackingTouch(b: SeekBar) {
                    alSoltar?.invoke()
                }
            })
        }, LinearLayout.LayoutParams(-1, dp(36)))
    }

    // ---------------------------------------------------------------- foto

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
        // Foto nueva: encuadre centrado y sin zoom.
        Profundidad.guardar(this, Profundidad.estilo(this).copy(ox = 0.5f, oy = 0.5f, zoom = 1f))
        Profundidad.importar(this, uri, avance = { dialogo.setMessage(it) }) { error ->
            if (isDestroyed) return@importar
            dialogo.dismiss()
            espera = null
            if (error != null) {
                AlertDialog.Builder(this).setMessage(error).setPositiveButton("Vale", null).show()
            }
            cargar()
            panel?.let { abrir(it) }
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
            cargar()
            panel?.let { abrir(it) }
        }
    }

    /** Tamaño real de la pantalla en vertical. */
    private fun pantalla(): Pair<Int, Int> {
        val (a, b) = if (Build.VERSION.SDK_INT >= 30) {
            val r = windowManager.maximumWindowMetrics.bounds
            r.width() to r.height()
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
        return minOf(a, b) to maxOf(a, b)
    }

    /** La foto (con el mismo encuadre y estilo, sin reloj ni recorte) como fondo de bloqueo del sistema. */
    private fun ponerFondoSistema() {
        val f = Profundidad.capas(this).first ?: return
        val e = Profundidad.estilo(this)
        val (w, h) = pantalla()
        Thread {
            val ok = try {
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val m = Profundidad.matrizFoto(f, w, h, e)
                val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = Profundidad.filtroFoto(e) }
                val lienzo = Canvas(out)
                lienzo.drawColor(Color.BLACK)
                Profundidad.dibujarRelleno(lienzo, w, h, f, Profundidad.difuminada(f), e, p)
                lienzo.drawBitmap(f, m, p)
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
