package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.Haptica
import com.atajosbotones.app.logica.golpe
import com.atajosbotones.app.logica.mantenerPulsado
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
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
import android.view.ScaleGestureDetector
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
import com.atajosbotones.app.logica.Modos
import com.atajosbotones.app.logica.Momento
import com.atajosbotones.app.logica.Momentos
import com.atajosbotones.app.buscador.Prefs
import com.atajosbotones.app.buscador.SearchActivity
import java.util.Date

/**
 * La pantalla de inicio, al estilo de un Pixel: «De un vistazo» (fecha, próxima alarma y carga) arriba,
 * las apps en una rejilla, el dock y la barra de búsqueda abajo.
 * - Deslizar hacia arriba: cajón de apps.
 * - Deslizar hacia abajo: por la mitad izquierda, las notificaciones; por la derecha, el centro de control
 *   (como en HyperOS, pero con el aspecto de Catapult). En los ajustes se puede cambiar por el Buscador.
 * - Mantener pulsado un hueco: fondo de pantalla y ajustes.
 * - Deslizar a los lados: otra página. Pellizcar hacia dentro: modo edición (páginas, widgets, apps, fondo).
 */
class InicioActivity : Activity() {

    private lateinit var raiz: Raiz
    private lateinit var inicio: LinearLayout
    private lateinit var menosUno: MenosUno
    private lateinit var vistazo: LinearLayout
    private lateinit var fecha: TextClock
    private lateinit var linea: TextView
    private lateinit var paginador: Paginador
    private lateinit var puntos: Puntos
    private val rejillas = mutableListOf<Rejilla>()
    private var listas: MutableList<MutableList<Pieza>> = mutableListOf(mutableListOf())
    private lateinit var barraEdicion: LinearLayout
    private var editando = false

    /** La página a la vista. */
    private val pag get() = paginador.pagina.coerceIn(0, (rejillas.size - 1).coerceAtLeast(0))
    private val rejilla get() = rejillas[pag]
    private var listaInicio: MutableList<Pieza>
        get() = listas[pag]
        set(v) {
            listas[pag] = v
        }

    // Arrastrar una app desde el cajón hasta la pantalla de inicio.
    private var deCajon: Elemento? = null
    private var deCajonMovido = false
    private var flotante: View? = null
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
    lateinit var notificaciones: PanelNotificaciones
    lateinit var desNotif: Deslizable

    private lateinit var col: Colores
    private var textoOscuro = false
    private var listaDock: MutableList<Elemento?> = mutableListOf()
    private var menu: Menu? = null
    private var carpeta: CarpetaAbierta? = null
    private var marco: MarcoTamano? = null
    private var cambiosVistos = -1
    private var modoNoche = 0
    private var reanudada = false
    private var pausadaEn = 0L
    private var toqueX = 0f
    private var toqueY = 0f
    private var iconosOscuros: Boolean? = null
    private var margenArriba = 0 // alto de la barra de estado

