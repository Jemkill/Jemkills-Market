package com.atajosbotones.app.buscador

import com.atajosbotones.app.R

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.pm.ApplicationInfo
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.function.Consumer

/**
 * Pantalla de búsqueda al estilo Spotlight: fondo desenfocado sobre el launcher, barra de búsqueda
 * arriba con el engranaje de ajustes a la derecha y resultados agrupados en tarjetas.
 */
class SearchActivity : Activity() {

    companion object {
        private const val REQ_CONTACTOS = 7
        private const val REQ_ARCHIVOS = 8

        /** Momento en que se cerró la búsqueda (el servicio no la reabre justo después). */
        @Volatile
        var ultimoCierre = 0L

        @Volatile
        var abierta = false

        /** Lo último que se midió del espacio (dumpsys tarda): vale un minuto. */
        private var espacioGuardado: DatosEspacio? = null
        private var espacioCuando = 0L

        private val PALABRAS_ESPACIO = setOf(
            "espacio", "almacenamiento", "limpiar", "liberar", "liberar espacio", "memoria", "ocupa", "que ocupa",
            "cache", "caches", "borrar cache",
        )
        private val PALABRAS_CONGELADAS = setOf(
            "congeladas", "congelada", "apps congeladas", "desactivadas", "descongelar", "congelar", "autocongelar",
            "autocongelacion", "autocongeladas",
        )
        private val PALABRAS_BATERIA = setOf(
            "bateria", "baterias", "gasta bateria", "que gasta", "que gasta la bateria", "consumo", "consumo de bateria",
            "gasto de bateria", "pila",
        )
    }

    class DatosEspacio(
        val resumen: Espacio.Resumen,
        val grandes: List<Indice.Archivo>,
        val carpetas: List<Pair<String, Long>>,
    )

    private lateinit var paleta: Paleta
    private lateinit var raiz: FrameLayout
    private lateinit var columna: LinearLayout
    private lateinit var entrada: EditText
    private lateinit var borrar: ImageView
    private lateinit var scroll: ScrollView
    private lateinit var lista: LinearLayout

