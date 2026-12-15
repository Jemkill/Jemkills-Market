package com.catapult.lanzadera

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.speech.RecognizerIntent
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedDispatcher
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.Prefs
import com.atajosbotones.app.buscador.SearchActivity
import java.util.Date

/**
 * La pantalla de inicio, al estilo de un Pixel: «De un vistazo» (fecha, próxima alarma y carga) arriba,
 * las apps en una rejilla, el dock y la barra de búsqueda abajo.
 * - Deslizar hacia arriba: cajón de apps.
 * - Deslizar hacia abajo: centro de control (o el Buscador, o las notificaciones, según los ajustes).
 * - Mantener pulsado un hueco: fondo de pantalla y ajustes.
 */
class InicioActivity : Activity() {

    private lateinit var raiz: Raiz
    private lateinit var inicio: LinearLayout
    private lateinit var vistazo: LinearLayout
    private lateinit var fecha: TextClock
    private lateinit var linea: TextView
    private lateinit var rejilla: Rejilla
    private lateinit var dock: Rejilla
    private lateinit var pildora: LinearLayout
    private lateinit var abajo: FrameLayout
    private var barraGoogle: View? = null
    private lateinit var pildoraTexto: TextView
    private lateinit var pildoraLupa: ImageView
    private lateinit var pildoraMicro: ImageView
    lateinit var cajon: Cajon
    lateinit var centro: CentroControl
    lateinit var desCajon: Deslizable
    lateinit var desCentro: Deslizable

    private lateinit var col: Colores
    private var textoOscuro = false
    private var listaInicio: MutableList<Pieza> = mutableListOf()
    private var listaDock: MutableList<Elemento?> = mutableListOf()
    private var menu: Menu? = null
    private var carpeta: CarpetaAbierta? = null
    private var marco: MarcoTamano? = null
    private var cambiosVistos = -1
    private var modoNoche = 0
    private var reanudada = false
    private var toqueX = 0f
    private var toqueY = 0f
    private var iconosOscuros: Boolean? = null