    private val oyenteApps: () -> Unit = { refrescar() }
    private val oyenteFondo = WallpaperManager.OnColorsChangedListener { _, cual ->
        if (cual and WallpaperManager.FLAG_SYSTEM != 0) {
            textoOscuro = Colores.fondoClaro(this)
            // El icono de Catapult sigue los colores del fondo.
            Iconos.olvidarPaquete(packageName)
            reconstruir()
            pintarInicio()
            actualizarBarras()
        }
    }
    private val bateria = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = actualizarVistazo(i)
    }

    /** Cada minuto, solo con la pantalla de inicio delante: ¿toca enseñar otras páginas? */
    private val minuto = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = revisarMomentos()
    }
    private val alCambiarShh: () -> Unit = { if (reanudada) revisarMomentos() }

    /** Las páginas escondidas la última vez que se miró (null: aún no se ha mirado). */
    private var escondidas: Set<Int>? = null

    /** Las apps que un modo de concentración dejaba ver en el cajón la última vez ([Modos.firmaCajon]). */
    private var modoCajon: String? = null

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
        Momentos.oyentes.add(alCambiarShh)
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
        GestosNavegacion.enInicio = this
        // Con Shizuku: el panel de HyperOS no baja mientras se ve la pantalla de inicio (en el cajón, sí).
        bloquearSiToca()
        ponerFranjaSuperior()
        Guardian.revisarSiToca(this)
        com.atajosbotones.app.tesela.datos.Actividad.alVolver(this)
        // La guía de «Primeros pasos», una vez y solo si falta algo. Con espera: tras instalar o actualizar,
        // Shizuku tarda un poco en conectar y parecería que falta.
        raiz.postDelayed({ if (reanudada) PrimerosPasosActivity.abrirSiHaceFalta(this) }, 3000)
        PasarDeTesela.pasar(this)
        if (cambiosVistos != Ajustes.cambios) reconstruir()
        revisarMomentos()
        try {
            androidx.core.content.ContextCompat.registerReceiver(
                this, minuto, IntentFilter(Intent.ACTION_TIME_TICK), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        } catch (_: Exception) {
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(bateria, IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(bateria, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
        }
        actualizarVistazo(null)
        if (desCentro.abierto) centro.refrescar()
        if (desNotif.abierto) notificaciones.refrescar()
        menosUno.alReanudar()
        Insignias.iniciar(this, raiz)
    }

    override fun onPause() {
        super.onPause()
        reanudada = false
        pausadaEn = android.os.SystemClock.elapsedRealtime()
        if (GestosNavegacion.enInicio === this) GestosNavegacion.enInicio = null
        FranjaSuperior.alInicio(null, false)
        Bloqueo.salir(this)
        menu?.cerrar()
        marco?.terminar()
        try {
            unregisterReceiver(minuto)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(bateria)
        } catch (_: Exception) {
        }
    }

    override fun onWindowFocusChanged(conFoco: Boolean) {
        super.onWindowFocusChanged(conFoco)
        // Al volver de bajar el panel del sistema a propósito (mosaico o gesto «Notificaciones»).
        if (conFoco) bloquearSiToca()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        revisarCopia(intent)
        // Botón de inicio: se cierran el cajón y el centro de control (con animación si ya estábamos aquí).
        if (intent.action == Intent.ACTION_MAIN) {
            // Con la pantalla de inicio ya delante, Android la pausa un instante antes de avisar del botón.
            val aqui = reanudada || android.os.SystemClock.elapsedRealtime() - pausadaEn < 300
            menu?.cerrar()
            carpeta?.cerrar(aqui)
            marco?.terminar()
            val yaAqui = !algoEncima() && aqui
            if (desNotif.abierto) desNotif.cerrar(aqui)
            if (desCajon.abierto) desCajon.cerrar(aqui)
            if (desCentro.abierto) desCentro.cerrar(aqui)
            if (menosUno.abierto) menosUno.cerrar(aqui)
            // Pulsar inicio ya en la pantalla de inicio: sale del modo edición o vuelve a la primera página.
            if (yaAqui) {
                if (editando) salirEdicion() else if (pag != principal()) paginador.ir(principal())
            }
        }
    }

    /** ¿Hay algo abierto encima de la pantalla de inicio? (cajón, paneles, pantalla −1 o una carpeta) */
    fun algoEncima() = desCajon.abierto || desCentro.abierto || desNotif.abierto || menosUno.abierto || carpeta != null

    /** Con el cajón abierto del todo, la franja de accesibilidad sobre la barra de estado (ver [FranjaSuperior]). */
    private fun ponerFranjaSuperior() {
        // Se queda mientras el cajón esté abierto, aunque baje un panel: quitarla en mitad del deslizamiento
        // cortaría el gesto que lo está bajando.
        FranjaSuperior.alInicio(if (reanudada) this else null, desCajon.progreso >= 1f)
    }

    /**
     * Lo que baja al deslizar hacia abajo desde [x]: mitad izquierda, las notificaciones; derecha, el centro
     * de control. Lo deja preparado (empezado) y lo devuelve.
     */
    fun panelSegunLado(x: Float): Deslizable {
        val izquierda = x < resources.displayMetrics.widthPixels / 2f
        val d = if (izquierda) {
            notificaciones.refrescar()
            desNotif
        } else {
            centro.refrescar()
            desCentro
        }
        return d
    }

    /** Abre del todo las notificaciones (izquierda) o el centro de control (derecha), sin gesto. */
    fun abrirPanel(izquierda: Boolean) {
        if (desCajon.abierto || desCentro.abierto || desNotif.abierto || carpeta != null) return
        menu?.cerrar()
        val d = panelSegunLado(if (izquierda) 0f else resources.displayMetrics.widthPixels.toFloat())
        d.abrir()
    }

    /** Doble toque en un hueco: el primer toque no hace nada; el segundo, si llega a tiempo, el gesto. */
    private var ultimoToque = 0L
    private var ultimoX = 0f
    private var ultimoY = 0f

    private fun tocarHueco() {
        val ahora = android.os.SystemClock.uptimeMillis()
        val cerca = kotlin.math.hypot(toqueX - ultimoX, toqueY - ultimoY) < dp(48)
        if (ahora - ultimoToque < android.view.ViewConfiguration.getDoubleTapTimeout() + 100 && cerca) {
            ultimoToque = 0L
            AccionesInicio.ejecutar(this, Ajustes.GESTO_DOBLE)
        } else {
            ultimoToque = ahora
            ultimoX = toqueX
            ultimoY = toqueY
        }
    }

    /** La franja de arriba empieza a bajar un panel (encima del cajón, si está abierto). */
    fun abrirPanelDesdeArriba(x: Float): Deslizable? {
        if (desCentro.abierto || desNotif.abierto || carpeta != null) return null
        menu?.cerrar()
        val d = panelSegunLado(x)
        d.empezar()
        return d
    }

    override fun onDestroy() {
        FranjaSuperior.alInicio(null, false)
        Insignias.parar()
        Apps.dejarDeEscuchar(oyenteApps)
        Momentos.oyentes.remove(alCambiarShh)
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
            desCentro.abierto -> desCentro.cerrar()
            desNotif.abierto -> desNotif.cerrar()
            desCajon.abierto -> desCajon.cerrar()
            menosUno.abierto -> menosUno.cerrar()
            editando -> salirEdicion()
            pag != principal() -> paginador.ir(principal())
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
        val panel = desCajon.progreso > 0.5f || desCentro.progreso > 0.5f || desNotif.progreso > 0.5f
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
            mantenerPulsado {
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

        paginador = Paginador(this).apply {
            alCambiar = { puntos.actual = puesto(it) }
            alMantenerHueco = { menuInicio() }
            alTocarHueco = { if (editando) menuInicio() else tocarHueco() }
        }
        inicio.addView(paginador, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        puntos = Puntos(this)
        inicio.addView(puntos, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)))

        dock = Rejilla(this).apply {
            conEtiquetas = false
            filas = 1
            setPadding(dp(8), 0, dp(8), 0)
        }
        inicio.addView(dock, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(80)))

        prepararRejilla(dock)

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
        barraEdicion = crearBarraEdicion()
        abajo.addView(barraEdicion, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(10), dp(2), dp(10), dp(10))
        })
        inicio.addView(abajo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        raiz.addView(inicio, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Pantalla −1: entra desde la izquierda y la de inicio se aparta un poco y se oscurece.
        menosUno = MenosUno(this) { p ->
            inicio.translationX = p * raiz.width * 0.25f
            inicio.alpha = 1f - p * 0.6f
        }
        raiz.addView(menosUno, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        paginador.menosUno = if (Ajustes.b(this, Ajustes.MENOS_UNO)) menosUno else null
        cajon = Cajon(this)
        raiz.addView(cajon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        centro = CentroControl(this) { desCentro }
        raiz.addView(centro, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        notificaciones = PanelNotificaciones(this) { desNotif }
        raiz.addView(notificaciones, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val alto = { raiz.height }
        desCajon = Deslizable(cajon, desdeArriba = false, alto = alto) { p -> alMoverPanel(p) }
        desCajon.alCerrar = { cajon.alPrincipio() }
        desCentro = Deslizable(centro, desdeArriba = true, alto = alto) { p -> alMoverPanel(p) }
        desNotif = Deslizable(notificaciones, desdeArriba = true, alto = alto) { p -> alMoverPanel(p) }
        // Después de crear los tres: fijar() avisa a alMoverPanel, que mira los tres.
        desCajon.fijar(0f)
        desCentro.fijar(0f)
        desNotif.fijar(0f)
        notificaciones.lateral.otro = { centro to desCentro }
        centro.lateral.otro = { notificaciones to desNotif }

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
            margenArriba = arriba
            inicio.setPadding(0, arriba, 0, abajo)
            cajon.aplicarInsets(arriba, abajo)
            centro.aplicarInsets(arriba, abajo)
            notificaciones.aplicarInsets(arriba, abajo)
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
    /**
     * El panel de HyperOS (notificaciones y su centro de control) se bloquea mientras se ve Catapult, también
     * con el cajón abierto: ahí deslizar hacia abajo desde arriba baja el centro de control de Catapult.
     */
    private fun bloquearSiToca() {
        if (reanudada && !Bloqueo.puesto) Bloqueo.entrar(this)
    }

    /** Con el cajón abierto, el toque empezó arriba del todo (barra de estado o la de búsqueda del cajón). */
    private fun arribaDelCajon(y: Float) =
        desCajon.abierto && !desCentro.abierto && !desNotif.abierto && carpeta == null && y < margenArriba + dp(96)

    private fun alMoverPanel(p: Float) {
        bloquearSiToca()
        ponerFranjaSuperior()
        val maximo = maxOf(desCajon.progreso, desCentro.progreso, desNotif.progreso)
        // Con un panel abierto del todo, la pantalla de inicio ni se pinta.
        inicio.visibility = if (maximo >= 1f) View.INVISIBLE else View.VISIBLE
        inicio.alpha = 1f - maximo
        actualizarBarras()
    }

    /** Vuelve a montarlo todo con los ajustes actuales (columnas, colores, nombres…). */
    private fun reconstruir() {
        cambiosVistos = Ajustes.cambios
        col = Colores(this)
        paginador.menosUno = if (Ajustes.b(this, Ajustes.MENOS_UNO)) menosUno else { menosUno.cerrar(false); null }
        listas = Escritorio.todas(this)
        montarPaginas()
        val tam = dp(52 * Ajustes.i(this, Ajustes.ICONO_INICIO) / 100)
        dock.tamIcono = tam
        dock.columnas = Ajustes.i(this, Ajustes.COLUMNAS_DOCK)
        vistazo.visibility = if (Ajustes.b(this, Ajustes.VISTAZO)) View.VISIBLE else View.GONE
        listaDock = Escritorio.dock(this)
        pintarInicio()
        ponerBarra()
        cajon.recargar()
        centro.construir()
        notificaciones.construir()
        actualizarVistazo(null)
        iconosOscuros = null
        actualizarBarras()
    }

    /** Una rejilla por página (se reutilizan las que ya hay) con los ajustes de la pantalla de inicio. */
    private fun montarPaginas() {
        while (rejillas.size > listas.size) {
            paginador.removeView(rejillas.removeAt(rejillas.size - 1))
        }
        while (rejillas.size < listas.size) {
            val r = Rejilla(this).apply { setPadding(dp(8), 0, dp(8), 0) }
            prepararRejilla(r)
            rejillas.add(r)
            paginador.addView(r)
        }
        val tam = dp(52 * Ajustes.i(this, Ajustes.ICONO_INICIO) / 100)
        for (r in rejillas) {
            r.columnas = Ajustes.i(this, Ajustes.COLUMNAS)
            r.filas = Ajustes.i(this, Ajustes.FILAS)
            r.conEtiquetas = Ajustes.b(this, Ajustes.NOMBRES_INICIO)
            r.tamIcono = tam
        }
        paginador.ajustar()
        revisarMomentos()
        marcarEdicion()
    }

    /** La página a la que lleva el botón de inicio: la de un momento activo (horario, Shh) o la primera. */
    private fun principal(): Int {
        val m = Escritorio.momentos(this)
        val fuera = paginador.ocultas
        return m.indices.firstOrNull { it !in fuera && m[it] !is Momento.Siempre && m[it].activo() }
            ?: m.indices.firstOrNull { it !in fuera } ?: 0
    }

    /** Esconde las páginas que ahora no tocan y, si eso ha cambiado, va a la que toca. Editando se ven todas. */
    private fun revisarMomentos() {
        val firma = Modos.firmaCajon(this)
        if (firma != modoCajon) {
            modoCajon = firma
            cajon.recargar()
        }
        val fuera = if (editando) emptySet() else Escritorio.escondidas(this)
        paginador.ocultas = fuera
        puntos.total = paginador.cuantas
        puntos.actual = paginador.puesto(pag)
        puntos.visibility = if (paginador.cuantas > 1 || editando) View.VISIBLE else View.GONE
        if (editando || fuera == escondidas) return
        val primera = escondidas == null
        escondidas = fuera
        if (!primera || fuera.isNotEmpty() || principal() != 0) paginador.ir(principal(), false)
    }

    private fun prepararRejilla(r: Rejilla) {
        r.alMantener = { p, v -> menuPieza(p, v, r) }
        r.alEmpezarMover = { menu?.cerrar() }
        r.fija = { bloqueada() }
        r.alSoltar = { o, p, v, x, y -> soltar(o, p, v, x, y) }
    }

    /** Las apps han cambiado (instaladas, quitadas, iconos nuevos): fuera las que ya no están. */
    private fun refrescar() {
        if (Apps.cargadas) {
            fun falta(e: Elemento?) = e is Elemento.App && !Apps.instalada(e.cn)
            var cambio = false
            for (l in listas) if (l.removeAll { falta(it.e) }) cambio = true
            for (i in listaDock.indices) {
                if (falta(listaDock[i])) {
                    listaDock[i] = null
                    cambio = true
                }
            }
            val carpetas = listas.flatten().map { it.e } + listaDock.filterNotNull()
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
        listas = Escritorio.todas(this)
        listaDock = Escritorio.dock(this)
        montarPaginas()
        poner()
    }

    private fun poner() {
        rejillas.forEachIndexed { i, r -> r.poner(listas.getOrElse(i) { mutableListOf() }) { crearVista(it, r, false) } }
        dock.poner(listaDock.mapIndexedNotNull { i, e -> e?.let { Pieza(it, i, 0) } }) { crearVista(it, dock, true) }
    }

    /** La vista de cada cosa: icono, carpeta (pequeña o grande) o widget. */
    private fun crearVista(p: Pieza, r: Rejilla, enDock: Boolean): View = when (val e = p.e) {
        is Elemento.Carpeta -> CarpetaVista(this, p, enDock).apply {
            conEtiqueta = r.conEtiquetas
            tamIcono = r.tamIcono
            colores(r.colorTexto, r.sombra, FondoCarpeta.de(this@InicioActivity, e.id).pintura(this@InicioActivity, textoOscuro))
            poner(Carpetas.nombre(this@InicioActivity, e.id), Carpetas.apps(this@InicioActivity, e.id))
            alTocar = { app -> if (app != null) Apps.abrirElemento(this@InicioActivity, app, this) else abrirCarpeta(e.id) }
        }
        is Elemento.Widget -> WidgetMarco(this, Widgets.vista(this, e.id))
        is Elemento.Pila -> PilaWidgets(this, e.ids)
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
        is Elemento.Widget, is Elemento.Pila -> ""
    }

    /** Colores de la pantalla de inicio según el fondo (texto claro u oscuro, como en un Pixel). */
    private fun pintarInicio() {
        val texto = if (textoOscuro) 0xDE000000.toInt() else Color.WHITE
        val sombra = !textoOscuro
        for (r in rejillas) {
            r.colorTexto = texto
            r.sombra = sombra
        }
        puntos.color = texto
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
        pintarBarraEdicion()
        marcarEdicion()
        poner()
    }

    private fun actualizarVistazo(bateriaIntent: Intent?) {
        val partes = mutableListOf<String>()
        if (Ajustes.b(this, Ajustes.VISTAZO) && Ajustes.b(this, Ajustes.VISTAZO_TIEMPO)) {
            Tiempo.texto(this)?.let { partes.add(it) }
            Tiempo.actualizarSiToca(this) { if (!isDestroyed) actualizarVistazo(null) }
        }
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
        barraEdicion.visibility = if (editando) View.VISIBLE else View.GONE
        if (editando) {
            abajo.visibility = View.VISIBLE
            pildora.visibility = View.GONE
            return
        }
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

    /** Pantalla de inicio bloqueada: nada se mueve, se añade ni se quita. */
    fun bloqueada() = Ajustes.b(this, Ajustes.INICIO_BLOQUEADO)

    private fun bloquear(si: Boolean) {
        if (si) salirEdicion()
        Ajustes.poner(this, Ajustes.INICIO_BLOQUEADO, si)
        cambiosVistos = Ajustes.cambios // no cambia nada de lo que se ve
        Toast.makeText(
            this,
            if (si) "Pantalla de inicio bloqueada. Mantén pulsado cualquier cosa para desbloquearla" else "Pantalla de inicio desbloqueada",
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun menuInicio() {
        val m = nuevoMenu()
        if (bloqueada()) {
            m.opcion(R.drawable.ic_candado, "Desbloquear inicio") { bloquear(false) }
            m.opcion(R.drawable.ic_pincel, "Fondo de pantalla") { cambiarFondo() }
            m.opcion(R.drawable.ic_ajustes, "Ajustes de inicio") { startActivity(Intent(this, PreferenciasActivity::class.java)) }
            m.mostrarEn(raiz, toqueX.toInt(), toqueY.toInt(), toqueY.toInt())
            return
        }
        val celda = if (rejilla.dentro(toqueX, toqueY)) rejilla.celdaEn(toqueX, toqueY) else null
        m.opcion(R.drawable.ic_inicio, "Añadir apps") { elegirApps(celda) }
        m.opcion(R.drawable.ic_widgets, "Añadir widget") { anadirWidget(celda) }
        m.opcion(R.drawable.ic_carpeta, "Nueva carpeta") { nuevaCarpeta(celda) }
        m.opcion(R.drawable.ic_pincel, "Fondo de pantalla") { cambiarFondo() }
        if (!editando) m.opcion(R.drawable.ic_editar, "Editar pantalla de inicio") { entrarEdicion() }
        m.opcion(R.drawable.ic_candado, "Bloquear inicio") { bloquear(true) }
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

    /** Deslizar hacia arriba sobre un icono del dock: su acción (de serie, los atajos de la app). */
    private fun deslizarEnDock(p: Pieza) {
        val clave = AccionesInicio.DOCK + p.e.clave
        val v = dock.vistaDe(p)
        if (AccionesInicio.valor(this, clave) != "atajos") {
            AccionesInicio.ejecutar(this, clave)
            return
        }
        val e = p.e
        if (e is Elemento.App && v != null && Apps.atajos(this, e.cn).isNotEmpty()) {
            v.golpe(Haptica.Golpe.MEDIO)
            val m = nuevoMenu()
            anadirAtajos(m, e, v)
            m.opcion(R.drawable.ic_arriba, "Al deslizar hacia arriba…") { elegirDeslizarDock(p) }
            m.mostrar(raiz, v)
        } else {
            desCajon.abrir()
        }
    }

    private fun elegirDeslizarDock(p: Pieza) {
        AccionesInicio.elegir(this, "Deslizar hacia arriba sobre " + nombre(p.e), AccionesInicio.DOCK + p.e.clave) {}
    }

    /** Mantener pulsado algo de la pantalla de inicio o del dock. */
    private fun menuPieza(p: Pieza, v: View, r: Rejilla) {
        val m = nuevoMenu()
        if (bloqueada()) {
            val e = p.e
            if (e is Elemento.App) {
                anadirAtajos(m, e, v)
                m.opcion(R.drawable.ic_info, "Información de la app") { Apps.infoApp(this, e.cn.packageName) }
            }
            if (e is Elemento.Carpeta) m.opcion(R.drawable.ic_carpeta, "Abrir") { abrirCarpeta(e.id) }
            m.opcion(R.drawable.ic_candado, "Desbloquear inicio") { bloquear(false) }
            m.mostrar(raiz, v)
            return
        }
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
                m.opcion(R.drawable.ic_pincel, "Fondo de la carpeta") { elegirFondoCarpeta(e.id) }
                if (r === rejilla) m.opcion(R.drawable.ic_tamano, "Cambiar tamaño") { cambiarTamano(p) }
                m.opcion(R.drawable.ic_inicio, "Deshacer carpeta") { deshacerCarpeta(r, p, e) }
                m.opcion(R.drawable.ic_quitar, "Quitar carpeta") { quitar(r, p) }
            }
            is Elemento.Widget, is Elemento.Pila -> {
                val ids = e.widgets
                val visto = PilaWidgets.actual(this, ids)
                val pila = e is Elemento.Pila
                m.opcion(R.drawable.ic_tamano, "Cambiar tamaño") { cambiarTamano(p) }
                m.opcion(R.drawable.ic_anadir, if (pila) "Añadir a la pila" else "Crear una pila") { apilar(visto) }
                if (Widgets.info(this, visto)?.configure != null) {
                    m.opcion(R.drawable.ic_ajustes, "Ajustes del widget") {
                        try {
                            Widgets.host(this).startAppWidgetConfigureActivityForResult(this, visto, 0, 77, null)
                        } catch (_: Exception) {
                            Toast.makeText(this, "Este widget no deja cambiar sus ajustes", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                if (pila) {
                    m.opcion(R.drawable.ic_widgets, "Sacar este de la pila") { sacarDePila(p, visto) }
                    m.opcion(R.drawable.ic_quitar, "Quitar este widget") {
                        p.e = Elemento.deWidgets(ids - visto) ?: return@opcion
                        Widgets.borrar(this, visto)
                        guardarListas()
                        poner()
                    }
                }
                m.opcion(R.drawable.ic_quitar, if (pila) "Quitar la pila" else "Quitar widget") { quitar(r, p) }
            }
        }
        if (r !== dock) m.opcion(R.drawable.ic_tamano, "Mover a otra página") { moverAPagina(p) }
        if (r === dock && (p.e is Elemento.App || p.e is Elemento.Atajo) && Ajustes.b(this, Ajustes.DOCK_DESLIZAR)) {
            m.opcion(R.drawable.ic_arriba, "Al deslizar hacia arriba…") { elegirDeslizarDock(p) }
        }
        // También aquí: con las páginas llenas no queda ningún hueco que mantener pulsado.
        m.opcion(R.drawable.ic_candado, "Bloquear inicio") { bloquear(true) }
        m.mostrar(raiz, v)
    }

    // ------------------------------------------------------------------ carpetas

    /**
     * Fondo de una carpeta: el de todas o uno propio (cristal, un color con su transparencia, Material You o
     * nada). Al final se puede usar el elegido en todas las carpetas.
     */
    private fun elegirFondoCarpeta(id: String) {
        val actual = FondoCarpeta.de(this, id)
        val propio = FondoCarpeta.propio(this, id) != null
        val opciones = listOf("Como las demás carpetas") + FondoCarpeta.NOMBRES + "Usar este fondo en todas las carpetas"
        val marcada = if (!propio) 0 else actual.estilo + 1
        fun aplicar(f: FondoCarpeta?) {
            FondoCarpeta.guardarPropio(this, id, f)
            reconstruir()
        }
        AlertDialog.Builder(this)
            .setTitle("Fondo de la carpeta")
            .setSingleChoiceItems(opciones.toTypedArray(), marcada) { d, i ->
                d.dismiss()
                when {
                    i == 0 -> aplicar(null)
                    i == opciones.size - 1 -> {
                        FondoCarpeta.guardarGlobal(this, actual)
                        reconstruir()
                        Toast.makeText(this, "Todas las carpetas con este fondo", Toast.LENGTH_SHORT).show()
                    }
                    i - 1 == FondoCarpeta.COLOR -> {
                        com.atajosbotones.app.profundidad.SelectorColor.mostrar(
                            this, "Color de la carpeta", actual.color,
                            alCambiar = {},
                            alTerminar = {},
                            alAceptar = { color ->
                                val niveles = listOf(100, 80, 60, 40, 25)
                                AlertDialog.Builder(this)
                                    .setTitle("Transparencia")
                                    .setItems(arrayOf("Opaco", "80 %", "60 %", "40 %", "25 %")) { _, k ->
                                        aplicar(FondoCarpeta(FondoCarpeta.COLOR, color, niveles[k]))
                                    }
                                    .show()
                            },
                        )
                    }
                    else -> aplicar(FondoCarpeta(i - 1, actual.color, actual.opacidad))
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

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
            for (lista in listas) lista.firstOrNull { it.e.clave == clave }?.let { p ->
                if (sola == null) lista.remove(p) else {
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
        if (bloqueada()) {
            if (e is Elemento.App) m.opcion(R.drawable.ic_info, "Información de la app") { Apps.infoApp(this, e.cn.packageName) }
            m.opcion(R.drawable.ic_candado, "Desbloquear inicio") {
                bloquear(false)
                panel.cerrar()
            }
            m.mostrar(raiz, v)
            return
        }
        m.opcion(R.drawable.ic_inicio, "Sacar a la pantalla de inicio") {
            panel.quitar(e)
            guardarListas()
            val pagina = Escritorio.colocar(this, e, pag)
            recargarListas()
            if (pagina < 0) Toast.makeText(this, "No queda sitio en la pantalla de inicio", Toast.LENGTH_SHORT).show()
            else if (pagina != pag) Toast.makeText(this, "Está en la página ${pagina + 1}", Toast.LENGTH_SHORT).show()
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
        for (e in apps.drop(1)) if (colocarEnPaginas(e, pag) < 0) sinSitio++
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
        } else if (e is Elemento.Pila) {
            // Donde quepan todos los de la pila (o como está ahora, si ya era más pequeña).
            val m = e.ids.map { Widgets.minimas(Widgets.info(this, it), rejilla.anchoCelda(), rejilla.altoCelda()) }
            m.maxOf { it.first }.coerceAtMost(p.w) to m.maxOf { it.second }.coerceAtMost(p.h)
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
        if (!bloqueada()) m.opcion(R.drawable.ic_inicio, "Añadir a inicio") {
            guardarListas()
            val pagina = Escritorio.anadir(this, e, pag)
            recargarListas()
            when {
                pagina < 0 -> Toast.makeText(this, "Ya está en la pantalla de inicio", Toast.LENGTH_SHORT).show()
                pagina == pag -> Toast.makeText(this, "Añadida a la pantalla de inicio", Toast.LENGTH_SHORT).show()
                else -> Toast.makeText(this, "Añadida en la página ${pagina + 1}", Toast.LENGTH_SHORT).show()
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
        listas.forEachIndexed { i, l -> Escritorio.guardarInicio(this, l, i) }
        Escritorio.guardarDock(this, listaDock)
    }

    private fun quitar(r: Rejilla, p: Pieza) {
        if (r === dock) listaDock[p.x] = null else listaInicio.remove(p)
        guardarListas()
        when (val e = p.e) {
            is Elemento.Atajo -> Apps.soltarAtajo(this, e)
            is Elemento.Widget, is Elemento.Pila -> e.widgets.forEach { Widgets.borrar(this, it) }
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
            // Un widget soltado sobre el centro de otro: pila con los dos, como en iOS.
            bajo != null && bajoE != null && !alDock && !desdeDock && p.e.esWidget && bajoE.esWidget && enElCentro(bajo, x, y) -> {
                val ids = bajoE.widgets + p.e.widgets
                PilaWidgets.ver(this, ids, PilaWidgets.actual(this, p.e.widgets))
                bajo.e = Elemento.Pila(ids)
                listaInicio.remove(p)
                Toast.makeText(this, "Pila de widgets: desliza arriba o abajo sobre ella para cambiar", Toast.LENGTH_LONG).show()
            }
            alDock -> {
                if (p.w != 1 || p.h != 1 || p.e.esWidget) {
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
                        ahi.w == 1 && ahi.h == 1 && !ahi.e.esWidget -> {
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

    /** El dedo está sobre la parte central de una pieza grande. */
    private fun enElCentro(p: Pieza, x: Float, y: Float): Boolean {
        val r = rejilla.rectDe(p.x, p.y, p.w, p.h)
        return kotlin.math.abs(x - r.centerX()) < r.width() * 0.3f && kotlin.math.abs(y - r.centerY()) < r.height() * 0.3f
    }

    /** Elegir un widget más para la pila en la que está [id] (o para empezarla con él). */
    private fun apilar(id: Int) {
        guardarListas()
        startActivity(
            Intent(this, ElegirWidgetActivity::class.java)
                .putExtra(ElegirWidgetActivity.ANCHO, rejilla.anchoCelda())
                .putExtra(ElegirWidgetActivity.ALTO, rejilla.altoCelda())
                .putExtra(ElegirWidgetActivity.PAGINA, pag)
                .putExtra(ElegirWidgetActivity.PILA, id),
        )
    }

    /** Saca un widget de su pila y lo deja suelto en el primer hueco donde quepa. */
    private fun sacarDePila(p: Pieza, id: Int) {
        val resto = Elemento.deWidgets(p.e.widgets - id) ?: return
        val destino = colocarEnPaginas(Elemento.Widget(id), pag, p.w, p.h)
        if (destino < 0) return
        p.e = resto
        guardarListas()
        poner()
        if (destino != pag) paginador.ir(destino)
    }

    // ------------------------------------------------------------------ páginas y modo edición

    /**
     * Pone [e] en el primer hueco de las páginas en memoria, empezando por [desde]; si todas están llenas, en
     * una página nueva. Devuelve la página o -1 si no ha cabido.
     */
    private fun colocarEnPaginas(e: Elemento, desde: Int, w: Int = 1, h: Int = 1): Int {
        val cols = Ajustes.i(this, Ajustes.COLUMNAS)
        val filas = Ajustes.i(this, Ajustes.FILAS)
        val n = listas.size
        for (k in 0 until n) {
            val i = (desde + k) % n
            if (i in paginador.ocultas) continue
            val sitio = Escritorio.libre(listas[i], cols, filas, w, h) ?: continue
            listas[i].add(Pieza(e, sitio.first, sitio.second, w, h))
            return i
        }
        val nueva = anadirPagina()
        if (nueva < 0) return -1
        listas[nueva].add(Pieza(e, 0, 0, w.coerceAtMost(cols), h.coerceAtMost(filas)))
        return nueva
    }

    /** Una página vacía más, al final. */
    private fun anadirPagina(): Int {
        guardarListas()
        val n = Escritorio.nuevaPagina(this)
        if (n < 0) {
            Toast.makeText(this, "Ya hay ${Escritorio.MAX_PAGINAS} páginas", Toast.LENGTH_SHORT).show()
            return -1
        }
        listas.add(mutableListOf())
        montarPaginas()
        return n
    }

    private fun nuevaPaginaYa() {
        val n = anadirPagina()
        if (n < 0) return
        poner()
        paginador.ir(n)
    }

    /** Quita la página a la vista (si tiene algo, pregunta antes: sus widgets y carpetas se borran). */
    private fun quitarPagina() {
        if (listas.size < 2) {
            Toast.makeText(this, "Tiene que quedar al menos una página", Toast.LENGTH_SHORT).show()
            return
        }
        val i = pag
        val hacer = {
            for (p in listas[i]) {
                when (val e = p.e) {
                    is Elemento.Widget, is Elemento.Pila -> e.widgets.forEach { Widgets.borrar(this, it) }
                    is Elemento.Atajo -> Apps.soltarAtajo(this, e)
                    is Elemento.Carpeta -> Carpetas.borrar(this, e.id)
                    else -> Unit
                }
            }
            listas.removeAt(i)
            Escritorio.borrarPagina(this, i)
            guardarListas()
            montarPaginas()
            poner()
            paginador.ir(i.coerceAtMost(listas.size - 1), false)
        }
        if (listas[i].isEmpty()) hacer() else {
            AlertDialog.Builder(this)
                .setTitle("Quitar la página ${i + 1}")
                .setMessage("Se quitará lo que hay en ella (las apps siguen en el cajón).")
                .setPositiveButton("Quitar") { _, _ -> hacer() }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    /** Lleva la página a la vista un puesto a la izquierda o a la derecha. */
    private fun moverPaginaActual(paso: Int) {
        val de = pag
        val a = de + paso
        if (a !in listas.indices) return
        guardarListas()
        Escritorio.moverPagina(this, de, a)
        listas.add(a, listas.removeAt(de))
        poner()
        paginador.ir(a, false)
    }

    /** Pasa una pieza de la página a la vista a otra (o a una nueva). */
    private fun moverAPagina(p: Pieza) {
        val desde = pag
        val nombres = listas.indices.filter { it != desde }.map { "Página ${it + 1}" } + "Página nueva"
        val destinos = listas.indices.filter { it != desde } + -1
        AlertDialog.Builder(this)
            .setTitle("Mover a…")
            .setItems(nombres.toTypedArray()) { _, k ->
                val destino = if (destinos[k] >= 0) destinos[k] else anadirPagina()
                if (destino < 0) return@setItems
                val cols = Ajustes.i(this, Ajustes.COLUMNAS)
                val filas = Ajustes.i(this, Ajustes.FILAS)
                val sitio = Escritorio.libre(listas[destino], cols, filas, p.w, p.h)
                if (sitio == null) {
                    Toast.makeText(this, "No cabe en la página ${destino + 1}", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                listas[desde].remove(p)
                p.x = sitio.first
                p.y = sitio.second
                listas[destino].add(p)
                guardarListas()
                poner()
                paginador.ir(destino)
            }
            .show()
    }

    /** Varias apps a la vez (como en las carpetas): van al hueco tocado y a los siguientes. */
    private fun elegirApps(celda: Pair<Int, Int>?) {
        val todas = Apps.visibles(this)
        if (todas.isEmpty()) return
        val marcadas = BooleanArray(todas.size)
        val pagina = pag
        AlertDialog.Builder(this)
            .setTitle("Añadir apps")
            .setMultiChoiceItems(todas.map { it.etiqueta }.toTypedArray(), marcadas) { _, i, si -> marcadas[i] = si }
            .setPositiveButton("Añadir") { _, _ ->
                val elegidas = todas.indices.filter { marcadas[it] }.map { Elemento.App(todas[it].cn) }
                var primera = celda?.takeIf {
                    Escritorio.cabe(listas[pagina], it.first, it.second, 1, 1, Ajustes.i(this, Ajustes.COLUMNAS), Ajustes.i(this, Ajustes.FILAS), null)
                }
                var ultima = pagina
                for (e in elegidas) {
                    if (primera != null) {
                        listas[pagina].add(Pieza(e, primera.first, primera.second))
                        primera = null
                    } else {
                        val p = colocarEnPaginas(e, pagina)
                        if (p >= 0) ultima = p
                    }
                }
                guardarListas()
                poner()
                if (ultima != pagina) {
                    Toast.makeText(this, "No cabían todas: siguen en la página ${ultima + 1}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun anadirWidget(celda: Pair<Int, Int>?) {
        guardarListas()
        val i = Intent(this, ElegirWidgetActivity::class.java)
            .putExtra(ElegirWidgetActivity.ANCHO, rejilla.anchoCelda())
            .putExtra(ElegirWidgetActivity.ALTO, rejilla.altoCelda())
            .putExtra(ElegirWidgetActivity.PAGINA, pag)
        if (celda != null) i.putExtra(ElegirWidgetActivity.X, celda.first).putExtra(ElegirWidgetActivity.Y, celda.second)
        startActivity(i)
    }

    private fun cambiarFondo() {
        val intentos = listOf(
            Intent(Intent.ACTION_SET_WALLPAPER),
            Intent().setClassName("com.android.thememanager", "com.android.thememanager.activity.WallpaperSettingActivity"),
        )
        for (i in intentos) {
            try {
                startActivity(Intent.createChooser(i, "Fondo de pantalla"))
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "No hay ninguna app para cambiar el fondo", Toast.LENGTH_SHORT).show()
    }

    /** Modo edición (pellizcar hacia dentro): las páginas enmarcadas, los puntos y una barra con acciones. */
    private fun entrarEdicion() {
        if (editando) return
        if (bloqueada()) {
            Toast.makeText(this, "La pantalla de inicio está bloqueada. Mantén pulsado cualquier cosa para desbloquearla", Toast.LENGTH_SHORT).show()
            return
        }
        menu?.cerrar()
        carpeta?.cerrar(false)
        editando = true
        ponerBarra()
        montarPaginas()
        Toast.makeText(this, "Mantén pulsado y arrastra para mover. Toca un hueco para añadir.", Toast.LENGTH_LONG).show()
    }

    private fun salirEdicion() {
        if (!editando) return
        editando = false
        escondidas = null // al volver a esconder páginas, a la que toca
        menu?.cerrar()
        ponerBarra()
        montarPaginas()
    }

    private fun marcarEdicion() {
        for (r in rejillas) {
            r.background = if (!editando) null else GradientDrawable().apply {
                val base = if (textoOscuro) 0x000000 else 0xFFFFFF
                setColor(0x14000000 or base)
                setStroke(dp(1), 0x66000000 or base)
                cornerRadius = dpf(20f)
            }
        }
    }

    private fun crearBarraEdicion(): LinearLayout {
        val barra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(6), dp(4), dp(6))
            visibility = View.GONE
            isClickable = true
        }
        fun boton(icono: Int, texto: String, accion: () -> Unit) {
            val b = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(4), 0, dp(4))
                isClickable = true
                setOnClickListener { accion() }
            }
            b.addView(ImageView(this).apply { setImageResource(icono); tag = "icono" }, LinearLayout.LayoutParams(dp(22), dp(22)))
            b.addView(TextView(this).apply {
                text = texto
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                maxLines = 1
                tag = "texto"
            })
            barra.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        boton(R.drawable.ic_inicio, "Apps") { elegirApps(null) }
        boton(R.drawable.ic_widgets, "Widgets") { anadirWidget(null) }
        boton(R.drawable.ic_pincel, "Fondo") { cambiarFondo() }
        boton(R.drawable.ic_anadir, "Página") { nuevaPaginaYa() }
        boton(R.drawable.ic_tamano, "Opciones") { menuPagina() }
        boton(R.drawable.ic_hecho, "Listo") { salirEdicion() }
        return barra
    }

    /** Ordenar o quitar la página a la vista. */
    private fun menuPagina() {
        val opciones = mutableListOf<Pair<String, () -> Unit>>()
        if (pag > 0) opciones.add("Mover la página a la izquierda" to { moverPaginaActual(-1) })
        if (pag < listas.size - 1) opciones.add("Mover la página a la derecha" to { moverPaginaActual(1) })
        val m = Escritorio.momentos(this)
        opciones.add("Cuándo se ve: " + Momentos.describir(m[pag], "siempre").replaceFirstChar { it.lowercase() } to { elegirMomento() })
        opciones.add("Quitar esta página" to { quitarPagina() })
        opciones.add("Ajustes de inicio" to { startActivity(Intent(this, PreferenciasActivity::class.java)) })
        AlertDialog.Builder(this)
            .setTitle("Página ${pag + 1} de ${listas.size}")
            .setItems(opciones.map { it.first }.toTypedArray()) { _, i -> opciones[i].second() }
            .show()
    }

    /** La página solo se ve en un horario o con Shh encendido (y entonces es la primera que sale). */
    private fun elegirMomento() {
        val i = pag
        val actuales = Escritorio.momentos(this)
        Momentos.elegir(this, "Cuándo se ve la página ${i + 1}", actuales[i], "Siempre") { nuevo ->
            Escritorio.guardarMomentos(this, Escritorio.momentos(this).mapIndexed { k, m -> if (k == i) nuevo else m })
            revisarMomentos()
            Toast.makeText(
                this,
                if (nuevo is Momento.Siempre) "La página ${i + 1} se ve siempre"
                else "Página ${i + 1}: ${Momentos.describir(nuevo, "")}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun pintarBarraEdicion() {
        barraEdicion.background = GradientDrawable().apply {
            setColor(col.pildora)
            cornerRadius = dpf(24f)
        }
        for (i in 0 until barraEdicion.childCount) {
            val b = barraEdicion.getChildAt(i) as ViewGroup
            (b.findViewWithTag<ImageView>("icono"))?.setColorFilter(col.texto)
            (b.findViewWithTag<TextView>("texto"))?.setTextColor(col.texto)
        }
    }

    // ------------------------------------------------------------------ arrastrar desde el cajón

    /** Mantener pulsada una app del cajón: si además se arrastra, se cierra el cajón y se suelta en inicio. */
    fun empezarArrastreCajon(e: Elemento) {
        if (bloqueada()) return
        deCajon = e
        deCajonMovido = false
    }

    private fun moverArrastreCajon(ev: MotionEvent): Boolean {
        val e = deCajon ?: return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (!deCajonMovido) {
                    if (kotlin.math.hypot(ev.rawX - toqueX, ev.rawY - toqueY) < dp(14)) return false
                    deCajonMovido = true
                    menu?.cerrar()
                    // Lo de debajo (el cajón) suelta el toque.
                    val cancelar = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                    raiz.cancelarHijos(cancelar)
                    cancelar.recycle()
                    val f = IconoVista(this).apply {
                        conEtiqueta = false
                        tamIcono = rejilla.tamIcono
                        colorTexto(Color.WHITE, true)
                        mostrar(e, nombre(e))
                        translationZ = dpf(12f)
                        scaleX = 1.12f
                        scaleY = 1.12f
                    }
                    flotante = f
                    raiz.addView(f, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    if (desCajon.abierto) desCajon.cerrar()
                }
                flotante?.let { f ->
                    val o = IntArray(2)
                    raiz.getLocationOnScreen(o)
                    val w = if (f.width > 0) f.width else rejilla.tamIcono
                    val h = if (f.height > 0) f.height else rejilla.tamIcono
                    f.translationX = ev.rawX - o[0] - w / 2f
                    f.translationY = ev.rawY - o[1] - h / 2f
                }
                return deCajonMovido
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val movido = deCajonMovido
                deCajon = null
                deCajonMovido = false
                flotante?.let { raiz.removeView(it) }
                flotante = null
                if (movido && ev.actionMasked == MotionEvent.ACTION_UP) soltarDeCajon(e, ev.rawX, ev.rawY)
                return movido
            }
        }
        return deCajonMovido
    }

    /** Una app soltada desde el cajón: al hueco, a la carpeta de debajo, o nueva carpeta sobre otro icono. */
    private fun soltarDeCajon(e: Elemento, x: Float, y: Float) {
        fun aCarpeta(c: Elemento.Carpeta) {
            val apps = Carpetas.apps(this, c.id)
            if (apps.none { it.clave == e.clave }) apps.add(e)
            Carpetas.guardar(this, c.id, Carpetas.nombre(this, c.id), apps)
        }
        var donde = pag
        when {
            dock.dentro(x, y) -> {
                val j = dock.celdaEn(x, y).first
                when (val ocupante = listaDock.getOrNull(j)) {
                    null -> if (j < listaDock.size) listaDock[j] = e else donde = colocarEnPaginas(e, pag)
                    is Elemento.Carpeta -> aCarpeta(ocupante)
                    else -> if (dock.cercaDelCentro(x, y) && ocupante.esIcono) {
                        listaDock[j] = Carpetas.nueva(this, "Carpeta", listOf(ocupante, e))
                    } else {
                        donde = colocarEnPaginas(e, pag)
                    }
                }
            }
            rejilla.dentro(x, y) -> {
                val (cx, cy) = rejilla.celdaEn(x, y)
                val bajo = listaInicio.firstOrNull { it.ocupa(cx, cy) }
                val bajoE = bajo?.e
                when {
                    bajo == null -> listaInicio.add(Pieza(e, cx, cy))
                    bajoE is Elemento.Carpeta -> aCarpeta(bajoE)
                    bajo != null && bajoE != null && bajoE.esIcono && rejilla.cercaDelCentro(x, y) ->
                        bajo.e = Carpetas.nueva(this, "Carpeta", listOf(bajoE, e))

                    else -> donde = colocarEnPaginas(e, pag)
                }
            }
            else -> donde = colocarEnPaginas(e, pag)
        }
        guardarListas()
        poner()
        if (donde < 0) Toast.makeText(this, "No queda sitio en la pantalla de inicio", Toast.LENGTH_SHORT).show()
        else if (donde != pag) Toast.makeText(this, "Estaba ocupado: está en la página ${donde + 1}", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------ gestos

    /** Raíz que reconoce deslizar hacia arriba (cajón) y hacia abajo en la pantalla de inicio. */
    @SuppressLint("ViewConstructor")
    private inner class Raiz : FrameLayout(this@InicioActivity) {
        private var objetivo: Deslizable? = null
        private var desdeArribaCajon = false

        /** Icono del dock bajo el dedo al empezar: deslizar hacia arriba sobre él hace su acción, no abre el cajón. */
        private var sobreDock: Pieza? = null

        /** Lista de un widget bajo el dedo: deslizar por ella la mueve a ella, no baja ningún panel. */
        private var listaWidget: View? = null

        /** Dos dedos en la pantalla de inicio: pellizcar (no se abre nada más con ese toque). */
        private var pellizco = false
        private var factor = 1f

        /** Dos dedos que se mueven juntos hacia arriba o abajo (sin pellizcar): un gesto de [AccionesInicio]. */
        private var dosY = 0f
        private var dosHecho = false

        private fun centroY(ev: MotionEvent): Float {
            var y = 0f
            for (i in 0 until ev.pointerCount) y += ev.getY(i)
            return y / ev.pointerCount
        }

        private fun seguirDosDedos(ev: MotionEvent) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> if (ev.pointerCount in 2..3) {
                    dosY = centroY(ev)
                    dosHecho = false
                    factor = 1f
                }
                MotionEvent.ACTION_MOVE -> if (ev.pointerCount in 2..3 && !dosHecho && !editando &&
                    factor in 0.85f..1.18f
                ) {
                    val dy = centroY(ev) - dosY
                    if (kotlin.math.abs(dy) > dp(90)) {
                        dosHecho = true
                        // Los atajos con «Bajar dos dedos» o «Bajar tres dedos» mandan sobre la acción de los ajustes.
                        val tres = ev.pointerCount == 3
                        val g = if (tres) com.atajosbotones.app.datos.TipoGesto.TRES_DEDOS else com.atajosbotones.app.datos.TipoGesto.DOS_DEDOS
                        if (dy > 0 && com.atajosbotones.app.servicio.ServicioAtajos.instancia?.gesto(g) == true) return
                        if (tres) return
                        AccionesInicio.ejecutar(this@InicioActivity, if (dy > 0) Ajustes.GESTO_DOS_ABAJO else Ajustes.GESTO_DOS_ARRIBA)
                    }
                }
            }
        }
        private val escala = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: ScaleGestureDetector): Boolean {
                factor = 1f
                return true
            }

            override fun onScale(d: ScaleGestureDetector): Boolean {
                factor *= d.scaleFactor
                if (!editando && factor < 0.8f) {
                    entrarEdicion()
                    factor = 1f
                } else if (editando && factor > 1.25f) {
                    salirEdicion()
                    factor = 1f
                }
                return true
            }
        })

        private val arrastre = Arrastre(
            context,
            puedeEmpezar = { dy ->
                !pellizco && menu?.mostrando != true && carpeta == null && marco == null &&
                    // Sobre la lista de un widget: hacia abajo nunca (sería bajar los paneles por accidente);
                    // hacia arriba, el cajón solo si la lista ya no baja más.
                    listaWidget.let { l -> l == null || (dy < 0 && !l.canScrollVertically(1)) }
            },
            empezar = { dy ->
                objetivo = if (desdeArribaCajon) {
                    if (dy > 0) {
                        panelSegunLado(toqueX)
                    } else {
                        null
                    }
                } else if (dy < 0 && sobreDock != null) {
                    deslizarEnDock(sobreDock!!)
                    null
                } else if (dy < 0) {
                    desCajon
                } else if (enFranjaBuscador(toqueX, toqueY)) {
                    abrirBuscador()
                    null
                } else {
                    when (Ajustes.i(this@InicioActivity, Ajustes.DESLIZAR_ABAJO)) {
                        1 -> { abrirBuscador(); null }
                        2 -> { Bloqueo.soltarPara(this@InicioActivity) { Sistema.abrirNotificaciones(this@InicioActivity) }; null }
                        else -> panelSegunLado(toqueX)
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

        private fun panelAbierto() = desCajon.abierto || desCentro.abierto || desNotif.abierto || menosUno.abierto

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                toqueX = ev.rawX
                toqueY = ev.rawY
                pellizco = false
                desdeArribaCajon = arribaDelCajon(ev.rawY)
                sobreDock = if (panelAbierto() || editando || !Ajustes.b(this@InicioActivity, Ajustes.DOCK_DESLIZAR)) null
                else dock.piezaEn(ev.rawX, ev.rawY)?.takeIf { it.e is Elemento.App || it.e is Elemento.Atajo }
                listaWidget = if (panelAbierto() || desdeArribaCajon) null else desplazableEnWidget(this, ev.rawX, ev.rawY)
            }
            // Una app del cajón que se está arrastrando hasta la pantalla de inicio.
            if (deCajon != null && moverArrastreCajon(ev)) return true
            if (!panelAbierto() && carpeta == null && marco == null && !arrastre.activo) {
                if (ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) pellizco = true
                escala.onTouchEvent(ev)
                seguirDosDedos(ev)
            }
            return super.dispatchTouchEvent(ev)
        }

        /** Manda [ev] (un CANCEL) a lo de debajo para que suelte el toque. */
        fun cancelarHijos(ev: MotionEvent) {
            super.dispatchTouchEvent(ev)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (pellizco) return true
            return if (!arrastre.activo && panelAbierto() && !desdeArribaCajon) false else arrastre.interceptar(ev)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (pellizco) return true
            return if (!arrastre.activo && panelAbierto() && !desdeArribaCajon) false else arrastre.tocar(ev)
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        private const val BASE_FLAGS = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}
