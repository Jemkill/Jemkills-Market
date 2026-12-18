package com.atajosbotones.app.lanzadera

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.util.Xml
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.edit
import com.atajosbotones.app.buscador.EnlacesBuscador
import com.atajosbotones.app.profundidad.MusicaBloqueo
import com.atajosbotones.app.profundidad.WidgetsBloqueo
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * La pantalla −1, como la de HyperOS: se desliza desde la izquierda al pasar a la derecha en la primera página.
 * Tiene noticias de Google Noticias de los temas que elijas, tarjetas (tiempo, batería, evento, alarma, música),
 * los atajos y rutinas de Catapult, una nota, una lista de tareas y los widgets que quieras.
 *
 * Gasta solo mientras se ve: las noticias se piden al abrirla (como mucho cada 30 min) y lo demás se lee al abrirla.
 */
@SuppressLint("ViewConstructor")
class MenosUno(private val act: InicioActivity, private val alCambiar: (Float) -> Unit) : FrameLayout(act) {
    private fun dp(v: Int) = act.dp(v)

    private val sp = act.getSharedPreferences("menos_uno", Context.MODE_PRIVATE)
    private val hilo = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())
    private val blanco = Color.WHITE
    private val gris = 0xB3FFFFFF.toInt()
    private val tarjetaColor = 0x1FFFFFFF

    var progreso = 0f
        private set
    val abierto get() = progreso > 0f
    private var base = 0f
    private var anim: ValueAnimator? = null

    private val scroll = ScrollView(act).apply {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
    }
    private val cont = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val saludo = TextView(act)
    private val fecha = TextView(act)
    private val musica = MusicaBloqueo(act)
    private val tarjetas = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val noticias = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val estadoNoticias = TextView(act)
    private val atajos = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
    private val tareas = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val widgets = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private var editandoWidgets = false

    init {
        visibility = INVISIBLE
        setBackgroundColor(0xF20E0E12.toInt())
        isClickable = true
        scroll.addView(cont)
        addView(scroll, LayoutParams(-1, -1))
        setOnApplyWindowInsetsListener { _, ins ->
            @Suppress("DEPRECATION")
            cont.setPadding(dp(18), ins.systemWindowInsetTop + dp(18), dp(18), ins.systemWindowInsetBottom + dp(24))
            ins
        }
        construir()
    }

    // ------------------------------------------------------------------ deslizar

    fun empezar() {
        anim?.cancel()
        base = progreso
        if (progreso == 0f) alAbrirse()
        visibility = VISIBLE
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    /** dx: lo movido hacia la derecha. */
    fun mover(dx: Float) = fijar(base + dx / ancho())

    fun soltar(vx: Float) {
        val rapido = abs(vx) > resources.displayMetrics.density * 600
        animar(if (rapido) (if (vx > 0) 1f else 0f) else if (progreso > 0.35f) 1f else 0f)
    }

    fun abrir() {
        if (progreso == 0f) alAbrirse()
        animar(1f)
    }

    fun cerrar(animado: Boolean = true) {
        if (!abierto) return
        if (animado) animar(0f) else {
            anim?.cancel()
            fijar(0f)
            alCerrarse()
        }
    }

    private fun ancho() = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels

    private fun fijar(p: Float) {
        progreso = p.coerceIn(0f, 1f)
        visibility = if (progreso > 0f) VISIBLE else INVISIBLE
        translationX = -(1 - progreso) * ancho()
        alCambiar(progreso)
    }

    private fun animar(destino: Float) {
        anim?.cancel()
        visibility = VISIBLE
        anim = ValueAnimator.ofFloat(progreso, destino).apply {
            duration = (140 + 220 * abs(destino - progreso)).toLong()
            interpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener { fijar(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelada = false
                override fun onAnimationCancel(a: Animator) {
                    cancelada = true
                }

                override fun onAnimationEnd(a: Animator) {
                    if (cancelada) return
                    setLayerType(LAYER_TYPE_NONE, null)
                    if (destino == 0f) alCerrarse()
                }
            })
            start()
        }
    }

    // Deslizar a la izquierda sobre la pantalla −1 la cierra.
    private val umbral = ViewConfiguration.get(act).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var cerrando = false
    private var vt: VelocityTracker? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = ev.rawX
                y0 = ev.rawY
                cerrando = false
                vt?.recycle()
                vt = VelocityTracker.obtain()
                anotar(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                anotar(ev)
                val dx = ev.rawX - x0
                val dy = ev.rawY - y0
                if (!cerrando && dx < -umbral * 2 && abs(dx) > abs(dy) * 1.5f) {
                    cerrando = true
                    empezar()
                }
            }
        }
        return cerrando
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        anotar(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (cerrando) mover((ev.rawX - x0).coerceAtMost(0f))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (cerrando) {
                vt?.computeCurrentVelocity(1000)
                soltar(vt?.xVelocity ?: 0f)
                cerrando = false
            }
        }
        return true
    }

    private fun anotar(ev: MotionEvent) {
        val c = MotionEvent.obtain(ev)
        c.setLocation(ev.rawX, ev.rawY)
        vt?.addMovement(c)
        c.recycle()
    }

    private fun alAbrirse() {
        pintarCabecera()
        leerTarjetas()
        pintarAtajos()
        pintarWidgets()
        musica.empezar()
        if (System.currentTimeMillis() - sp.getLong("noticias_hora", 0) > 30 * 60_000L) pedirNoticias() else pintarNoticias()
    }

    private fun alCerrarse() {
        musica.parar()
        esconderTeclado()
        if (editandoWidgets) {
            editandoWidgets = false
            pintarWidgets()
        }
    }

    /** Al volver a la pantalla de inicio (por ejemplo, tras añadir un widget). */
    fun alReanudar() {
        if (abierto) pintarWidgets()
    }

    // ------------------------------------------------------------------ construir

    private fun construir() {
        saludo.apply {
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }
        fecha.apply {
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setPadding(0, dp(2), 0, dp(14))
        }
        cont.addView(saludo)
        cont.addView(fecha)
        cont.addView(musica, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        cont.addView(tarjetas)

        titulo("Noticias", "Temas") { editarTemas() }
        estadoNoticias.apply {
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(4), 0, dp(4), dp(6))
        }
        cont.addView(estadoNoticias)
        cont.addView(noticias)

        titulo("Atajos y rutinas", null, null)
        cont.addView(HorizontalScrollView(act).apply {
            isHorizontalScrollBarEnabled = false
            addView(atajos)
        })

        titulo("Nota", null, null)
        cont.addView(caja().apply {
            val nota = EditText(act).apply {
                setText(sp.getString("nota", ""))
                hint = "Escribe algo…"
                setHintTextColor(0x66FFFFFF)
                setTextColor(blanco)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = null
                minLines = 3
                gravity = Gravity.TOP
                val guardar = Runnable { sp.edit { putString("nota", text.toString()) } }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        principal.removeCallbacks(guardar)
                        principal.postDelayed(guardar, 600)
                    }
                })
            }
            addView(nota, LinearLayout.LayoutParams(-1, -2))
        })

        titulo("Tareas", "Borrar hechas") {
            guardarTareas(leerTareas().filter { !it.second })
            pintarTareas()
        }
        cont.addView(caja().apply {
            addView(tareas)
            val nueva = EditText(act).apply {
                hint = "Añadir tarea"
                setHintTextColor(0x66FFFFFF)
                setTextColor(blanco)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = null
                setSingleLine()
                imeOptions = EditorInfo.IME_ACTION_DONE
                setOnEditorActionListener { v, _, _ ->
                    val t = v.text.toString().trim()
                    if (t.isNotEmpty()) {
                        guardarTareas(leerTareas() + (t to false))
                        v.text = ""
                        pintarTareas()
                    }
                    true
                }
            }
            addView(nueva, LinearLayout.LayoutParams(-1, -2))
        })
        pintarTareas()

        titulo("Widgets", "Editar") {
            editandoWidgets = !editandoWidgets
            pintarWidgets()
        }
        cont.addView(widgets)
        cont.addView(boton("+ Añadir widget") {
            act.startActivity(Intent(act, ElegirWidgetActivity::class.java).putExtra(ElegirWidgetActivity.MENOS_UNO, true))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun titulo(texto: String, accion: String?, alTocar: (() -> Unit)?) {
        val fila = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(22), dp(4), dp(8))
        }
        fila.addView(TextView(act).apply {
            text = texto
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (accion != null && alTocar != null) {
            fila.addView(TextView(act).apply {
                text = accion
                setTextColor(acento())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setPadding(dp(8), dp(4), 0, dp(4))
                setOnClickListener { alTocar() }
            })
        }
        cont.addView(fila)
    }

    private fun acento(): Int = try {
        if (android.os.Build.VERSION.SDK_INT >= 31) act.getColor(android.R.color.system_accent1_200) else 0xFFFFB74D.toInt()
    } catch (_: Exception) {
        0xFFFFB74D.toInt()
    }

    private fun fondo(radio: Int = 18) = GradientDrawable().apply {
        setColor(tarjetaColor)
        cornerRadius = dp(radio).toFloat()
    }

    private fun caja() = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        background = fondo()
        setPadding(dp(14), dp(8), dp(14), dp(8))
    }

    private fun boton(texto: String, alTocar: () -> Unit) = TextView(act).apply {
        text = texto
        setTextColor(blanco)
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        background = fondo(22)
        setPadding(dp(16), dp(12), dp(16), dp(12))
        setOnClickListener { alTocar() }
    }

    private fun esconderTeclado() {
        act.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        findFocus()?.clearFocus()
    }

    // ------------------------------------------------------------------ cabecera y tarjetas

    private fun pintarCabecera() {
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        saludo.text = when (h) {
            in 6..13 -> "Buenos días"
            in 14..20 -> "Buenas tardes"
            else -> "Buenas noches"
        }
        fecha.text = SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "ES")).format(java.util.Date())
            .replaceFirstChar { it.titlecase(Locale("es", "ES")) }
    }

    private fun leerTarjetas() {
        if (hilo.isShutdown) return
        hilo.execute {
            val p = try {
                WidgetsBloqueo.leer(act.applicationContext, WidgetsBloqueo.TODOS.map { it.first })
            } catch (_: Exception) {
                emptyList()
            }
            principal.post { pintarTarjetas(p) }
        }
    }

    private fun pintarTarjetas(piezas: List<WidgetsBloqueo.Pieza>) {
        tarjetas.removeAllViews()
        piezas.chunked(2).forEach { par ->
            val fila = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
            par.forEachIndexed { i, p ->
                fila.addView(tarjeta(p), LinearLayout.LayoutParams(0, dp(84), 1f).apply {
                    if (i == 0) marginEnd = dp(5) else marginStart = dp(5)
                    bottomMargin = dp(10)
                })
            }
            if (par.size == 1) fila.addView(View(act), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(5) })
            tarjetas.addView(fila)
        }
    }

    private fun tarjeta(p: WidgetsBloqueo.Pieza): View {
        val nombre = WidgetsBloqueo.TODOS.firstOrNull { it.first == p.tipo }?.second ?: ""
        val v = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo()
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val arriba = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val icono = when {
            p.icono != 0 -> p.icono
            p.tipo == WidgetsBloqueo.BATERIA -> com.atajosbotones.app.R.drawable.ic_bateria
            else -> 0
        }
        if (icono != 0) arriba.addView(ImageView(act).apply {
            setImageResource(icono)
            if (p.tipo != WidgetsBloqueo.TIEMPO) setColorFilter(acento())
        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) })
        arriba.addView(TextView(act).apply {
            text = nombre
            setTextColor(gris)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        })
        v.addView(arriba)
        v.addView(TextView(act).apply {
            text = p.texto
            setTextColor(blanco)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        })
        v.setOnClickListener {
            when (p.tipo) {
                WidgetsBloqueo.EVENTO -> abrirIntent(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/" + System.currentTimeMillis())))
                WidgetsBloqueo.ALARMA -> abrirIntent(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
                WidgetsBloqueo.BATERIA -> abrirIntent(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
            }
        }
        return v
    }

    private fun abrirIntent(i: Intent) {
        try {
            act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ atajos y rutinas

    private fun pintarAtajos() {
        val fuente = EnlacesBuscador.comandos ?: return
        if (hilo.isShutdown) return
        hilo.execute {
            val lista = try {
                fuente(act.applicationContext).filter { it.subtitulo == "Atajo" || it.subtitulo == "Rutina" }
            } catch (_: Exception) {
                emptyList()
            }
            principal.post {
                atajos.removeAllViews()
                if (lista.isEmpty()) {
                    atajos.addView(TextView(act).apply {
                        text = "Aún no tienes atajos ni rutinas en Catapult."
                        setTextColor(gris)
                        setPadding(dp(4), 0, 0, 0)
                    })
                }
                lista.forEach { c ->
                    atajos.addView(boton(c.titulo) { c.ejecutar() }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
                }
            }
        }
    }

    // ------------------------------------------------------------------ noticias (Google Noticias)

    private fun temas(): List<String> =
        (sp.getString("temas", null) ?: "Portada").split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun editarTemas() {
        val campo = EditText(act).apply {
            setText(temas().joinToString(", "))
            setSelection(text.length)
        }
        val marco = FrameLayout(act).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(campo)
        }
        android.app.AlertDialog.Builder(act)
            .setTitle("Temas de las noticias")
            .setMessage("Separados por comas: por ejemplo «Portada, Pokémon, Santander, tecnología». «Portada» son las noticias principales de España.")
            .setView(marco)
            .setPositiveButton("Guardar") { _, _ ->
                sp.edit { putString("temas", campo.text.toString()); putLong("noticias_hora", 0) }
                pedirNoticias()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private data class Noticia(val titulo: String, val fuente: String, val enlace: String, val fecha: Long, val tema: String)

    private fun pedirNoticias() {
        if (hilo.isShutdown) return
        estadoNoticias.text = "Cargando…"
        estadoNoticias.visibility = VISIBLE
        val lista = temas()
        hilo.execute {
            val todas = mutableListOf<Noticia>()
            var fallo = false
            for (t in lista) {
                try {
                    todas += descargar(t).take(if (lista.size == 1) 12 else 5)
                } catch (_: Exception) {
                    fallo = true
                }
            }
            val unicas = todas.distinctBy { it.titulo }.sortedByDescending { it.fecha }.take(15)
            if (unicas.isNotEmpty()) {
                val a = JSONArray()
                unicas.forEach {
                    a.put(JSONObject().put("t", it.titulo).put("f", it.fuente).put("e", it.enlace).put("d", it.fecha).put("m", it.tema))
                }
                sp.edit { putString("noticias", a.toString()); putLong("noticias_hora", System.currentTimeMillis()) }
            }
            principal.post {
                pintarNoticias()
                if (unicas.isEmpty() && fallo) estadoNoticias.text = "Sin conexión: no se han podido cargar las noticias."
            }
        }
    }

    private fun descargar(tema: String): List<Noticia> {
        val sufijo = "hl=es&gl=ES&ceid=ES:es"
        val url = if (tema.equals("Portada", ignoreCase = true)) "https://news.google.com/rss?$sufijo"
        else "https://news.google.com/rss/search?q=" + Uri.encode("$tema when:3d") + "&$sufijo"
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 8_000
        con.readTimeout = 8_000
        con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)")
        return try {
            con.inputStream.use { leerRss(it, tema) }
        } finally {
            con.disconnect()
        }
    }

    private fun leerRss(entrada: java.io.InputStream, tema: String): List<Noticia> {
        val p = Xml.newPullParser()
        p.setInput(entrada, "UTF-8")
        val formato = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH)
        val r = mutableListOf<Noticia>()
        var dentro = false
        var titulo = ""
        var enlace = ""
        var fuente = ""
        var fecha = 0L
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "item" -> {
                        dentro = true
                        titulo = ""; enlace = ""; fuente = ""; fecha = 0L
                    }
                    "title" -> if (dentro) titulo = p.nextText()
                    "link" -> if (dentro) enlace = p.nextText()
                    "source" -> if (dentro) fuente = p.nextText()
                    "pubDate" -> if (dentro) fecha = try {
                        formato.parse(p.nextText())?.time ?: 0L
                    } catch (_: Exception) {
                        0L
                    }
                }
                XmlPullParser.END_TAG -> if (p.name == "item" && dentro) {
                    dentro = false
                    // Google pone « - Medio» al final del título.
                    val limpio = if (fuente.isNotEmpty() && titulo.endsWith(" - $fuente")) titulo.removeSuffix(" - $fuente") else titulo
                    if (limpio.isNotBlank() && enlace.isNotBlank()) r += Noticia(limpio, fuente, enlace, fecha, tema)
                }
            }
            ev = p.next()
        }
        return r
    }

    private fun pintarNoticias() {
        noticias.removeAllViews()
        val a = try {
            JSONArray(sp.getString("noticias", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        if (a.length() == 0) {
            estadoNoticias.text = "Sin noticias todavía."
            estadoNoticias.visibility = VISIBLE
            return
        }
        estadoNoticias.visibility = GONE
        val caja = caja()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            if (i > 0) caja.addView(View(act).apply { setBackgroundColor(0x1AFFFFFF) }, LinearLayout.LayoutParams(-1, 1))
            caja.addView(LinearLayout(act).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                addView(TextView(act).apply {
                    text = o.optString("t")
                    setTextColor(blanco)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    maxLines = 3
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                addView(TextView(act).apply {
                    val partes = listOf(o.optString("f"), hace(o.optLong("d")), o.optString("m").takeIf { temas().size > 1 })
                    text = partes.filter { !it.isNullOrBlank() }.joinToString(" · ")
                    setTextColor(gris)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(0, dp(4), 0, 0)
                })
                setOnClickListener { abrirIntent(Intent(Intent.ACTION_VIEW, Uri.parse(o.optString("e")))) }
            })
        }
        caja.addView(TextView(act).apply {
            text = "Actualizar"
            setTextColor(acento())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.END
            setPadding(0, dp(4), 0, dp(6))
            setOnClickListener { pedirNoticias() }
        })
        noticias.addView(caja)
    }

    private fun hace(ms: Long): String {
        if (ms <= 0) return ""
        val min = (System.currentTimeMillis() - ms) / 60_000
        return when {
            min < 1 -> "ahora"
            min < 60 -> "hace $min min"
            min < 24 * 60 -> "hace ${min / 60} h"
            else -> "hace ${min / (24 * 60)} d"
        }
    }

    // ------------------------------------------------------------------ tareas

    private fun leerTareas(): List<Pair<String, Boolean>> = try {
        val a = JSONArray(sp.getString("tareas", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("t") to o.optBoolean("h") } }
    } catch (_: Exception) {
        emptyList()
    }

    private fun guardarTareas(l: List<Pair<String, Boolean>>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("t", it.first).put("h", it.second)) }
        sp.edit { putString("tareas", a.toString()) }
    }

    private fun pintarTareas() {
        tareas.removeAllViews()
        val l = leerTareas()
        // Las hechas, al final.
        (l.filter { !it.second } + l.filter { it.second }).forEach { (t, hecha) ->
            tareas.addView(CheckBox(act).apply {
                text = t
                isChecked = hecha
                setTextColor(if (hecha) gris else blanco)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                buttonTintList = android.content.res.ColorStateList.valueOf(acento())
                paintFlags = if (hecha) paintFlags or Paint.STRIKE_THRU_TEXT_FLAG else paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                setOnCheckedChangeListener { _, si ->
                    guardarTareas(leerTareas().map { if (it.first == t) t to si else it })
                    post { pintarTareas() }
                }
                setOnLongClickListener {
                    guardarTareas(leerTareas().filter { it.first != t })
                    pintarTareas()
                    true
                }
            })
        }
    }

    // ------------------------------------------------------------------ widgets

    private fun idsWidgets(): List<Int> =
        (sp.getString("widgets", "") ?: "").split(',').mapNotNull { it.toIntOrNull() }

    private fun pintarWidgets() {
        widgets.removeAllViews()
        val ids = idsWidgets()
        if (ids.isEmpty()) {
            widgets.addView(TextView(act).apply {
                text = "Añade los widgets que quieras tener aquí (de Catapult o de otras apps)."
                setTextColor(gris)
                setPadding(dp(4), 0, dp(4), 0)
            })
            return
        }
        val ancho = resources.displayMetrics.widthPixels - dp(36)
        ids.forEachIndexed { i, id ->
            val v = try {
                Widgets.vista(act, id)
            } catch (_: Exception) {
                null
            } ?: return@forEachIndexed
            val info = Widgets.info(act, id)
            val alto = maxOf(info?.minHeight ?: 0, dp(110)).coerceAtMost(dp(360))
            (v.parent as? ViewGroup)?.removeView(v)
            Widgets.tamano(v, ancho, alto)
            if (editandoWidgets) {
                val fila = LinearLayout(act).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(6), dp(4), dp(4))
                }
                fila.addView(TextView(act).apply {
                    text = info?.loadLabel(act.packageManager) ?: "Widget"
                    setTextColor(gris)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                if (i > 0) fila.addView(accionWidget("↑") { moverWidget(id, -1) })
                if (i < ids.size - 1) fila.addView(accionWidget("↓") { moverWidget(id, 1) })
                fila.addView(accionWidget("✕") {
                    sp.edit { putString("widgets", idsWidgets().filter { it != id }.joinToString(",")) }
                    Widgets.borrar(act, id)
                    pintarWidgets()
                })
                widgets.addView(fila)
            }
            widgets.addView(v, LinearLayout.LayoutParams(-1, alto).apply { bottomMargin = dp(10) })
        }
    }

    private fun accionWidget(t: String, alTocar: () -> Unit) = TextView(act).apply {
        text = t
        setTextColor(blanco)
        gravity = Gravity.CENTER
        background = fondo(16)
        setOnClickListener { alTocar() }
        layoutParams = LinearLayout.LayoutParams(dp(36), dp(32)).apply { marginStart = dp(6) }
    }

    private fun moverWidget(id: Int, paso: Int) {
        val l = idsWidgets().toMutableList()
        val i = l.indexOf(id)
        val j = i + paso
        if (i < 0 || j !in l.indices) return
        l[i] = l[j].also { l[j] = l[i] }
        sp.edit { putString("widgets", l.joinToString(",")) }
        pintarWidgets()
    }

    companion object {
        /** Lo llama el selector de widgets al elegir uno para la pantalla −1. */
        fun anadirWidget(c: Context, id: Int) {
            val sp = c.getSharedPreferences("menos_uno", Context.MODE_PRIVATE)
            val actuales = (sp.getString("widgets", "") ?: "").split(',').filter { it.isNotBlank() }
            sp.edit { putString("widgets", (actuales + id.toString()).joinToString(",")) }
        }
    }
}