    private val oyenteApps: () -> Unit = { refrescar() }
    private val oyenteFondo = WallpaperManager.OnColorsChangedListener { _, cual ->
        if (cual and WallpaperManager.FLAG_SYSTEM != 0) {
            textoOscuro = Colores.fondoClaro(this)
            pintarInicio()
            actualizarBarras()
        }
    }
    private val bateria = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = actualizarVistazo(i)
    }

    // ------------------------------------------------------------------ ciclo de vida

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configurarVentana()
        col = Colores(this)
        modoNoche = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        textoOscuro = Colores.fondoClaro(this)
        construir()
        if (savedInstanceState == null) revisarCopia(intent)
        Apps.escuchar(oyenteApps)
        try {
            WallpaperManager.getInstance(this).addOnColorsChangedListener(oyenteFondo, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { atras() }
        }
    }

    override fun onStart() {
        super.onStart()
        Widgets.escuchar(this)
    }

    override fun onStop() {
        super.onStop()
        Widgets.dejarDeEscuchar(this)
    }

    override fun onResume() {
        super.onResume()
        reanudada = true
        // Con Shizuku: el panel de HyperOS no baja mientras se ve la pantalla de inicio.
        Bloqueo.entrar(this)
        Guardian.revisarSiToca(this)
        if (cambiosVistos != Ajustes.cambios) reconstruir()
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(bateria, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(bateria, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
        }
        actualizarVistazo(null)
        if (desCentro.abierto) centro.refrescar()
    }

    override fun onPause() {
        super.onPause()
        reanudada = false
        Bloqueo.salir(this)
        menu?.cerrar()
        marco?.terminar()
        try {
            unregisterReceiver(bateria)
        } catch (_: Exception) {
        }
    }

    override fun onWindowFocusChanged(conFoco: Boolean) {
        super.onWindowFocusChanged(conFoco)
        // Al volver de bajar el panel del sistema a propósito (mosaico o gesto «Notificaciones»).
        if (conFoco && reanudada && !Bloqueo.puesto) Bloqueo.entrar(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        revisarCopia(intent)
        // Botón de inicio: se cierran el cajón y el centro de control (con animación si ya estábamos aquí).
        if (intent.action == Intent.ACTION_MAIN) {
            menu?.cerrar()
            carpeta?.cerrar(reanudada)
            marco?.terminar()
            if (desCajon.abierto) desCajon.cerrar(reanudada)
            if (desCentro.abierto) desCentro.cerrar(reanudada)
        }
    }

    override fun onDestroy() {
        Apps.dejarDeEscuchar(oyenteApps)
        try {
            WallpaperManager.getInstance(this).removeOnColorsChangedListener(oyenteFondo)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    @Deprecated("Solo Android 12 y anteriores; en 13+ va por OnBackInvokedDispatcher")
    @Suppress("DEPRECATION")
    override fun onBackPressed() = atras()

    private fun atras() {
        menu?.cerrar()
        when {
            marco != null -> marco?.terminar()
            carpeta != null -> carpeta?.cerrar()
            desCajon.abierto -> desCajon.cerrar()
            desCentro.abierto -> desCentro.cerrar()
        }
    }

    override fun onConfigurationChanged(nueva: Configuration) {
        super.onConfigurationChanged(nueva)
        val noche = nueva.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (noche != modoNoche) {
            modoNoche = noche
            col = Colores(this)
            iconosOscuros = null
            if (Ajustes.b(this, Ajustes.TEMATICOS)) Iconos.olvidarTodo()
            reconstruir()
        }
    }

    // ------------------------------------------------------------------ ventana

    @Suppress("DEPRECATION")
    private fun configurarVentana() {
        window.decorView // crea la DecorView antes de tocar insetsController (Android 16 / HyperOS)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = BASE_FLAGS
        }
    }

    @Suppress("DEPRECATION")
    private fun barras(oscuros: Boolean) {
        if (iconosOscuros == oscuros) return
        iconosOscuros = oscuros
        if (Build.VERSION.SDK_INT >= 30) {
            val m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (oscuros) m else 0, m)
        } else {
            var f = BASE_FLAGS
            if (oscuros) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            window.decorView.systemUiVisibility = f
        }
    }

    private fun actualizarBarras() {
        val panel = desCajon.progreso > 0.5f || desCentro.progreso > 0.5f
        barras(if (panel) !col.oscuro else textoOscuro)
    }

    // ------------------------------------------------------------------ construcción

    private fun construir() {
        raiz = Raiz()
        // Sin «overlapping rendering»: al hacerla transparente no hace falta una capa extra cada fotograma.
        inicio = object : LinearLayout(this) {
            override fun hasOverlappingRendering() = false
        }.apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            isLongClickable = true
            setOnLongClickListener {
                menuInicio()
                true
            }
        }

        // «De un vistazo».
        vistazo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(28), dp(26), dp(8))
        }
        fecha = TextClock(this).apply {
            format12Hour = "EEE, d MMM"
            format24Hour = "EEE, d MMM"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setOnClickListener { abrirCalendario() }
        }
        vistazo.addView(fecha)
        linea = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(0, dp(4), 0, 0)
            visibility = View.GONE
        }
        vistazo.addView(linea)
        inicio.addView(vistazo)

        rejilla = Rejilla(this).apply { setPadding(dp(8), 0, dp(8), 0) }
        inicio.addView(rejilla, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        dock = Rejilla(this).apply {
            conEtiquetas = false
            filas = 1
            setPadding(dp(8), 0, dp(8), 0)
        }
        inicio.addView(dock, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(80)))

        for (r in listOf(rejilla, dock)) {
            r.alMantener = { p, v -> menuPieza(p, v, r) }
            r.alEmpezarMover = { menu?.cerrar() }
            r.alSoltar = { o, p, v, x, y -> soltar(o, p, v, x, y) }
        }

        // Barra de búsqueda (la «píldora» de abajo): abre el Buscador de Catapult.
        pildora = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), 0, dp(6), 0)
            isClickable = true
            setOnClickListener { abrirBuscador() }
        }
        pildoraLupa = ImageView(this).apply { setImageResource(R.drawable.ic_buscar) }
        pildora.addView(pildoraLupa, LinearLayout.LayoutParams(dp(22), dp(22)))
        pildoraTexto = TextView(this).apply {
            text = "Buscar"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(14), 0, 0, 0)
        }
        pildora.addView(pildoraTexto, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        pildoraMicro = ImageView(this).apply {
            setImageResource(R.drawable.ic_micro)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            contentDescription = "Buscar por voz"
            setOnClickListener { buscarPorVoz() }
        }
        pildora.addView(pildoraMicro, LinearLayout.LayoutParams(dp(44), dp(44)))
        // Abajo va la barra de Google (como en HyperOS) o, si no hay, esta del Buscador.
        abajo = FrameLayout(this)
        abajo.addView(pildora, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply {
            setMargins(dp(20), dp(4), dp(20), dp(14))
        })
        inicio.addView(abajo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        raiz.addView(inicio, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        cajon = Cajon(this)
        raiz.addView(cajon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        centro = CentroControl(this)
        raiz.addView(centro, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val alto = { raiz.height }
        desCajon = Deslizable(cajon, desdeArriba = false, alto = alto) { p -> alMoverPanel(p) }
        desCajon.alCerrar = { cajon.alPrincipio() }
        desCentro = Deslizable(centro, desdeArriba = true, alto = alto) { p -> alMoverPanel(p) }
        desCajon.fijar(0f)
        desCentro.fijar(0f)

        raiz.setOnApplyWindowInsetsListener { _, ins ->
            val arriba: Int
            val abajo: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                arriba = s.top
                abajo = s.bottom
            } else {
                arriba = insetArriba(ins)
                abajo = insetAbajo(ins)
            }
            inicio.setPadding(0, arriba, 0, abajo)
            cajon.aplicarInsets(arriba, abajo)
            centro.aplicarInsets(arriba, abajo)
            ins
        }
        setContentView(raiz)
        reconstruir()
    }

    @Suppress("DEPRECATION")
    private fun insetArriba(ins: WindowInsets) = ins.systemWindowInsetTop

    @Suppress("DEPRECATION")
    private fun insetAbajo(ins: WindowInsets) = ins.systemWindowInsetBottom

    /** El cajón o el centro de control se mueven: la pantalla de inicio se desvanece por debajo. */
    private fun alMoverPanel(p: Float) {
        val maximo = maxOf(desCajon.progreso, desCentro.progreso)
        // Con un panel abierto del todo, la pantalla de inicio ni se pinta.
        inicio.visibility = if (maximo >= 1f) View.INVISIBLE else View.VISIBLE
        inicio.alpha = 1f - maximo
        actualizarBarras()
    }

    /** Vuelve a montarlo todo con los ajustes actuales (columnas, colores, nombres…). */
    private fun reconstruir() {
        cambiosVistos = Ajustes.cambios
        col = Colores(this)
        rejilla.columnas = Ajustes.i(this, Ajustes.COLUMNAS)
        rejilla.filas = Ajustes.i(this, Ajustes.FILAS)
        rejilla.conEtiquetas = Ajustes.b(this, Ajustes.NOMBRES_INICIO)
        val tam = dp(52 * Ajustes.i(this, Ajustes.ICONO_INICIO) / 100)
        rejilla.tamIcono = tam
        dock.tamIcono = tam
        dock.columnas = Ajustes.i(this, Ajustes.COLUMNAS_DOCK)
        vistazo.visibility = if (Ajustes.b(this, Ajustes.VISTAZO)) View.VISIBLE else View.GONE
        listaInicio = Escritorio.inicio(this)
        listaDock = Escritorio.dock(this)
        pintarInicio()
        ponerBarra()
        cajon.recargar()
        centro.construir()
        actualizarVistazo(null)
        iconosOscuros = null
        actualizarBarras()
    }

    /** Las apps han cambiado (instaladas, quitadas, iconos nuevos): fuera las que ya no están. */
    private fun refrescar() {
        if (Apps.cargadas) {
            fun falta(e: Elemento?) = e is Elemento.App && !Apps.instalada(e.cn)
            var cambio = listaInicio.removeAll { falta(it.e) }
            for (i in listaDock.indices) {
                if (falta(listaDock[i])) {
                    listaDock[i] = null
                    cambio = true
                }
            }
            val carpetas = listaInicio.map { it.e } + listaDock.filterNotNull()
            for (cp in carpetas.filterIsInstance<Elemento.Carpeta>()) {
                val apps = Carpetas.apps(this, cp.id)
                if (apps.removeAll { falta(it) }) Carpetas.guardar(this, cp.id, Carpetas.nombre(this, cp.id), apps)
            }
            if (cambio) guardarListas()
        }
        poner()
        cajon.recargar()
    }

    /** Vuelve a leer lo guardado (tras cambios desde una carpeta, los ajustes o el selector de widgets). */
    private fun recargarListas() {
        listaInicio = Escritorio.inicio(this)
        listaDock = Escritorio.dock(this)
        poner()
    }

    private fun poner() {
        rejilla.poner(listaInicio) { crearVista(it, rejilla, false) }
        dock.poner(listaDock.mapIndexedNotNull { i, e -> e?.let { Pieza(it, i, 0) } }) { crearVista(it, dock, true) }
    }

    /** La vista de cada cosa: icono, carpeta (pequeña o grande) o widget. */
    private fun crearVista(p: Pieza, r: Rejilla, enDock: Boolean): View = when (val e = p.e) {
        is Elemento.Carpeta -> CarpetaVista(this, p, enDock).apply {
            conEtiqueta = r.conEtiquetas
            tamIcono = r.tamIcono
            colores(r.colorTexto, r.sombra, textoOscuro)
            poner(Carpetas.nombre(this@InicioActivity, e.id), Carpetas.apps(this@InicioActivity, e.id))
            alTocar = { app -> if (app != null) Apps.abrirElemento(this@InicioActivity, app, this) else abrirCarpeta(e.id) }
        }
        is Elemento.Widget -> WidgetMarco(this, Widgets.vista(this, e.id))
        else -> IconoVista(this).apply {
            conEtiqueta = r.conEtiquetas
            tamIcono = r.tamIcono
            colorTexto(r.colorTexto, r.sombra)
            mostrar(e, nombre(e))
            setOnClickListener { Apps.abrirElemento(this@InicioActivity, e, this) }
        }
    }

    fun nombre(e: Elemento): String = when (e) {
        is Elemento.App -> Apps.etiqueta(e.cn)
        is Elemento.Atajo -> Apps.atajoFijado(this, e)?.shortLabel?.toString() ?: ""
        is Elemento.Carpeta -> Carpetas.nombre(this, e.id)
        is Elemento.Widget -> ""
    }

    /** Colores de la pantalla de inicio según el fondo (texto claro u oscuro, como en un Pixel). */
    private fun pintarInicio() {
        val texto = if (textoOscuro) 0xDE000000.toInt() else Color.WHITE
        val sombra = !textoOscuro
        rejilla.colorTexto = texto
        rejilla.sombra = sombra
        dock.colorTexto = texto
        dock.sombra = sombra
        for (t in listOf<TextView>(fecha, linea)) {
            t.setTextColor(texto)
            if (sombra) t.setShadowLayer(dpf(3f), 0f, dpf(1f), 0x66000000) else t.setShadowLayer(0f, 0f, 0f, 0)
        }
        pildora.background = GradientDrawable().apply {
            setColor(col.pildora)
            cornerRadius = dpf(27f)
        }
        pildoraLupa.setColorFilter(col.acento)
        pildoraMicro.setColorFilter(col.texto)
        pildoraTexto.setTextColor(col.textoSec)
        poner()
    }

    private fun actualizarVistazo(bateriaIntent: Intent?) {
        val partes = mutableListOf<String>()
        if (Ajustes.b(this, Ajustes.VISTAZO_ALARMA)) {
            getSystemService(AlarmManager::class.java)?.nextAlarmClock?.let {
                if (it.triggerTime - System.currentTimeMillis() < 12 * 3600_000L) {
                    partes.add("⏰ " + DateFormat.getTimeFormat(this).format(Date(it.triggerTime)))
                }
            }
        }
        if (Ajustes.b(this, Ajustes.VISTAZO_CARGA)) {
            val i = bateriaIntent ?: try {
                registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            } catch (_: Exception) {
                null
            }
            if (i != null) {
                val estado = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val nivel = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val escala = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val pct = nivel * 100 / escala
                when (estado) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> partes.add("⚡ Cargando · $pct %")
                    BatteryManager.BATTERY_STATUS_FULL -> partes.add("⚡ Cargada")
                }
            }
        }
        linea.text = partes.joinToString("     ")
        linea.visibility = if (partes.isEmpty()) View.GONE else View.VISIBLE
    }

    /** La barra de abajo: la de Google (un widget de su app, como en HyperOS), la del Buscador o ninguna. */
    private fun ponerBarra() {
        barraGoogle?.let { abajo.removeView(it) }
        barraGoogle = null
        val modo = Ajustes.i(this, Ajustes.BARRA)
        abajo.visibility = if (modo == 2) View.GONE else View.VISIBLE
        pildora.visibility = View.VISIBLE
        if (modo != 0) return
        val id = BarraGoogle.id(this)
        val v = (if (id > 0) Widgets.vista(this, id) else null) ?: return // sin la app de Google: la del Buscador
        pildora.visibility = View.GONE
        v.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, ord, ob ->
            if (r - l != ord - ol || b - t != ob - ot) Widgets.tamano(v, r - l, b - t)
        }
        abajo.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply {
            setMargins(dp(12), 0, dp(12), dp(10))
        })
        barraGoogle = v
    }

    /**
     * La franja del gesto del Buscador, la misma que en Catapult (y con sus mismos ajustes): deslizar hacia
     * abajo empezando en ella abre el Buscador; en el resto de la pantalla, lo de «Al deslizar hacia abajo».
     */
    private fun enFranjaBuscador(x: Float, y: Float): Boolean {
        if (!Ajustes.b(this, Ajustes.GESTO_BUSCADOR)) return false
        val m = resources.displayMetrics
        val ancho = m.widthPixels * Prefs.i(this, Prefs.ZONA_ANCHO).coerceIn(30, 100) / 100f
        val alto = dp(Prefs.i(this, Prefs.ZONA_ALTO).coerceIn(32, 200))
        val arriba = (m.heightPixels * Prefs.i(this, Prefs.ZONA_POSICION).coerceIn(0, 90) / 100).coerceAtMost(m.heightPixels - alto)
        return y >= arriba && y <= arriba + alto && kotlin.math.abs(x - m.widthPixels / 2f) <= ancho / 2f
    }

    /** Vuelve el guion de «Copiar mi pantalla de inicio de HyperOS»: se junta lo que leyó y se monta. */
    private fun revisarCopia(i: Intent?) {
        if (i?.getBooleanExtra(ImportarHyperOS.EXTRA, false) != true) return
        i.removeExtra(ImportarHyperOS.EXTRA)
        Toast.makeText(this, "Montando la copia de HyperOS…", Toast.LENGTH_SHORT).show()
        val app = applicationContext
        Thread {
            // Recién arrancada, Shizuku tarda un momento en conectar.
            repeat(40) { if (!Consola.listo(app)) Thread.sleep(250) }
            val r = try {
                ImportarHyperOS.terminar(app)
            } catch (e: Throwable) {
                ImportarHyperOS.Resultado(0, 0, 0, emptyList(), "Algo ha fallado: ${e.message}")
            }
            val texto = r.resumen()
            Ajustes.sp(app).edit().putString(Ajustes.ULTIMA_COPIA, texto).apply()
            Consola.enPrincipal {
                Toast.makeText(app, texto, Toast.LENGTH_LONG).show()
                if (!isDestroyed) reconstruir()
            }
        }.start()
    }

    // ------------------------------------------------------------------ acciones

    fun abrirBuscador() {
        menu?.cerrar()
        try {
            startActivity(Intent(this, SearchActivity::class.java))
        } catch (_: Exception) {
        }
    }

    private fun buscarPorVoz() {
        for (i in listOf(Intent(RecognizerIntent.ACTION_WEB_SEARCH), Intent(Intent.ACTION_VOICE_COMMAND))) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
        abrirBuscador()
    }

    private fun abrirCalendario() {
        val intentos = listOf(
            Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR),
        )
        for (i in intentos) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    private fun nuevoMenu(): Menu {
        menu?.cerrar()
        return Menu(this, col).also { menu = it }
    }

    private fun menuInicio() {
        val m = nuevoMenu()
        val celda = if (rejilla.dentro(toqueX, toqueY)) rejilla.celdaEn(toqueX, toqueY) else null
        m.opcion(R.drawable.ic_widgets, "Añadir widget") {
            val i = Intent(this, ElegirWidgetActivity::class.java)
                .putExtra(ElegirWidgetActivity.ANCHO, rejilla.anchoCelda())
                .putExtra(ElegirWidgetActivity.ALTO, rejilla.altoCelda())
            if (celda != null) i.putExtra(ElegirWidgetActivity.X, celda.first).putExtra(ElegirWidgetActivity.Y, celda.second)
            startActivity(i)
        }
        m.opcion(R.drawable.ic_carpeta, "Nueva carpeta") { nuevaCarpeta(celda) }
        m.opcion(R.drawable.ic_pincel, "Fondo de pantalla") {
            try {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo de pantalla"))
            } catch (_: Exception) {
            }
        }
        m.opcion(R.drawable.ic_editar, "Editar centro de control") {
            startActivity(Intent(this, EditarCentroActivity::class.java))
        }
        m.opcion(R.drawable.ic_ajustes, "Ajustes de inicio") {
            startActivity(Intent(this, PreferenciasActivity::class.java))
        }
        m.mostrarEn(raiz, toqueX.toInt(), toqueY.toInt(), toqueY.toInt())
    }

    private fun nuevaCarpeta(celda: Pair<Int, Int>?) {
        val cols = rejilla.columnas
        val filas = rejilla.filas
        val sitio = celda?.takeIf { Escritorio.cabe(listaInicio, it.first, it.second, 1, 1, cols, filas, null) }
            ?: Escritorio.libre(listaInicio, cols, filas, 1, 1)
        if (sitio == null) {
            Toast.makeText(this, "No queda sitio en la pantalla de inicio", Toast.LENGTH_SHORT).show()
            return
        }
        val c = Carpetas.nueva(this, "Carpeta", emptyList())
        listaInicio.add(Pieza(c, sitio.first, sitio.second))
        guardarListas()
        poner()
        abrirCarpeta(c.id, renombrar = true)
    }

    private fun anadirAtajos(m: Menu, e: Elemento.App, v: View) {
        val dpi = resources.displayMetrics.densityDpi
        for (si in Apps.atajos(this, e.cn)) {
            val icono = try {
                Apps.la(this).getShortcutIconDrawable(si, dpi)
            } catch (_: Exception) {
                null
            }
            m.atajo(icono, si.shortLabel ?: si.longLabel ?: "") { Apps.abrirAtajo(this, si, v) }
        }
    }

    /** Mantener pulsado algo de la pantalla de inicio o del dock. */
    private fun menuPieza(p: Pieza, v: View, r: Rejilla) {
        val m = nuevoMenu()
        when (val e = p.e) {
            is Elemento.App, is Elemento.Atajo -> {
                if (e is Elemento.App) anadirAtajos(m, e, v)
                m.opcion(R.drawable.ic_quitar, "Quitar") { quitar(r, p) }
                if (e is Elemento.App) {
                    m.opcion(R.drawable.ic_pincel, "Cambiar icono") { elegirIcono(e) }
                    m.opcion(R.drawable.ic_info, "Información de la app") { Apps.infoApp(this, e.cn.packageName) }
                    if (desinstalable(e.cn.packageName)) m.opcion(R.drawable.ic_papelera, "Desinstalar") { desinstalar(e.cn.packageName) }
                }
            }
            is Elemento.Carpeta -> {
                m.opcion(R.drawable.ic_carpeta, "Abrir") { abrirCarpeta(e.id) }
                m.opcion(R.drawable.ic_editar, "Cambiar nombre") { abrirCarpeta(e.id, renombrar = true) }
                if (r === rejilla) m.opcion(R.drawable.ic_tamano, "Cambiar tamaño") { cambiarTamano(p) }
                m.opcion(R.drawable.ic_inicio, "Deshacer carpeta") { deshacerCarpeta(r, p, e) }
                m.opcion(R.drawable.ic_quitar, "Quitar carpeta") { quitar(r, p) }
            }
            is Elemento.Widget -> {
                m.opcion(R.drawable.ic_tamano, "Cambiar tamaño") { cambiarTamano(p) }
                if (Widgets.info(this, e.id)?.configure != null) {
                    m.opcion(R.drawable.ic_ajustes, "Ajustes del widget") {
                        try {
                            Widgets.host(this).startAppWidgetConfigureActivityForResult(this, e.id, 0, 77, null)
                        } catch (_: Exception) {
                            Toast.makeText(this, "Este widget no deja cambiar sus ajustes", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                m.opcion(R.drawable.ic_quitar, "Quitar widget") { quitar(r, p) }
            }
        }
        m.mostrar(raiz, v)
    }

    // ------------------------------------------------------------------ carpetas

    fun abrirCarpeta(id: String, renombrar: Boolean = false) {
        menu?.cerrar()
        carpeta?.cerrar(false)
        val c = CarpetaAbierta(this, col, id)
        c.alCerrar = {
            carpeta = null
            alCerrarCarpeta(id)
        }
        carpeta = c
        raiz.addView(c, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (renombrar) c.editarNombre()
    }

    /** Al cerrar: una carpeta vacía desaparece y una con una sola app se convierte en esa app (como en HyperOS). */
    private fun alCerrarCarpeta(id: String) {
        val apps = Carpetas.apps(this, id)
        val clave = "c:$id"
        if (apps.size <= 1) {
            val sola = apps.firstOrNull()
            listaInicio.firstOrNull { it.e.clave == clave }?.let { p ->
                if (sola == null) listaInicio.remove(p) else {
                    p.e = sola
                    p.w = 1
                    p.h = 1
                }
            }
            val i = listaDock.indexOfFirst { it?.clave == clave }
            if (i >= 0) listaDock[i] = sola
            Carpetas.borrar(this, id)
            guardarListas()
        }
        poner()
    }

    /** Mantener pulsada una app dentro de una carpeta abierta. */
    fun menuEnCarpeta(panel: CarpetaAbierta, e: Elemento, v: View) {
        val m = nuevoMenu()
        if (e is Elemento.App) anadirAtajos(m, e, v)
        m.opcion(R.drawable.ic_inicio, "Sacar a la pantalla de inicio") {
            panel.quitar(e)
            if (Escritorio.anadir(this, e)) {
                listaInicio = Escritorio.inicio(this)
                poner()
            } else {
                Toast.makeText(this, "No queda sitio en la pantalla de inicio", Toast.LENGTH_SHORT).show()
            }
        }
        m.opcion(R.drawable.ic_quitar, "Quitar de la carpeta") {
            panel.quitar(e)
            if (e is Elemento.Atajo) Apps.soltarAtajo(this, e)
            poner()
        }
        if (e is Elemento.App) {
            m.opcion(R.drawable.ic_pincel, "Cambiar icono") { elegirIcono(e) }
            m.opcion(R.drawable.ic_info, "Información de la app") { Apps.infoApp(this, e.cn.packageName) }
            if (desinstalable(e.cn.packageName)) m.opcion(R.drawable.ic_papelera, "Desinstalar") { desinstalar(e.cn.packageName) }
        }
        m.mostrar(raiz, v)
    }

    /** Las apps salen de la carpeta: la primera ocupa su sitio y las demás van a los huecos libres. */
    private fun deshacerCarpeta(r: Rejilla, p: Pieza, c: Elemento.Carpeta) {
        val apps = Carpetas.apps(this, c.id)
        val primera = apps.firstOrNull()
        if (r === dock) listaDock[p.x] = primera else if (primera != null) {
            p.e = primera
            p.w = 1
            p.h = 1
        } else {
            listaInicio.remove(p)
        }
        var sinSitio = 0
        for (e in apps.drop(1)) {
            val sitio = Escritorio.libre(listaInicio, rejilla.columnas, rejilla.filas, 1, 1)
            if (sitio == null) sinSitio++ else listaInicio.add(Pieza(e, sitio.first, sitio.second))
        }
        Carpetas.borrar(this, c.id)
        guardarListas()
        poner()
        if (sinSitio > 0) Toast.makeText(this, "$sinSitio app(s) no cabían: siguen en el cajón", Toast.LENGTH_LONG).show()
    }

    // ------------------------------------------------------------------ tamaño

    /** Marco con tiradores para agrandar o encoger una carpeta o un widget en la propia pantalla. */
    private fun cambiarTamano(p: Pieza) {
        menu?.cerrar()
        marco?.terminar()
        val e = p.e
        val (minW, minH) = if (e is Elemento.Widget) {
            Widgets.minimas(Widgets.info(this, e.id), rejilla.anchoCelda(), rejilla.altoCelda())
        } else {
            1 to 1
        }
        val m = MarcoTamano(
            this, rejilla, p, listaInicio, minW, minH,
            alCambiar = {
                (rejilla.vistaDe(p) as? CarpetaVista)?.let { it.poner(it.nombre, it.apps) }
                rejilla.requestLayout()
            },
            alTerminar = {
                marco = null
                guardarListas()
                poner()
            },
        )
        marco = m
        raiz.addView(m, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Toast.makeText(this, "Arrastra los puntos para cambiar el tamaño. Toca fuera para terminar.", Toast.LENGTH_SHORT).show()
    }

    fun menuCajon(e: Elemento.App, v: IconoVista) {
        val m = nuevoMenu()
        anadirAtajos(m, e, v)
        m.opcion(R.drawable.ic_inicio, "Añadir a inicio") {
            if (Escritorio.anadir(this, e)) {
                recargarListas()
                Toast.makeText(this, "Añadida a la pantalla de inicio", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Ya está en inicio o no queda sitio", Toast.LENGTH_SHORT).show()
            }
        }
        m.opcion(R.drawable.ic_pincel, "Cambiar icono") { elegirIcono(e) }
        m.opcion(R.drawable.ic_info, "Información de la app") { Apps.infoApp(this, e.cn.packageName) }
        m.opcion(R.drawable.ic_ocultar, "Ocultar del cajón") {
            Ajustes.ocultar(this, e.clave, true)
            cambiosVistos = Ajustes.cambios
            cajon.recargar()
            Toast.makeText(this, "Oculta. Se recupera en Ajustes › Apps ocultas", Toast.LENGTH_LONG).show()
        }
        if (desinstalable(e.cn.packageName)) m.opcion(R.drawable.ic_papelera, "Desinstalar") { desinstalar(e.cn.packageName) }
        m.mostrar(raiz, v)
    }

    private fun elegirIcono(e: Elemento.App) {
        startActivity(Intent(this, ElegirIconoActivity::class.java).putExtra(ElegirIconoActivity.CLAVE, e.clave))
    }

    private fun desinstalable(p: String): Boolean = try {
        val f = packageManager.getApplicationInfo(p, 0).flags
        f and ApplicationInfo.FLAG_SYSTEM == 0 || f and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    } catch (_: Exception) {
        false
    }

    private fun desinstalar(p: String) {
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$p")))
        } catch (_: Exception) {
            Apps.infoApp(this, p)
        }
    }

    private fun guardarListas() {
        Escritorio.guardarInicio(this, listaInicio)
        Escritorio.guardarDock(this, listaDock)
    }

    private fun quitar(r: Rejilla, p: Pieza) {
        if (r === dock) listaDock[p.x] = null else listaInicio.remove(p)
        guardarListas()
        when (val e = p.e) {
            is Elemento.Atajo -> Apps.soltarAtajo(this, e)
            is Elemento.Widget -> Widgets.borrar(this, e.id)
            is Elemento.Carpeta -> {
                val dentro = Carpetas.apps(this, e.id)
                Carpetas.borrar(this, e.id)
                dentro.filterIsInstance<Elemento.Atajo>().forEach { Apps.soltarAtajo(this, it) }
            }
            else -> Unit
        }
        poner()
    }

    /**
     * Se ha soltado algo arrastrado:
     * - Sobre una carpeta: entra en ella. Icono sobre el centro de otro icono: carpeta nueva con los dos.
     * - En un hueco: se mueve ahí. Sobre otro icono (fuera del centro): se cambian de sitio.
     * - Al dock solo van iconos y carpetas de una casilla.
     */
    private fun soltar(origen: Rejilla, p: Pieza, v: View, x: Float, y: Float) {
        val destino = listOf(rejilla, dock).firstOrNull { it.dentro(x, y) } ?: return
        val desdeDock = origen === dock
        val alDock = destino === dock
        val bajo = destino.piezaEn(x, y)?.takeIf { if (desdeDock && alDock) it.x != p.x else it !== p }

        fun quitarDelOrigen() {
            if (desdeDock) listaDock[p.x] = null else listaInicio.remove(p)
        }

        fun cambiarEnDestino(q: Pieza, e: Elemento) {
            if (alDock) listaDock[q.x] = e else q.e = e
        }

        val bajoE = bajo?.e
        when {
            bajo != null && p.e.esIcono && bajoE is Elemento.Carpeta -> {
                val apps = Carpetas.apps(this, bajoE.id)
                if (apps.none { it.clave == p.e.clave }) apps.add(p.e)
                Carpetas.guardar(this, bajoE.id, Carpetas.nombre(this, bajoE.id), apps)
                quitarDelOrigen()
            }
            bajo != null && bajoE != null && p.e.esIcono && bajoE.esIcono && destino.cercaDelCentro(x, y) -> {
                val c = Carpetas.nueva(this, "Carpeta", listOf(bajoE, p.e))
                cambiarEnDestino(bajo, c)
                quitarDelOrigen()
            }
            alDock -> {
                if (p.w != 1 || p.h != 1 || p.e is Elemento.Widget) {
                    Toast.makeText(this, "En el dock solo caben iconos y carpetas pequeñas", Toast.LENGTH_SHORT).show()
                    return
                }
                val j = destino.celdaEn(x, y).first
                if (j >= listaDock.size) return
                val ocupante = listaDock[j]
                if (desdeDock) {
                    listaDock[p.x] = ocupante
                    listaDock[j] = p.e
                } else {
                    listaDock[j] = p.e
                    if (ocupante != null) p.e = ocupante else listaInicio.remove(p)
                }
            }
            else -> {
                val (nx, ny) = destino.destinoPara(p, v, x, y)
                val cols = rejilla.columnas
                val filas = rejilla.filas
                if (desdeDock) {
                    val ahi = listaInicio.firstOrNull { it.ocupa(nx, ny) }
                    when {
                        ahi == null -> {
                            listaInicio.add(Pieza(p.e, nx, ny))
                            listaDock[p.x] = null
                        }
                        ahi.w == 1 && ahi.h == 1 && ahi.e !is Elemento.Widget -> {
                            listaDock[p.x] = ahi.e
                            ahi.e = p.e
                        }
                        else -> return
                    }
                } else if (Escritorio.cabe(listaInicio, nx, ny, p.w, p.h, cols, filas, p)) {
                    p.x = nx
                    p.y = ny
                } else {
                    val otro = listaInicio.firstOrNull { it !== p && it.ocupa(nx, ny) } ?: return
                    if (p.w != 1 || p.h != 1 || otro.w != 1 || otro.h != 1) return
                    val ox = otro.x
                    val oy = otro.y
                    otro.x = p.x
                    otro.y = p.y
                    p.x = ox
                    p.y = oy
                }
            }
        }
        guardarListas()
        // Tras la animación de vuelta de lo arrastrado.
        raiz.postDelayed({ poner() }, 160)
    }

    // ------------------------------------------------------------------ gestos

    /** Raíz que reconoce deslizar hacia arriba (cajón) y hacia abajo en la pantalla de inicio. */
    @SuppressLint("ViewConstructor")
    private inner class Raiz : FrameLayout(this@InicioActivity) {
        private var objetivo: Deslizable? = null

        private val arrastre = Arrastre(
            context,
            puedeEmpezar = { menu?.mostrando != true && carpeta == null && marco == null },
            empezar = { dy ->
                objetivo = if (dy < 0) {
                    desCajon
                } else if (enFranjaBuscador(toqueX, toqueY)) {
                    abrirBuscador()
                    null
                } else {
                    when (Ajustes.i(this@InicioActivity, Ajustes.DESLIZAR_ABAJO)) {
                        1 -> { abrirBuscador(); null }
                        2 -> { Bloqueo.soltarPara(this@InicioActivity) { Sistema.abrirNotificaciones(this@InicioActivity) }; null }
                        else -> { centro.refrescar(); desCentro }
                    }
                }
                objetivo?.empezar()
            },
            mover = { objetivo?.mover(it) },
            soltar = { v ->
                objetivo?.soltar(v)
                objetivo = null
            },
        )

        private fun panelAbierto() = desCajon.abierto || desCentro.abierto

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                toqueX = ev.rawX
                toqueY = ev.rawY
            }
            return super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean =
            if (!arrastre.activo && panelAbierto()) false else arrastre.interceptar(ev)

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean =
            if (!arrastre.activo && panelAbierto()) false else arrastre.tocar(ev)
    }

    companion object {
        @Suppress("DEPRECATION")
        private const val BASE_FLAGS = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}