    private val hilo = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())
    private var generacion = 0
    private var mantenerAbierta = false
    private var mostrarTodas = false

    /** Lo último copiado, si es reciente (se lee al tener el foco: Android no deja antes). */
    private var copiado: Portapapeles.Contenido? = null
    /** Al volver de desinstalar una app se recarga la lista de apps. */
    private var recargarApps = false
    private var mejor: Resultado? = null
    private var oyenteDesenfoque: Consumer<Boolean>? = null

    // Resultados asíncronos de la consulta actual.
    private var contactos: List<Resultado> = emptyList()
    private var documentos: List<Resultado> = emptyList()
    private var archivosTotal = 0
    private var filtroArchivos: Indice.Filtro? = null
    /** «Ver más» en los archivos: 50 en vez de 6 (se quita al cambiar el texto). */
    private var masArchivos = false
    private var espacio: DatosEspacio? = null
    private var congeladas: List<Pair<String, String>>? = null
    private var bateria: Bateria.Informe? = null
    /** Comandos de la app (funciones, rutinas y atajos): se cargan al abrir el Buscador. */
    @Volatile
    private var todosComandos: List<Pair<EnlacesBuscador.Comando, String>> = emptyList()
    private val etiquetas = java.util.concurrent.ConcurrentHashMap<String, String>()

    // Play Store: resultados de la consulta actual (null: aún no se ha buscado), si se está buscando y la
    // consulta que se pidió a mano con datos móviles (con wifi se busca sola al dejar de escribir).
    private var play: List<PlayStore.App>? = null
    private var playBuscando = false
    private var playPedido: String? = null
    private val red = Executors.newSingleThreadExecutor()
    private val buscarPlay = Runnable { lanzarPlay() }

    private val texto get() = entrada.text.toString().trim()

    // ---------------------------------------------------------------- ciclo de vida

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Diagnostico.anotar(this, "onCreate action=${intent?.action} flags=0x${Integer.toHexString(intent?.flags ?: 0)}")
        if (Errores.mostrarSiHay(this)) {
            finish()
            return
        }
        paleta = Paleta.de(this)
        configurarVentana()
        construirUi()
        if (!Catalogo.cargadas) Catalogo.cargar(this) { principal.post { if (!isFinishing) refrescar() } }
        else Catalogo.cargar(this) // actualiza en segundo plano por si hay apps nuevas
        refrescar()
        animarEntrada()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        entrada.setText("")
        mostrarTodas = false
        refrescar()
        animarEntrada()
    }

    override fun onResume() {
        super.onResume()
        Diagnostico.anotar(this, "onResume")
        abierta = true
        mantenerAbierta = false
        if (recargarApps) {
            recargarApps = false
            Catalogo.cargar(this) { principal.post { if (!isFinishing) refrescar() } }
        }
        cargarComandos()
        // Índice de todo el almacenamiento (con Shizuku): se carga y, si está viejo, se rehace por detrás.
        if (Prefs.b(this, Prefs.BUSCAR_DOCUMENTOS)) {
            Indice.actualizar(this) { principal.post { if (!isFinishing && texto.isNotEmpty()) refrescar() } }
        }
        entrada.requestFocus()
        entrada.postDelayed({
            getSystemService(InputMethodManager::class.java)?.showSoftInput(entrada, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
        refrescar()
    }

    override fun onPause() {
        super.onPause()
        Diagnostico.anotar(this, "onPause")
        abierta = false
        ultimoCierre = System.currentTimeMillis()
    }

    override fun onStop() {
        super.onStop()
        Diagnostico.anotar(this, "onStop (mantener=$mantenerAbierta)")
        // Como Spotlight: al salir se cierra (salvo si hemos abierto un permiso o los ajustes).
        // Se hace al dejar de verse y no en onPause: HyperOS pausa la actividad justo al abrirla.
        if (!isChangingConfigurations && !mantenerAbierta && !isFinishing) finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        Diagnostico.anotar(this, "foco=$hasFocus")
        if (hasFocus) {
            val antes = copiado
            copiado = try {
                Portapapeles.leer(this)
            } catch (_: Exception) {
                null
            }
            if (copiado != antes && texto.isEmpty()) pintar()
        }
    }

    override fun onDestroy() {
        Diagnostico.anotar(this, "onDestroy")
        hilo.shutdownNow()
        red.shutdownNow()
        principal.removeCallbacks(buscarPlay)
        super.onDestroy()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (Build.VERSION.SDK_INT >= 31) {
            val oyente = Consumer<Boolean> { aplicarFondo() }
            oyenteDesenfoque = oyente
            windowManager.addCrossWindowBlurEnabledListener(mainExecutor, oyente)
        }
    }

    override fun onDetachedFromWindow() {
        if (Build.VERSION.SDK_INT >= 31) oyenteDesenfoque?.let { windowManager.removeCrossWindowBlurEnabledListener(it) }
        super.onDetachedFromWindow()
    }

    override fun finish() {
        Diagnostico.anotar(this, "finish() desde " + Diagnostico.llamador())
        super.finish()
        overridePendingTransition(0, R.anim.salida)
    }

    // ---------------------------------------------------------------- ventana y estructura

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
    private fun dp(v: Int) = dp(v.toFloat())

    @Suppress("DEPRECATION")
    private fun configurarVentana() {
        // Crea ya la DecorView: sin ella, window.insetsController falla en Android 16 (HyperOS).
        window.decorView
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val claro = if (paleta.oscuro) 0 else
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(
                claro,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            )
        } else {
            var f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (!paleta.oscuro) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            window.decorView.systemUiVisibility = f
        }
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
        )
    }

    /** Desenfoque del launcher que hay detrás (Android 12+, si el sistema lo permite). */
    private fun aplicarFondo() {
        var desenfoque = false
        if (Build.VERSION.SDK_INT >= 31) {
            desenfoque = Prefs.b(this, Prefs.DESENFOQUE) && windowManager.isCrossWindowBlurEnabled
            if (desenfoque) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.also { it.blurBehindRadius = dp(28) }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
        }
        raiz.background = ColorDrawable(if (desenfoque) paleta.veloDesenfoque else paleta.veloOpaco)
    }

    private fun construirUi() {
        raiz = FrameLayout(this)
        columna = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // --- Barra superior: campo de búsqueda + engranaje (arriba a la derecha) ---
        val barra = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val campo = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = redondeado(paleta.campo, dp(12f).toFloat())
            setPadding(dp(10), 0, dp(6), 0)
        }
        val lupa = ImageView(this).apply { setImageDrawable(Glifo(Glifo.Forma.LUPA, paleta.secundario)) }
        campo.addView(lupa, LinearLayout.LayoutParams(dp(18), dp(18)))
        entrada = EditText(this).apply {
            hint = "Buscar"
            setHintTextColor(paleta.secundario)
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            isSingleLine = true
            background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(8), 0, dp(4), 0)
            if (Build.VERSION.SDK_INT >= 29) textCursorDrawable = redondeado(paleta.acento, 0f).apply { setSize(dp(2), dp(20)) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    borrar.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                    masArchivos = false
                    refrescar()
                }
            })
            setOnEditorActionListener { _, accion, ev ->
                if (accion == EditorInfo.IME_ACTION_GO || (ev?.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN)) {
                    val m = mejor
                    if (m != null) abrir(m, null)
                    else if (texto.isNotEmpty()) abrir(Motor.resultadosWeb(texto).first(), null)
                    true
                } else false
            }
        }
        campo.addView(entrada, LinearLayout.LayoutParams(0, dp(44), 1f))
        borrar = ImageView(this).apply {
            setImageDrawable(Glifo(Glifo.Forma.BORRAR, paleta.secundario))
            setPadding(dp(4), dp(4), dp(4), dp(4))
            visibility = View.GONE
            contentDescription = "Borrar"
            setOnClickListener { entrada.setText("") }
        }
        campo.addView(borrar, LinearLayout.LayoutParams(dp(26), dp(26)))
        barra.addView(campo, LinearLayout.LayoutParams(0, dp(44), 1f))

        val engranaje = ImageView(this).apply {
            setImageDrawable(Glifo(Glifo.Forma.ENGRANAJE, paleta.texto))
            background = RippleDrawable(ColorStateList.valueOf(paleta.pulsado), circulo(paleta.campo), null)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            contentDescription = "Ajustes del buscador"
            setOnClickListener { abrirAjustes() }
        }
        barra.addView(engranaje, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(10) })
        columna.addView(barra, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // --- Resultados ---
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
            // Como en iOS: al desplazar los resultados se esconde el teclado.
            setOnScrollChangeListener { _, _, y, _, viejo -> if (Math.abs(y - viejo) > dp(4)) esconderTeclado() }
        }
        lista = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(24))
        }
        scroll.addView(lista, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        columna.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Tocar una zona vacía: sin texto cierra (como Spotlight); con texto, esconde el teclado.
        val alTocarVacio = View.OnClickListener { if (texto.isEmpty()) finish() else esconderTeclado() }
        raiz.setOnClickListener(alTocarVacio)
        lista.setOnClickListener(alTocarVacio)

        raiz.addView(columna, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        raiz.setOnApplyWindowInsetsListener { _, ins ->
            val arriba: Int
            val abajo: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sis = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val ime = ins.getInsets(WindowInsets.Type.ime())
                arriba = sis.top
                abajo = maxOf(sis.bottom, ime.bottom)
            } else {
                arriba = insetArriba(ins)
                abajo = insetAbajo(ins)
            }
            columna.setPadding(dp(16), arriba + dp(10), dp(16), 0)
            scroll.setPadding(0, 0, 0, abajo)
            ins
        }
        setContentView(raiz)
        aplicarFondo()
    }

    @Suppress("DEPRECATION")
    private fun insetArriba(ins: WindowInsets) = ins.systemWindowInsetTop

    @Suppress("DEPRECATION")
    private fun insetAbajo(ins: WindowInsets) = ins.systemWindowInsetBottom

    private fun animarEntrada() {
        columna.alpha = 0f
        columna.translationY = -dp(36).toFloat()
        columna.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
    }

    private fun esconderTeclado() {
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(entrada.windowToken, 0)
    }

    // ---------------------------------------------------------------- búsqueda

    private fun refrescar() {
        val gen = ++generacion
        val t = texto
        contactos = emptyList()
        documentos = emptyList()
        archivosTotal = 0
        filtroArchivos = null
        val q = normalizar(t)
        val quiereEspacio = q in PALABRAS_ESPACIO || q.startsWith("espacio ")
        val quiereCongeladas = q in PALABRAS_CONGELADAS
        val quiereBateria = q in PALABRAS_BATERIA
        if (!quiereBateria) bateria = null
        espacio = if (quiereEspacio && System.currentTimeMillis() - espacioCuando < 60_000L) espacioGuardado else null
        if (!quiereCongeladas) congeladas = null
        play = if (quierePlay(t)) PlayStore.enMemoria(t) else null
        playBuscando = false
        principal.removeCallbacks(buscarPlay)
        if (quierePlay(t) && play == null && (PlayStore.redLibre(this) || playPedido == t)) {
            principal.postDelayed(buscarPlay, 700) // al dejar de escribir
        }
        pintar()
        if (t.isEmpty()) return
        val quiereContactos = Prefs.b(this, Prefs.BUSCAR_CONTACTOS) && Motor.permisoContactos(this)
        val conIndice = Indice.disponible()
        val quiereDocs = Prefs.b(this, Prefs.BUSCAR_DOCUMENTOS) && (conIndice || Motor.permisoArchivos(this))
        if (!quiereContactos && !quiereDocs && !quiereEspacio && !quiereCongeladas && !quiereBateria) return
        if (hilo.isShutdown) return
        val cuantos = if (masArchivos) 50 else 6
        hilo.execute {
            if (quiereEspacio && espacio == null) {
                val e = DatosEspacio(Espacio.resumen(), Indice.masGrandes(6), Indice.carpetasGrandes(6))
                espacioGuardado = e
                espacioCuando = System.currentTimeMillis()
                principal.post { if (gen == generacion) { espacio = e; pintar() } }
            }
            if (quiereBateria && bateria == null) {
                val b = Bateria.informe(this)
                principal.post { if (gen == generacion) { bateria = b; pintar() } }
            }
            if (quiereCongeladas) {
                val l = Espacio.congeladas(this)
                principal.post { if (gen == generacion) { congeladas = l; pintar() } }
            }
            val c =if (quiereContactos && q.isNotEmpty()) Motor.buscarContactos(this, t, 4) else emptyList()
            if (gen != generacion) return@execute
            principal.post { if (gen == generacion && c.isNotEmpty()) { contactos = c; pintar() } }
            if (!quiereDocs) return@execute
            if (conIndice) {
                val f = Indice.filtro(q)
                val (l, n) = Indice.buscar(f, cuantos)
                val d = l.map { resultadoArchivo(it) }
                principal.post {
                    if (gen == generacion && (d.isNotEmpty() || f.conFiltros)) {
                        documentos = d
                        archivosTotal = n
                        filtroArchivos = f
                        pintar()
                    }
                }
            } else {
                val d = Motor.buscarDocumentos(this, t, 6)
                principal.post { if (gen == generacion && d.isNotEmpty()) { documentos = d; pintar() } }
            }
        }
    }

    /** Vuelve a construir la lista con lo que hay ahora mismo. */
    private fun pintar() {
        lista.removeAllViews()
        mejor = null
        val t = texto
        if (t.isEmpty()) {
            pintarInicio()
            return
        }
        val q = normalizar(t)

        espacio?.let { pintarEspacio(it) }
        congeladas?.let { pintarCongeladas(it) }
        bateria?.let { pintarBateria(it) }

        // Calculadora
        if (Prefs.b(this, Prefs.CALCULADORA)) {
            Motor.calcular(t)?.let { pintarCalculo(t, it) }
        }

        val apps = Motor.buscarApps(this, q)
        val ajustes = if (Prefs.b(this, Prefs.BUSCAR_AJUSTES)) Motor.buscarAjustes(q, 5) else emptyList()

        // Mejor resultado: app que empieza igual > contacto que empieza igual > ajuste > cualquier app.
        val appTop = apps.firstOrNull()
        val contactoTop = contactos.firstOrNull { normalizar(it.titulo).startsWith(q) }
        mejor = when {
            appTop != null && puntuar(appTop.norm, q) >= 2 -> Motor.resultadoApp(appTop)
            contactoTop != null -> contactoTop
            ajustes.isNotEmpty() && ajustes.first().second >= 4 -> Motor.resultadoAjuste(ajustes.first().first)
            appTop != null -> Motor.resultadoApp(appTop)
            contactos.isNotEmpty() -> contactos.first()
            ajustes.isNotEmpty() -> Motor.resultadoAjuste(ajustes.first().first)
            else -> null
        }
        mejor?.let { m ->
            cabecera("Mejor resultado")
            val tarjeta = tarjeta()
            val filaMejor = fila(m, grande = true)
            tarjeta.addView(filaMejor)
            val cn = m.app
            if (m.tipo == Tipo.APP && cn != null) {
                // Como Spotlight: abrir la app o ir a su página en los ajustes del sistema.
                // Mantener pulsado «Abrir» (o la propia app) saca el menú de desinstalar / pantalla de inicio.
                tarjeta.addView(separador(16))
                val abrirFila = filaSimple("Abrir", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) { abrir(m, filaMejor) }
                abrirFila.setOnLongClickListener { menuApp(it, cn, m.titulo); true }
                tarjeta.addView(abrirFila)
                tarjeta.addView(separador(16))
                tarjeta.addView(filaSimple("Abrir en Ajustes", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) { infoApp(cn.packageName) })
            }
            lista.addView(tarjeta)
        }

        val comandos = buscarComandos(q)
        if (comandos.isNotEmpty()) {
            cabecera("Comandos")
            val t = tarjeta()
            comandos.forEachIndexed { i, cmd ->
                if (i > 0) t.addView(separador())
                val v = fila(Resultado(Tipo.AVISO, cmd.titulo, cmd.subtitulo, icono = iconoComando(cmd.icono)), grande = false)
                v.setOnClickListener {
                    try {
                        cmd.ejecutar()
                    } catch (_: Exception) {
                        aviso("No se ha podido ejecutar")
                    }
                    finish()
                }
                t.addView(v)
            }
            lista.addView(t)
        }

        val restoApps = apps.filter { mejor?.clave != it.clave }.take(8)
        if (restoApps.isNotEmpty()) {
            cabecera("Aplicaciones")
            lista.addView(cuadricula(restoApps))
        }

        if (Prefs.b(this, Prefs.BUSCAR_CONTACTOS)) {
            val restoContactos = contactos.filter { it !== mejor }
            if (!Motor.permisoContactos(this)) {
                cabecera("Contactos")
                lista.addView(tarjeta().apply {
                    addView(filaAviso("Buscar también en tus contactos", "Toca para dar permiso") { pedirContactos() })
                })
            } else if (restoContactos.isNotEmpty()) {
                cabecera("Contactos")
                lista.addView(filas(restoContactos))
            }
        }

        val restoAjustes = ajustes.map { Motor.resultadoAjuste(it.first) }.filter { it.clave != mejor?.clave }
        if (restoAjustes.isNotEmpty()) {
            cabecera("Ajustes")
            lista.addView(filas(restoAjustes))
        }

        if (Prefs.b(this, Prefs.BUSCAR_DOCUMENTOS) && filtroArchivos != null) {
            pintarArchivos()
        } else if (Prefs.b(this, Prefs.BUSCAR_DOCUMENTOS)) {
            if (!Motor.permisoArchivos(this)) {
                if (t.length >= 2) {
                    cabecera("Documentos")
                    lista.addView(tarjeta().apply {
                        addView(filaAviso("Buscar también en tus documentos", "Toca para permitir el acceso a archivos") { pedirArchivos() })
                    })
                }
            } else if (documentos.isNotEmpty()) {
                cabecera("Documentos")
                lista.addView(filas(documentos))
            }
        }

        if (quierePlay(t)) pintarPlay(t)

        if (Prefs.b(this, Prefs.BUSCAR_WEB)) {
            cabecera("Buscar en la web")
            lista.addView(filas(Motor.resultadosWeb(t)))
        }
    }

    // ---------------------------------------------------------------- Play Store

    /** Con «Buscar en la web» encendido y al menos 3 letras (no con «espacio», «batería»…). */
    private fun quierePlay(t: String): Boolean {
        if (t.length < 3 || !Prefs.b(this, Prefs.BUSCAR_WEB)) return false
        val q = normalizar(t)
        return q !in PALABRAS_ESPACIO && q !in PALABRAS_CONGELADAS && q !in PALABRAS_BATERIA && !q.startsWith("espacio ")
    }

    private fun lanzarPlay() {
        val t = texto
        if (!quierePlay(t) || red.isShutdown) return
        val gen = generacion
        playBuscando = true
        pintar()
        red.execute {
            val r = PlayStore.buscar(t) ?: emptyList()
            // Los iconos de una vez (son pequeños) y luego se pinta todo junto.
            r.forEach { a -> a.icono?.let { if (gen == generacion) PlayStore.icono(it) } }
            principal.post {
                if (gen == generacion && !isFinishing) {
                    play = r
                    playBuscando = false
                    pintar()
                }
            }
        }
    }

    private fun pintarPlay(t: String) {
        val apps = play
        when {
            apps != null && apps.isNotEmpty() -> {
                cabecera("En Play Store")
                val tarjeta = tarjeta()
                apps.forEachIndexed { i, a ->
                    if (i > 0) tarjeta.addView(separador())
                    val instalada = try {
                        packageManager.getPackageInfo(a.paquete, 0)
                        true
                    } catch (_: Exception) {
                        false
                    }
                    val sub = listOfNotNull(a.desarrollador, a.valoracion?.let { "$it ★" }, if (instalada) "Instalada" else null)
                        .joinToString(" · ")
                    val icono = a.icono?.let { PlayStore.iconoEnMemoria(it) }?.let { b ->
                        androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(resources, b).apply {
                            cornerRadius = b.width * 0.22f
                            setAntiAlias(true)
                        }
                    } ?: android.graphics.drawable.GradientDrawable().apply {
                        setColor(paleta.secundario and 0x33FFFFFF)
                        cornerRadius = dp(9).toFloat()
                    }
                    val v = fila(Resultado(Tipo.AVISO, a.nombre, sub, icono = icono), grande = false)
                    v.setOnClickListener {
                        val ficha = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${a.paquete}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        // Directo a Play Store (si hay más tiendas, si no, saldría «Abrir con»).
                        val conPlay = Intent(ficha).setPackage("com.android.vending")
                        if (!lanzar(conPlay, v) && !lanzar(ficha, v)) {
                            lanzar(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${a.paquete}")), v)
                        }
                    }
                    tarjeta.addView(v)
                }
                lista.addView(tarjeta)
            }
            playBuscando -> {
                cabecera("En Play Store")
                nota("Buscando en Play Store…")
            }
            apps == null && playPedido != t && !PlayStore.redLibre(this) -> {
                cabecera("En Play Store")
                lista.addView(tarjeta().apply {
                    addView(filaAviso("Buscar «$t» aquí", "Con datos móviles: unos 200 kB por búsqueda") {
                        playPedido = t
                        lanzarPlay()
                    })
                })
            }
        }
    }

    private fun pintarCopiado(c: Portapapeles.Contenido) {
        cabecera(Portapapeles.titulo(c.clase))
        val t = tarjeta()
        t.addView(TextView(this).apply {
            text = c.texto
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(16), dp(12), dp(16), dp(4))
        })
        val fila = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(4), dp(10), dp(10))
        }
        c.acciones.forEach { a ->
            fila.addView(TextView(this).apply {
                text = a.texto
                setTextColor(paleta.acento)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = redondeado(paleta.separador, dp(16f).toFloat())
                pulsable(this)
                setOnClickListener { v -> if (!lanzar(a.intent, v)) aviso("No hay ninguna app para esto.") }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        t.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(fila)
        })
        lista.addView(t)
    }

    private fun pintarInicio() {
        copiado?.let { pintarCopiado(it) }
        if (!EnlacesBuscador.enLauncher && !Permisos.servicioActivo(this) && !Prefs.b(this, Prefs.AVISO_CONFIGURAR_OCULTO)) {
            lista.addView(tarjeta().apply {
                addView(filaAviso("Configura el Buscador", "Activa el gesto de deslizar y los permisos") { abrirAjustes() })
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        }
        if (!Catalogo.cargadas) {
            cabecera("Cargando apps…")
            return
        }
        val todas = Catalogo.apps
        if (todas.isNotEmpty()) {
            cabecera("Todas las apps")
            if (mostrarTodas) {
                lista.addView(cuadricula(todas))
            } else {
                lista.addView(tarjeta().apply {
                    addView(filaSimple("Mostrar las ${todas.size} apps", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) {
                        mostrarTodas = true
                        pintar()
                    })
                })
            }
        }
    }

    // ---------------------------------------------------------------- piezas de la interfaz

    private fun cabecera(titulo: String) {
        lista.addView(TextView(this).apply {
            text = titulo
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setPadding(dp(4), dp(20), dp(4), dp(8))
        })
    }

    private fun tarjeta() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = redondeado(paleta.tarjeta, dp(14f).toFloat())
        clipToOutline = true
    }

    private fun pulsable(v: View) {
        v.foreground = RippleDrawable(ColorStateList.valueOf(paleta.pulsado), null, ColorDrawable(Color.WHITE))
        v.isClickable = true
    }

    private fun filas(rs: List<Resultado>): LinearLayout {
        val t = tarjeta()
        rs.forEachIndexed { i, r ->
            if (i > 0) t.addView(separador())
            t.addView(fila(r, grande = false))
        }
        return t
    }

    private fun separador(inicio: Int = 64) = View(this).apply {
        setBackgroundColor(paleta.separador)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(0.5f))).apply {
            marginStart = dp(inicio)
        }
    }

    private fun icono(r: Resultado, tam: Int): View {
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        when (r.tipo) {
            Tipo.APP -> iv.setImageDrawable(r.app?.let { Catalogo.icono(this, it) })
            Tipo.CONTACTO -> {
                val ini = IconoIniciales(r.titulo)
                if (r.foto != null) {
                    try {
                        iv.setImageURI(r.foto)
                    } catch (_: Exception) {
                    }
                    if (iv.drawable == null) iv.setImageDrawable(ini)
                    iv.clipToOutline = true
                    iv.background = circulo(Color.GRAY)
                } else {
                    iv.setImageDrawable(ini)
                }
            }
            Tipo.AJUSTE -> iv.setImageDrawable(IconoCuadrado(0xFF8E8E93.toInt(), Glifo.Forma.AJUSTE))
            Tipo.DOCUMENTO -> iv.setImageDrawable(IconoDocumento(r.extension ?: ""))
            Tipo.WEB -> {
                val d: Drawable? = when (r.clave) {
                    "youtube" -> iconoPaquete(Motor.YOUTUBE)
                    "play" -> iconoPaquete("com.android.vending")
                    else -> null
                }
                iv.setImageDrawable(d ?: IconoCuadrado(paleta.acento, Glifo.Forma.LUPA))
            }
            else -> iv.setImageDrawable(r.icono ?: IconoCuadrado(paleta.naranja, Glifo.Forma.ALERTA))
        }
        iv.layoutParams = LinearLayout.LayoutParams(tam, tam)
        return iv
    }

    private fun iconoPaquete(p: String): Drawable? = try {
        packageManager.getApplicationIcon(p)
    } catch (_: Exception) {
        null
    }

    private fun fila(r: Resultado, grande: Boolean): View {
        val f = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(if (grande) 76 else 56)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        pulsable(f)
        val tamIcono = dp(if (grande) 56 else 40)
        val ic = icono(r, tamIcono)
        f.addView(ic)
        val textos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
        }
        textos.addView(TextView(this).apply {
            text = r.titulo
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (grande) 18f else 16f)
            if (grande) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = if (r.tipo == Tipo.DOCUMENTO) 2 else 1
            ellipsize = TextUtils.TruncateAt.END
        })
        r.subtitulo?.let {
            textos.addView(TextView(this).apply {
                text = it
                setTextColor(paleta.secundario)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        f.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        // Contactos: botones de llamar y mensaje, como Spotlight.
        if (r.tipo == Tipo.CONTACTO && r.telefono != null) {
            f.addView(botonRedondo(Glifo.Forma.MENSAJE) {
                lanzar(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(r.telefono))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), null)
            })
            f.addView(botonRedondo(Glifo.Forma.TELEFONO) {
                lanzar(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(r.telefono))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), null)
            })
        }
        f.setOnClickListener { abrir(r, ic) }
        if (r.tipo == Tipo.APP && r.app != null) f.setOnLongClickListener { menuApp(f, r.app, r.titulo); true }
        if (r.ruta != null) f.setOnLongClickListener { menuArchivo(f, r); true }
        return f
    }

    private fun botonRedondo(forma: Glifo.Forma, accion: () -> Unit) = ImageView(this).apply {
        setImageDrawable(Glifo(forma, paleta.acento))
        background = RippleDrawable(ColorStateList.valueOf(paleta.pulsado), circulo(paleta.separador), null)
        setPadding(dp(9), dp(9), dp(9), dp(9))
        layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(8) }
        setOnClickListener { accion() }
    }

    private fun filaAviso(titulo: String, sub: String, accion: () -> Unit): View {
        val r = Resultado(Tipo.AVISO, titulo, sub)
        val v = fila(r, grande = false)
        v.setOnClickListener { accion() }
        return v
    }

    private fun filaSimple(titulo: String, fin: Drawable, accion: () -> Unit): View {
        val f = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            setPadding(dp(16), dp(8), dp(12), dp(8))
        }
        pulsable(f)
        f.addView(TextView(this).apply {
            text = titulo
            setTextColor(paleta.acento)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        f.addView(ImageView(this).apply { setImageDrawable(fin) }, LinearLayout.LayoutParams(dp(14), dp(14)))
        f.setOnClickListener { accion() }
        return f
    }

    /** Cuadrícula de iconos de 4 columnas dentro de una tarjeta, como las apps de Spotlight. */
    private fun cuadricula(apps: List<AppEntry>): View {
        val t = tarjeta().apply { setPadding(dp(6), dp(12), dp(6), dp(6)) }
        apps.chunked(4).forEach { grupo ->
            val filaV = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until 4) {
                val e = grupo.getOrNull(k)
                val celda = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(2), dp(4), dp(2), dp(8))
                }
                if (e != null) {
                    pulsable(celda)
                    celda.background = null
                    val ic = ImageView(this).apply {
                        setImageDrawable(Catalogo.icono(this@SearchActivity, e.cn))
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    celda.addView(ic, LinearLayout.LayoutParams(dp(56), dp(56)))
                    celda.addView(TextView(this).apply {
                        text = e.etiqueta
                        setTextColor(paleta.texto)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(0, dp(6), 0, 0)
                    })
                    val r = Motor.resultadoApp(e)
                    celda.setOnClickListener { abrir(r, ic) }
                    celda.setOnLongClickListener { menuApp(celda, e.cn, e.etiqueta); true }
                }
                filaV.addView(celda, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            t.addView(filaV)
        }
        return t
    }

    private fun pintarCalculo(expresion: String, resultado: String) {
        cabecera("Calculadora")
        val t = tarjeta().apply { setPadding(dp(16), dp(12), dp(16), dp(14)) }
        pulsable(t)
        t.addView(TextView(this).apply {
            text = expresion
            setTextColor(paleta.secundario)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        })
        t.addView(TextView(this).apply {
            text = "= $resultado"
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        })
        t.setOnClickListener {
            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Resultado", resultado))
            Toast.makeText(this, "Resultado copiado", Toast.LENGTH_SHORT).show()
        }
        lista.addView(t)
    }

    // ---------------------------------------------------------------- acciones

    private fun abrir(r: Resultado, origen: View?) {
        if (r.ruta != null) {
            abrirArchivo(r, compartir = false)
            return
        }
        if (r.tipo == Tipo.APP && r.clave != null) {
            val u = Motor.usos(this)
            u.edit().putInt(r.clave, u.getInt(r.clave, 0) + 1).apply()
        }
        val intent = r.intent ?: return
        val paquete = r.app?.packageName
        if (paquete != null && Autocongelar.congelada(this, paquete)) {
            Autocongelar.antesDeAbrir(this, paquete) { if (!isFinishing) lanzar(intent, null) }
            return
        }
        if (!lanzar(intent, origen)) {
            val alt = Motor.alternativaWeb(r, texto)
            if (alt == null || !lanzar(alt, null)) Toast.makeText(this, "No se puede abrir", Toast.LENGTH_SHORT).show()
        }
    }

    private fun lanzar(intent: Intent, origen: View?): Boolean = try {
        val opciones = origen?.let {
            ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle()
        }
        startActivity(intent, opciones)
        finish()
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun infoApp(paquete: String) {
        lanzar(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$paquete")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            null,
        )
    }

    /**
     * Menú al mantener pulsada una app: añadirla a la pantalla de inicio o desinstalarla y, con Shizuku,
     * información, extraer el APK, forzar la detención y congelarla.
     */
    private fun menuApp(ancla: View, cn: ComponentName, etiqueta: String) {
        val p = cn.packageName
        val opciones = ArrayList<Triple<String, Int, () -> Unit>>()
        opciones += Triple("Añadir a la pantalla de inicio", paleta.texto) { anadirAInicio(cn, etiqueta) }
        if (EnlacesBuscador.conShizuku()) {
            opciones += Triple("Información", paleta.texto) { informacionApp(p, etiqueta) }
            opciones += Triple("Extraer el APK", paleta.texto) {
                enSegundoPlano({ Espacio.extraerApk(this, p) }) { destino ->
                    aviso(if (destino != null) "Guardado en $destino" else "No se ha podido extraer")
                }
            }
            val enLista = Autocongelar.contiene(this, p)
            if (p != packageName) {
                opciones += Triple(if (enLista) "Quitar de la autocongelación" else "Autocongelar al apagar la pantalla", paleta.texto) {
                    val ahora = Autocongelar.alternar(this, p)
                    aviso(
                        if (ahora) "$etiqueta se congelará un minuto después de apagar la pantalla. Ábrela desde Catapult o el Buscador y se descongela sola."
                        else "$etiqueta ya no se congela",
                    )
                }
            }
            opciones += Triple("Forzar detención", paleta.texto) {
                enSegundoPlano({ Espacio.forzarDetencion(p) }) { aviso(if (it) "$etiqueta, detenida" else "No se ha podido detener") }
            }
            if (p != packageName) {
                opciones += Triple("Congelar", paleta.rojo) {
                    confirmar(
                        "¿Congelar $etiqueta?",
                        "No se podrá abrir ni funcionará en segundo plano hasta que la descongeles. Desaparece de la lista de apps; para descongelarla, busca «congeladas».",
                        "Congelar",
                    ) {
                        enSegundoPlano({ Espacio.congelar(p, true) }) { hecho ->
                            aviso(if (hecho) "$etiqueta, congelada" else "No se ha podido congelar")
                            if (hecho) Catalogo.cargar(this) { principal.post { if (!isFinishing) refrescar() } }
                        }
                    }
                }
            }
        }
        textoDesinstalar(p)?.let { opciones += Triple(it, paleta.rojo) { desinstalar(p) } }
        menu(ancla, opciones)
    }

    private fun menu(ancla: View, opciones: List<Triple<String, Int, () -> Unit>>) {
        ancla.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        esconderTeclado()
        val radio = dp(14f).toFloat()
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = redondeado(paleta.tarjetaAjustes, radio)
            clipToOutline = true
        }
        val ventana = PopupWindow(caja, dp(270), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(redondeado(paleta.tarjetaAjustes, radio))
            elevation = dp(16f).toFloat()
            isOutsideTouchable = true
        }
        fun opcion(texto: String, color: Int, accion: () -> Unit) {
            if (caja.childCount > 0) caja.addView(separador(0))
            caja.addView(TextView(this).apply {
                text = texto
                setTextColor(color)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(dp(16), dp(14), dp(16), dp(14))
                pulsable(this)
                setOnClickListener {
                    ventana.dismiss()
                    accion()
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        for ((texto, color, accion) in opciones) opcion(texto, color, accion)
        ventana.showAsDropDown(ancla, dp(12), -dp(8))
    }

    // ---------------------------------------------------------------- archivos, espacio y apps (Shizuku)

    private fun <T> enSegundoPlano(trabajo: () -> T, despues: (T) -> Unit) {
        if (hilo.isShutdown) return
        hilo.execute {
            val r = try {
                trabajo()
            } catch (_: Throwable) {
                principal.post { if (!isFinishing) aviso("No se ha podido hacer") }
                return@execute
            }
            principal.post { if (!isFinishing) despues(r) }
        }
    }

    private fun aviso(texto: String) = Toast.makeText(this, texto, Toast.LENGTH_LONG).show()

    private fun dialogo() = AlertDialog.Builder(
        this,
        if (paleta.oscuro) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert,
    )

    private fun confirmar(titulo: String, mensaje: String, boton: String, accion: () -> Unit) {
        esconderTeclado()
        dialogo().setTitle(titulo).setMessage(mensaje)
            .setPositiveButton(boton) { _, _ -> accion() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun etiquetaApp(paquete: String): String = etiquetas.getOrPut(paquete) {
        try {
            packageManager.getApplicationInfo(paquete, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
                .loadLabel(packageManager).toString()
        } catch (_: Exception) {
            paquete
        }
    }

    /** Dónde está un archivo, dicho para personas: «Descargas», «Datos de WhatsApp»… */
    private fun lugar(rel: String): String {
        val partes = rel.split('/')
        if (partes.size >= 3 && partes[0] == "Android") {
            val app = etiquetaApp(partes[2])
            return when (partes[1]) {
                "data" -> "Datos de $app"
                "media" -> "Multimedia de $app"
                "obb" -> "Archivos OBB de $app"
                else -> partes.dropLast(1).lastOrNull() ?: "Almacenamiento"
            }
        }
        if (partes.size == 2 && partes[0] == "Android") return "Android"
        if (partes.size < 2) return "Almacenamiento"
        val carpeta = partes[partes.size - 2]
        return when (carpeta.lowercase()) {
            "download" -> "Descargas"
            "screenshots" -> "Capturas"
            "camera" -> "Cámara"
            else -> carpeta
        }
    }

    private fun fechaCorta(ms: Long): String =
        if (ms <= 0) "" else java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale("es", "ES")).format(java.util.Date(ms))

    private fun resultadoArchivo(a: Indice.Archivo) = Resultado(
        Tipo.DOCUMENTO,
        a.nombre,
        listOf(lugar(a.rel), fechaCorta(a.fecha), Indice.tamano(a.tam)).filter { it.isNotEmpty() }.joinToString(" · "),
        clave = "doc",
        extension = a.ext.uppercase(java.util.Locale.ROOT).take(4),
        ruta = a.ruta,
    )

    private fun pintarArchivos() {
        val f = filtroArchivos ?: return
        cabecera(if (archivosTotal > 0) "Archivos · $archivosTotal" else "Archivos")
        if (f.etiquetas.isNotEmpty()) nota(f.etiquetas.joinToString(" · ").replaceFirstChar { it.uppercase() })
        if (documentos.isEmpty()) {
            lista.addView(tarjeta().apply { addView(filaAviso("Ningún archivo", "Prueba con otras palabras o filtros") {}) })
            return
        }
        val t = filas(documentos)
        if (archivosTotal > documentos.size && !masArchivos) {
            t.addView(separador(16))
            t.addView(filaSimple("Ver más", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) {
                masArchivos = true
                refrescar()
            })
        }
        lista.addView(t)
    }

    private fun nota(texto: String) {
        lista.addView(TextView(this).apply {
            text = texto
            setTextColor(paleta.secundario)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(4), 0, dp(4), dp(8))
        })
    }

    private fun tipoMime(nombre: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(nombre.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT))
            ?: "*/*"

    /**
     * Abre (o comparte) un archivo del índice. Los de `Android/data` y `Android/obb` la app no los puede leer:
     * Shizuku los copia antes a su carpeta.
     */
    private fun abrirArchivo(r: Resultado, compartir: Boolean) {
        val ruta = r.ruta ?: return
        val protegido = ruta.startsWith(Indice.RAIZ + "Android/data/") || ruta.startsWith(Indice.RAIZ + "Android/obb/")
        fun lanzarCon(archivo: File) {
            val uri = try {
                FileProvider.getUriForFile(this, "$packageName.archivos", archivo)
            } catch (_: Exception) {
                aviso("No se puede abrir")
                return
            }
            val mime = tipoMime(archivo.name)
            val intent = if (compartir) {
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    null,
                )
            } else {
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!lanzar(intent, null)) aviso("Ninguna app puede abrir este archivo")
        }
        if (!protegido && Motor.permisoArchivos(this)) {
            lanzarCon(File(ruta))
        } else {
            aviso("Preparando el archivo…")
            enSegundoPlano({ Espacio.copiaLegible(this, ruta) }) { copia ->
                if (copia == null) aviso("No se ha podido leer (hace falta Shizuku)") else lanzarCon(copia)
            }
        }
    }

    private fun menuArchivo(ancla: View, r: Resultado) {
        val ruta = r.ruta ?: return
        menu(
            ancla,
            listOf(
                Triple("Abrir", paleta.texto) { abrirArchivo(r, compartir = false) },
                Triple("Compartir", paleta.texto) { abrirArchivo(r, compartir = true) },
                Triple("Copiar la ruta", paleta.texto) {
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Ruta", ruta))
                    aviso("Ruta copiada")
                },
                Triple("Borrar", paleta.rojo) {
                    confirmar("¿Borrar «${r.titulo}»?", "Se borra del teléfono para siempre (no va a la papelera).", "Borrar") {
                        enSegundoPlano({ Espacio.borrar(ruta) }) { hecho ->
                            if (hecho) {
                                Indice.olvidar(ruta)
                                espacioGuardado = null
                                aviso("Borrado")
                                refrescar()
                            } else {
                                aviso("No se ha podido borrar")
                            }
                        }
                    }
                },
            ),
        )
    }

    private fun pintarEspacio(d: DatosEspacio) {
        val r = d.resumen
        cabecera("Espacio del teléfono")
        val t = tarjeta()
        if (r.total > 0) {
            t.addView(fila(
                Resultado(
                    Tipo.AVISO, "${Indice.tamano(r.libre)} libres de ${Indice.tamano(r.total)}",
                    "Ocupado: ${Indice.tamano(r.total - r.libre)}",
                    icono = IconoDocumento("GB"),
                ),
                grande = false,
            ))
        }
        if (r.cacheTotal >= 0) {
            t.addView(separador(16))
            t.addView(filaSimple("Borrar la caché de todas las apps (≈ ${Indice.tamano(r.cacheTotal)})", Glifo(Glifo.Forma.BORRAR, paleta.secundario)) {
                confirmar(
                    "¿Borrar la caché de todas las apps?",
                    "Solo se borran archivos temporales que las apps vuelven a crear cuando los necesitan: no se pierde nada tuyo (ni chats, ni fotos, ni sesiones). Alguna app puede tardar un poco más la primera vez.",
                    "Borrar caché",
                ) {
                    aviso("Borrando la caché…")
                    enSegundoPlano({ Espacio.borrarCaches() }) { liberado ->
                        espacioGuardado = null
                        aviso(if (liberado == null) "No se ha podido borrar" else "Liberados ${Indice.tamano(liberado)}")
                        refrescar()
                    }
                }
            })
        } else {
            t.addView(separador(16))
            t.addView(filaAviso("Con Shizuku, más", "Qué ocupa cada app, borrar las cachés y buscar en Android/data") {})
        }
        lista.addView(t)

        if (d.grandes.isNotEmpty()) {
            cabecera("Archivos más grandes")
            lista.addView(filas(d.grandes.map { resultadoArchivo(it) }))
        }
        if (d.carpetas.isNotEmpty()) {
            cabecera("Carpetas que más ocupan")
            val tc = tarjeta()
            d.carpetas.forEachIndexed { i, (rel, bytes) ->
                if (i > 0) tc.addView(separador(16))
                val nombre = lugar("$rel/x")
                tc.addView(filaSimple("$nombre · ${Indice.tamano(bytes)}", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) {
                    entrada.setText("carpeta:" + rel.lowercase(java.util.Locale.ROOT).replace(' ', '_'))
                    entrada.setSelection(entrada.text.length)
                })
            }
            lista.addView(tc)
        }
        val apps = r.apps.take(8)
        if (apps.isNotEmpty()) {
            cabecera("Apps que más ocupan")
            val ta = tarjeta()
            apps.forEachIndexed { i, a ->
                if (i > 0) ta.addView(separador())
                val icono = try {
                    packageManager.getApplicationIcon(a.paquete)
                } catch (_: Exception) {
                    null
                }
                val v = fila(
                    Resultado(
                        Tipo.AVISO, etiquetaApp(a.paquete),
                        "${Indice.tamano(a.total)} · datos ${Indice.tamano(a.datos)} · caché ${Indice.tamano(a.cache)}",
                        icono = icono,
                    ),
                    grande = false,
                )
                v.setOnClickListener { infoApp(a.paquete) }
                ta.addView(v)
            }
            lista.addView(ta)
            nota("Lo mide el sistema una vez al día. Toca una app para ir a sus ajustes.")
        }
    }

    private fun pintarCongeladas(l: List<Pair<String, String>>) {
        pintarAutocongelacion()
        cabecera("Apps congeladas")
        if (l.isEmpty()) {
            lista.addView(tarjeta().apply {
                addView(filaAviso("No hay apps congeladas", if (EnlacesBuscador.conShizuku()) "Mantén pulsada una app › Congelar" else "Hace falta Shizuku") {})
            })
            return
        }
        val t = tarjeta()
        l.forEachIndexed { i, (paquete, nombre) ->
            if (i > 0) t.addView(separador())
            val icono = try {
                packageManager.getApplicationIcon(
                    packageManager.getApplicationInfo(paquete, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS),
                )
            } catch (_: Exception) {
                null
            }
            val v = fila(Resultado(Tipo.AVISO, nombre, "Toca para descongelar", icono = icono), grande = false)
            v.setOnClickListener {
                enSegundoPlano({ Espacio.congelar(paquete, false) }) { hecho ->
                    aviso(if (hecho) "$nombre, descongelada" else "No se ha podido descongelar")
                    if (hecho) Catalogo.cargar(this) { principal.post { if (!isFinishing) refrescar() } }
                    refrescar()
                }
            }
            t.addView(v)
        }
        lista.addView(t)
    }

    private fun pintarAutocongelacion() {
        cabecera("Autocongelación")
        nota("Se congelan un minuto después de apagar la pantalla y se descongelan al abrirlas desde Catapult o el Buscador. Para añadir una, mantenla pulsada en el Buscador.")
        val lista0 = Autocongelar.lista(this).map { it to etiquetaApp(it) }.sortedBy { normalizar(it.second) }
        val t = tarjeta()
        if (lista0.isEmpty()) {
            t.addView(filaAviso("Ninguna app", if (EnlacesBuscador.conShizuku()) "Mantén pulsada una app › Autocongelar" else "Hace falta Shizuku") {})
        }
        lista0.forEachIndexed { i, (paquete, nombre) ->
            if (i > 0) t.addView(separador())
            val icono = try {
                packageManager.getApplicationIcon(paquete)
            } catch (_: Exception) {
                null
            }
            val estado = if (Autocongelar.congelada(this, paquete)) "Congelada ahora" else "Despierta"
            val v = fila(Resultado(Tipo.AVISO, nombre, "$estado · toca para quitarla", icono = icono), grande = false)
            v.setOnClickListener {
                Autocongelar.alternar(this, paquete)
                aviso("$nombre ya no se congela")
                refrescar()
            }
            t.addView(v)
        }
        if (lista0.isNotEmpty() && EnlacesBuscador.conShizuku()) {
            t.addView(separador(16))
            t.addView(filaSimple("Congelarlas todas ahora", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) {
                enSegundoPlano({ Autocongelar.congelarTodas(this) }) { aviso("Congeladas"); refrescar() }
            })
            t.addView(separador(16))
            t.addView(filaSimple("Descongelarlas todas ahora", Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) {
                Autocongelar.descongelarTodas(this) { if (!isFinishing) { aviso("Descongeladas"); refrescar() } }
            })
        }
        lista.addView(t)
    }

    private fun pintarBateria(b: Bateria.Informe) {
        cabecera("Batería")
        val t = tarjeta()
        val linea2 = listOfNotNull(
            b.salud?.let { "salud $it %" },
            b.ciclos?.let { "$it ciclos" },
            b.capacidad?.let { "$it mAh" },
        ).joinToString(" · ")
        t.addView(fila(
            Resultado(
                Tipo.AVISO,
                (if (b.nivel >= 0) "${b.nivel} %" else "Batería") + if (b.cargando) " · cargando" else "",
                linea2.ifEmpty { null },
                icono = iconoComando(
                    getDrawable(R.drawable.ic_bateria)?.mutate(),
                    when {
                        b.cargando || b.nivel > 50 -> 0xFF34C759.toInt()
                        b.nivel > 20 -> 0xFFFF9F0A.toInt()
                        else -> 0xFFFF3B30.toInt()
                    },
                ),
            ),
            grande = false,
        ))
        lista.addView(t)
        if (!b.conShizuku) {
            nota("Con Shizuku, qué apps gastan más y cuántas veces despiertan el móvil.")
            return
        }
        if (b.apps.isEmpty()) {
            nota("El sistema no ha dado el gasto por app (puede pasar justo después de cargar del todo).")
            return
        }
        cabecera("Lo que más gasta")
        val total = b.gastado?.takeIf { it >= 1 }
        nota(
            "Desde la última carga completa" + (total?.let { " · ${"%.0f".format(it)} mAh en total" } ?: "") + ". Toca una app para frenarla." +
                if (total == null || b.cargando) " Android pone la cuenta a cero al cargar: con el móvil enchufado o recién cargado las cifras son pequeñas." else ""
        )
        val ta = tarjeta()
        b.apps.take(12).forEachIndexed { i, a ->
            if (i > 0) ta.addView(separador())
            val icono = try {
                packageManager.getApplicationIcon(a.paquete)
            } catch (_: Exception) {
                null
            }
            val partes = ArrayList<String>()
            if (a.mah >= 0.5) {
                val pct = b.gastado?.takeIf { it > 0 }?.let { " (${"%.0f".format(a.mah * 100 / it)} %)" } ?: ""
                partes += "${"%.0f".format(a.mah)} mAh$pct"
            }
            if (a.despertares > 0) partes += "despertó el móvil ${a.despertares} ${if (a.despertares == 1) "vez" else "veces"}"
            if (Autocongelar.contiene(this, a.paquete)) partes += "autocongelada"
            val nombre = etiquetaApp(a.paquete)
            val v = fila(Resultado(Tipo.AVISO, nombre, partes.joinToString(" · "), icono = icono), grande = false)
            v.setOnClickListener {
                val p = a.paquete
                val enLista = Autocongelar.contiene(this, p)
                menu(it, listOf(
                    Triple("Forzar detención", paleta.texto) {
                        enSegundoPlano({ Espacio.forzarDetencion(p) }) { hecho -> aviso(if (hecho) "$nombre, detenida" else "No se ha podido detener") }
                    },
                    Triple(if (enLista) "Quitar de la autocongelación" else "Autocongelar al apagar la pantalla", paleta.texto) {
                        val ahora = Autocongelar.alternar(this, p)
                        aviso(if (ahora) "$nombre se congelará al apagar la pantalla" else "$nombre ya no se congela")
                        pintar()
                    },
                    Triple("Abrir en Ajustes", paleta.texto) { infoApp(p) },
                ))
            }
            ta.addView(v)
        }
        lista.addView(ta)
        nota("Lo mide el sistema; las apps del sistema no salen.")
    }

    // ---------------------------------------------------------------- comandos

    private fun cargarComandos() {
        val fuente = EnlacesBuscador.comandos ?: return
        if (hilo.isShutdown) return
        hilo.execute {
            val l = try {
                fuente(this).map { it to normalizar(it.titulo) }
            } catch (_: Throwable) {
                emptyList()
            }
            todosComandos = l
            principal.post { if (!isFinishing && texto.isNotEmpty()) pintar() }
        }
    }

    private fun buscarComandos(q: String): List<EnlacesBuscador.Comando> {
        if (q.length < 2) return emptyList()
        return todosComandos
            .map { (c, norm) -> c to maxOf(puntuar(norm, q), if (c.claves.split(' ').any { it.startsWith(q) || q == it }) 2 else 0) }
            .filter { it.second >= 2 }
            .sortedByDescending { it.second }
            .take(4)
            .map { it.first }
    }

    /** El icono del comando, blanco sobre un cuadrado de color, como los de los ajustes. */
    private fun iconoComando(d: Drawable?, color: Int = 0xFFF57C00.toInt()): Drawable {
        if (d == null) return IconoCuadrado(paleta.acento, Glifo.Forma.CHECK)
        val fondo = android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(9f).toFloat()
        }
        d.setTint(Color.WHITE)
        return android.graphics.drawable.LayerDrawable(arrayOf(fondo, d)).apply {
            val m = dp(8)
            setLayerInset(1, m, m, m, m)
        }
    }

    private fun informacionApp(paquete: String, etiqueta: String) {
        esconderTeclado()
        enSegundoPlano({
            val pm = packageManager
            val info = pm.getPackageInfo(paquete, 0)
            val ai = info.applicationInfo
            val apk = ((listOf(ai?.sourceDir) + (ai?.splitSourceDirs?.toList() ?: emptyList())))
                .filterNotNull().sumOf { File(it).length() }
            val origen = try {
                val instalador = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pm.getInstallSourceInfo(paquete).installingPackageName
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstallerPackageName(paquete)
                }
                instalador?.let { etiquetaApp(it) }
            } catch (_: Exception) {
                null
            }
            val enDisco = (espacioGuardado?.resumen ?: Espacio.resumen()).apps.firstOrNull { it.paquete == paquete }
            val f = java.text.SimpleDateFormat("d MMM yyyy, H:mm", java.util.Locale("es", "ES"))
            buildString {
                append("Versión: ${info.versionName} (${info.longVersionCode})\n")
                append("Paquete: $paquete\n")
                append("Instalada: ${f.format(java.util.Date(info.firstInstallTime))}\n")
                append("Actualizada: ${f.format(java.util.Date(info.lastUpdateTime))}\n")
                append("Instalada desde: ${origen ?: "desconocido"}\n")
                append("APK: ${Indice.tamano(apk)}")
                if (ai?.splitSourceDirs?.isNotEmpty() == true) append(" (en ${ai.splitSourceDirs!!.size + 1} partes)")
                append("\n")
                if (enDisco != null) append("Datos: ${Indice.tamano(enDisco.datos)} · caché: ${Indice.tamano(enDisco.cache)}\n")
                if (ai != null) append("Android de destino: ${ai.targetSdkVersion}")
            }
        }) { texto ->
            dialogo().setTitle(etiqueta).setMessage(texto).setPositiveButton("Cerrar", null).show()
        }
    }

    /** «Desinstalar», «Desinstalar actualizaciones» (app del sistema actualizada) o nada (app del sistema). */
    private fun textoDesinstalar(paquete: String): String? {
        val info = try {
            packageManager.getApplicationInfo(paquete, 0)
        } catch (_: Exception) {
            return null
        }
        return when {
            info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0 -> "Desinstalar actualizaciones"
            info.flags and ApplicationInfo.FLAG_SYSTEM != 0 -> null
            else -> "Desinstalar"
        }
    }

    private fun desinstalar(paquete: String) {
        mantenerAbierta = true
        recargarApps = true
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$paquete")))
        } catch (_: Exception) {
            mantenerAbierta = false
            recargarApps = false
            infoApp(paquete) // su página de ajustes también tiene el botón de desinstalar
        }
    }

    /** Pide al launcher un acceso directo a la app (el launcher enseña su diálogo de confirmación). */
    private fun anadirAInicio(cn: ComponentName, etiqueta: String) {
        EnlacesBuscador.anadirAInicio?.let {
            it(this, cn)
            Toast.makeText(this, "Añadida a la pantalla de inicio", Toast.LENGTH_SHORT).show()
            return
        }
        val gestor = getSystemService(ShortcutManager::class.java)
        if (gestor == null || !gestor.isRequestPinShortcutSupported) {
            Toast.makeText(this, "Tu pantalla de inicio no permite añadir accesos directos", Toast.LENGTH_LONG).show()
            return
        }
        val original = Catalogo.icono(this, cn) ?: packageManager.defaultActivityIcon
        val dibujo = original.constantState?.newDrawable(resources)?.mutate() ?: original
        val lado = dp(64)
        val mapa = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        dibujo.setBounds(0, 0, lado, lado)
        dibujo.draw(Canvas(mapa))
        val acceso = ShortcutInfo.Builder(this, "app:" + cn.flattenToShortString())
            .setShortLabel(etiqueta)
            .setLongLabel(etiqueta)
            .setIcon(Icon.createWithBitmap(mapa))
            .setIntent(Motor.intentApp(cn))
            .build()
        val pedido = try {
            gestor.requestPinShortcut(acceso, null)
        } catch (_: Exception) {
            false
        }
        if (pedido) {
            mantenerAbierta = true
            Toast.makeText(
                this,
                "Si no aparece, en Xiaomi da a ${EnlacesBuscador.nombreApp(this)} el permiso «Accesos directos en la pantalla de inicio»",
                Toast.LENGTH_LONG,
            ).show()
        } else {
            Toast.makeText(this, "No se ha podido añadir", Toast.LENGTH_SHORT).show()
        }
    }

    private fun abrirAjustes() {
        mantenerAbierta = true
        startActivity(Intent(this, AjustesActivity::class.java))
    }

    private fun pedirContactos() {
        mantenerAbierta = true
        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTOS)
    }

    private fun pedirArchivos() {
        mantenerAbierta = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Permisos.abrir(this, Permisos.intentsArchivos(this), nuevaTarea = false)) mantenerAbierta = false
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQ_ARCHIVOS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        mantenerAbierta = false
        refrescar()
    }
}
