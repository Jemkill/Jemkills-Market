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
    private lateinit var fecha: TextClock
    private lateinit var linea: TextView
    private lateinit var rejilla: Rejilla
    private lateinit var dock: Rejilla
    private lateinit var pildora: LinearLayout
    private lateinit var pildoraTexto: TextView
    private lateinit var pildoraLupa: ImageView
    private lateinit var pildoraMicro: ImageView
    lateinit var cajon: Cajon
    lateinit var centro: CentroControl
    lateinit var desCajon: Deslizable
    lateinit var desCentro: Deslizable

    private lateinit var col: Colores
    private var textoOscuro = false
    private var listaInicio: MutableList<Elemento?> = mutableListOf()
    private var listaDock: MutableList<Elemento?> = mutableListOf()
    private var menu: Menu? = null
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
        Apps.escuchar(oyenteApps)
        try {
            WallpaperManager.getInstance(this).addOnColorsChangedListener(oyenteFondo, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { atras() }
        }
    }

    override fun onResume() {
        super.onResume()
        reanudada = true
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
        menu?.cerrar()
        try {
            unregisterReceiver(bateria)
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Botón de inicio: se cierran el cajón y el centro de control (con animación si ya estábamos aquí).
        if (intent.action == Intent.ACTION_MAIN) {
            menu?.cerrar()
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
        val vistazo = LinearLayout(this).apply {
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
            r.alPulsar = { e, v -> Apps.abrirElemento(this, e, v) }
            r.alMantener = { e, v, i -> menuElemento(e, v, r, i) }
            r.alEmpezarMover = { menu?.cerrar() }
            r.alSoltar = { o, i, x, y -> soltar(o, i, x, y) }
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
        inicio.addView(pildora, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply {
            setMargins(dp(20), dp(4), dp(20), dp(14))
        })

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
        val columnas = Ajustes.i(this, Ajustes.COLUMNAS)
        rejilla.columnas = columnas
        rejilla.filas = Ajustes.i(this, Ajustes.FILAS)
        rejilla.conEtiquetas = Ajustes.b(this, Ajustes.NOMBRES_INICIO)
        dock.columnas = columnas
        listaInicio = Escritorio.inicio(this)
        listaDock = Escritorio.dock(this)
        pintarInicio()
        cajon.recargar()
        centro.construir()
        actualizarVistazo(null)
        iconosOscuros = null
        actualizarBarras()
    }

    /** Las apps han cambiado (instaladas, quitadas, iconos nuevos). */
    private fun refrescar() {
        if (Apps.cargadas) {
            fun limpiar(l: MutableList<Elemento?>): Boolean {
                var cambio = false
                for (i in l.indices) {
                    val e = l[i]
                    if (e is Elemento.App && !Apps.instalada(e.cn)) {
                        l[i] = null
                        cambio = true
                    }
                }
                return cambio
            }
            if (limpiar(listaInicio)) Escritorio.guardarInicio(this, listaInicio)
            if (limpiar(listaDock)) Escritorio.guardarDock(this, listaDock)
        }
        poner()
        cajon.recargar()
    }

    private fun poner() {
        rejilla.poner(listaInicio, this::nombre)
        dock.poner(listaDock, this::nombre)
    }

    private fun nombre(e: Elemento): String = when (e) {
        is Elemento.App -> Apps.etiqueta(e.cn)
        is Elemento.Atajo -> Apps.atajoFijado(this, e)?.shortLabel?.toString() ?: ""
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

    private fun menuElemento(e: Elemento, v: IconoVista, origen: Rejilla, i: Int) {
        val m = nuevoMenu()
        if (e is Elemento.App) anadirAtajos(m, e, v)
        m.opcion(R.drawable.ic_quitar, "Quitar") { quitar(origen, i) }
        if (e is Elemento.App) {
            m.opcion(R.drawable.ic_pincel, "Cambiar icono") { elegirIcono(e) }
            m.opcion(R.drawable.ic_info, "Información de la app") { Apps.infoApp(this, e.cn.packageName) }
            if (desinstalable(e.cn.packageName)) m.opcion(R.drawable.ic_papelera, "Desinstalar") { desinstalar(e.cn.packageName) }
        }
        m.mostrar(raiz, v)
    }

    fun menuCajon(e: Elemento.App, v: IconoVista) {
        val m = nuevoMenu()
        anadirAtajos(m, e, v)
        m.opcion(R.drawable.ic_inicio, "Añadir a inicio") {
            if (Escritorio.anadir(this, e)) {
                listaInicio = Escritorio.inicio(this)
                poner()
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

    private fun listaDe(r: Rejilla) = if (r === dock) listaDock else listaInicio

    private fun guardarListas() {
        Escritorio.guardarInicio(this, listaInicio)
        Escritorio.guardarDock(this, listaDock)
    }

    private fun quitar(r: Rejilla, i: Int) {
        val l = listaDe(r)
        val e = l.getOrNull(i) ?: return
        l[i] = null
        guardarListas()
        if (e is Elemento.Atajo) Apps.soltarAtajo(this, e)
        poner()
    }

    /** Se ha soltado un icono arrastrado: se cambia por lo que haya en la casilla de destino. */
    private fun soltar(origen: Rejilla, i: Int, x: Float, y: Float) {
        val destino = listOf(rejilla, dock).firstOrNull { it.indiceEn(x, y) != null } ?: return
        val j = destino.indiceEn(x, y) ?: return
        val lo = listaDe(origen)
        val ld = listaDe(destino)
        if (lo === ld && i == j) return
        val movido = lo[i]
        lo[i] = ld[j]
        ld[j] = movido
        guardarListas()
        // Tras la animación de vuelta del icono arrastrado.
        raiz.postDelayed({ poner() }, 160)
    }

    // ------------------------------------------------------------------ gestos

    /** Raíz que reconoce deslizar hacia arriba (cajón) y hacia abajo en la pantalla de inicio. */
    @SuppressLint("ViewConstructor")
    private inner class Raiz : FrameLayout(this@InicioActivity) {
        private var objetivo: Deslizable? = null

        private val arrastre = Arrastre(
            context,
            puedeEmpezar = { menu?.mostrando != true },
            empezar = { dy ->
                objetivo = if (dy < 0) {
                    desCajon
                } else {
                    when (Ajustes.i(this@InicioActivity, Ajustes.DESLIZAR_ABAJO)) {
                        1 -> { abrirBuscador(); null }
                        2 -> { Sistema.abrirNotificaciones(this@InicioActivity); null }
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
