package com.atajosbotones.app.buscador

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import kotlin.math.abs

/**
 * Parte del Buscador dentro del servicio de accesibilidad único de la app (ServicioAtajos), que le
 * pasa sus eventos. Integra el buscador en el sistema:
 *
 * 1. Zona de gesto: una franja invisible que solo existe mientras el launcher (pantalla de inicio o
 *    cajón de apps) está delante. Deslizar hacia abajo sobre ella abre el buscador; cualquier otro
 *    toque o deslizamiento se reenvía al launcher.
 * 2. Sustituir la búsqueda del launcher: si el cajón enfoca su barra de búsqueda, o se abre el
 *    buscador propio de HyperOS desde el launcher, se abre este en su lugar.
 *
 * Solo mira qué app está delante (nombre del paquete); no lee el contenido de la pantalla.
 */
class ModuloGesto(private val s: AccessibilityService) {

    companion object {
        @Volatile
        var instancia: ModuloGesto? = null
            private set

        /** Buscadores del sistema que se sustituyen cuando se abren desde el launcher. */
        private val BUSCADORES_SISTEMA = setOf(
            "com.android.quicksearchbox",
            "com.miui.quicksearchbox",
        )
    }

    private val principal = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var zona: ZonaGesto? = null
    private var paramsZona: WindowManager.LayoutParams? = null
    private var paqueteInicio: String? = null
    private var inicioDelante = false
    private var ultimoInicio = 0L
    private var claseInicio = ""
    private var ultimoPaquete: String? = null
    private var ultimaSustitucion = 0L
    private var reproduciendo = false

    private val oyentePrefs = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> actualizarZona() }

    private val receptorPaquetes = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            paqueteInicio = null
            Catalogo.olvidarIconos()
            Catalogo.cargar(c)
        }
    }

    private val evaluar = Runnable { evaluarVentanas() }

    private val packageManager get() = s.packageManager
    private val resources get() = s.resources

    fun conectar() {
        instancia = this
        wm = s.getSystemService(WindowManager::class.java)
        Prefs.sp(s).registerOnSharedPreferenceChangeListener(oyentePrefs)
        val filtro = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) s.registerReceiver(receptorPaquetes, filtro, Context.RECEIVER_NOT_EXPORTED)
        else s.registerReceiver(receptorPaquetes, filtro)
        Catalogo.cargar(s)
        evaluarPronto()
    }

    fun desconectar() {
        if (instancia === this) instancia = null
        quitarZona()
        try {
            Prefs.sp(s).unregisterOnSharedPreferenceChangeListener(oyentePrefs)
        } catch (_: Exception) {
        }
        try {
            s.unregisterReceiver(receptorPaquetes)
        } catch (_: Exception) {
        }
    }

    fun alCambiarConfiguracion() {
        actualizarZona()
    }

    private fun paqueteInicio(): String? {
        paqueteInicio?.let { return it }
        val ri = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        // Si la pantalla de inicio es la de esta misma app, ella ya tiene el gesto: aquí no se pone la franja
        // (si no, saldría también encima de las demás pantallas de la app, que son del mismo paquete).
        return ri?.activityInfo?.packageName?.takeIf { it != "android" && it != s.packageName }.also { paqueteInicio = it }
    }

    // ------------------------------------------------------------------ eventos

    fun alEvento(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        when (e.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val inicio = paqueteInicio()
                val estabaInicio = inicioDelante
                if (pkg != "com.android.systemui" && pkg != s.packageName) ultimoPaquete = pkg
                if (pkg == inicio) {
                    claseInicio = e.className?.toString().orEmpty()
                    ultimoInicio = SystemClock.uptimeMillis()
                    // Se pone la franja ya, sin esperar a que acabe la animación de cerrar la app (en
                    // HyperOS 4 dura bastante); la evaluación de las ventanas la corrige si hace falta.
                    if (!claseInicio.contains("recents", true) && !inicioDelante) {
                        inicioDelante = true
                        actualizarZona()
                    }
                } else if (inicioDelante && pkg != "com.android.systemui" && pkg != s.packageName && pkg !in teclados) {
                    // Se abre otra app: la franja se quita ya, para no tapar sus primeros toques.
                    inicioDelante = false
                    actualizarZona()
                }
                if (pkg in BUSCADORES_SISTEMA && sustituir() &&
                    SystemClock.uptimeMillis() - ultimoInicio < 4000 && estabaInicio
                ) {
                    // Se ha abierto el buscador de HyperOS desde el launcher: lo cerramos y abrimos el nuestro.
                    s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                    principal.postDelayed({ abrirBuscador(false) }, 90)
                }
                evaluarPronto()
            }
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                // La barra de búsqueda del cajón de apps recibe el foco (al tocarla o al abrir el cajón).
                if (pkg == paqueteInicio() && sustituir() && esCampoTexto(e)) abrirBuscador(false)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> evaluarPronto()
        }
    }

    private fun sustituir() = Prefs.b(s, Prefs.SUSTITUIR_BUSQUEDA)

    private fun esCampoTexto(e: AccessibilityEvent): Boolean {
        val cls = e.className?.toString() ?: return false
        return cls.contains("EditText") || cls.contains("SearchView") || cls.contains("AutoCompleteTextView")
    }

    private val evaluarOtraVez = Runnable { evaluarVentanas() }
    private val evaluarTarde = Runnable { evaluarVentanas() }

    private val teclados: Set<String> by lazy {
        try {
            s.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .enabledInputMethodList.map { it.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    /**
     * Mira las ventanas en cuanto el sistema avisa y otra vez a los 200 y 750 ms: en HyperOS 4
     * (Android 16) las animaciones son más largas y la lista de ventanas cambia por el camino.
     */
    fun evaluarPronto() {
        principal.removeCallbacks(evaluar)
        principal.removeCallbacks(evaluarOtraVez)
        principal.removeCallbacks(evaluarTarde)
        principal.post(evaluar)
        principal.postDelayed(evaluarOtraVez, 200)
        principal.postDelayed(evaluarTarde, 750)
    }

    /** ¿Está el launcher delante y sin nada encima (panel de notificaciones, recientes…)? */
    private fun evaluarVentanas() {
        val inicio = paqueteInicio()
        var delante = false
        try {
            val ventanas = s.windows
            val apps = ventanas.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            val arriba = apps.maxByOrNull { it.layer }
            // Si la ventana aún no da su contenido, vale la última app que se puso delante.
            val paquete = arriba?.root?.packageName?.toString() ?: arriba?.let { ultimoPaquete }
            // Al volver al inicio, el inicio recibe el foco antes de que desaparezca la ventana de la app
            // que se cierra (que sigue encima mientras dura la animación): con eso basta.
            val enfocada = apps.firstOrNull { it.isFocused }
            val paqueteEnfocada = enfocada?.root?.packageName?.toString()
            val ventanaInicio = when {
                paquete == inicio -> arriba
                enfocada != null && paqueteEnfocada == inicio -> enfocada
                else -> null
            }
            val altoPantalla = resources.displayMetrics.heightPixels
            val sistemaGrande = ventanaInicio != null && ventanas.any { v ->
                v.type == AccessibilityWindowInfo.TYPE_SYSTEM && v.layer > ventanaInicio.layer &&
                    android.graphics.Rect().also { v.getBoundsInScreen(it) }.height() > altoPantalla / 3
            }
            // HyperOS 4 deja ventanas del sistema grandes y transparentes encima del inicio (isla, fondos
            // desenfocados…). Solo cuenta como tapado si el inicio ha perdido el foco, que es lo que pasa
            // cuando de verdad se abre el panel o los recientes.
            val tapado = sistemaGrande && ventanaInicio?.isFocused != true
            delante = ventanaInicio != null && !tapado && !claseInicio.contains("recents", true)
            // Justo después de que el inicio avise de que vuelve, se mantiene la franja aunque la app que
            // se cierra siga encima (y con el foco), mientras no se haya puesto delante otra app después.
            val reciente = SystemClock.uptimeMillis() - ultimoInicio < 700 && !claseInicio.contains("recents", true)
            if (!delante && reciente && ultimoPaquete == inicio) delante = true
        } catch (_: Exception) {
        }
        inicioDelante = delante
        actualizarZona()
    }

    // ------------------------------------------------------------------ abrir el buscador

    fun abrirBuscador(desdeGesto: Boolean) {
        if (SearchActivity.abierta) return
        val ahora = System.currentTimeMillis()
        // Evita reabrirlo en bucle cuando el launcher recupera el foco al cerrar el buscador.
        if (!desdeGesto && (ahora - SearchActivity.ultimoCierre < 1500 || ahora - ultimaSustitucion < 800)) return
        ultimaSustitucion = ahora
        try {
            s.startActivity(
                Intent(s, SearchActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        } catch (_: Exception) {
        }
    }

    /**
     * Si el sistema ha bajado las notificaciones o el centro de control con el mismo deslizamiento, se
     * suben (Android 12+). Si no hay panel abierto, no hace nada.
     */
    private fun cerrarPanelSistema() {
        if (Build.VERSION.SDK_INT < 31) return
        val cerrar = Runnable {
            try {
                s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            } catch (_: Exception) {
            }
        }
        principal.postDelayed(cerrar, 150)
        principal.postDelayed(cerrar, 450)
    }

    // ------------------------------------------------------------------ zona de gesto

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun actualizarZona() {
        if (instancia == null) return
        val mostrar = Prefs.b(s, Prefs.ZONA_GESTO) &&
            (inicioDelante || (AjustesActivity.visible && Prefs.b(s, Prefs.ZONA_VISIBLE)))
        if (!mostrar) {
            quitarZona()
            return
        }
        val m = resources.displayMetrics
        val ancho = m.widthPixels * Prefs.i(s, Prefs.ZONA_ANCHO).coerceIn(30, 100) / 100
        val alto = dp(Prefs.i(s, Prefs.ZONA_ALTO).coerceIn(32, 200))
        val y = (m.heightPixels * Prefs.i(s, Prefs.ZONA_POSICION).coerceIn(0, 90) / 100)
            .coerceAtMost(m.heightPixels - alto)
        val visible = Prefs.b(s, Prefs.ZONA_VISIBLE)

        val lp = paramsZona ?: WindowManager.LayoutParams(
            ancho, alto,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
        lp.width = ancho
        lp.height = alto
        lp.y = y
        paramsZona = lp

        val z = zona
        if (z == null) {
            val nueva = ZonaGesto(s)
            nueva.mostrarGuia(visible)
            try {
                wm?.addView(nueva, lp)
                zona = nueva
            } catch (_: Exception) {
            }
        } else {
            z.mostrarGuia(visible)
            try {
                wm?.updateViewLayout(z, lp)
            } catch (_: Exception) {
            }
        }
    }

    private fun quitarZona() {
        val z = zona ?: return
        zona = null
        try {
            wm?.removeViewImmediate(z)
        } catch (_: Exception) {
        }
    }

    /** Deja pasar los toques un momento mientras se reproduce el gesto en el launcher. */
    private fun atravesable(si: Boolean) {
        val z = zona ?: return
        val lp = paramsZona ?: return
        lp.flags = if (si) lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        else lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        try {
            wm?.updateViewLayout(z, lp)
        } catch (_: Exception) {
        }
    }

    /** Reenvía al launcher un toque o deslizamiento que no era el gesto del buscador. */
    private fun reproducir(puntos: List<FloatArray>, duracion: Long) {
        if (puntos.isEmpty()) return
        val path = Path()
        path.moveTo(puntos[0][0], puntos[0][1])
        if (puntos.size == 1) path.lineTo(puntos[0][0], puntos[0][1])
        for (k in 1 until puntos.size) path.lineTo(puntos[k][0], puntos[k][1])
        val dur = duracion.coerceIn(1L, GestureDescription.getMaxGestureDuration())
        val gesto = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, dur))
            .build()
        reproduciendo = true
        atravesable(true)
        val terminar = Runnable {
            atravesable(false)
            reproduciendo = false
        }
        val fin = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { principal.postDelayed(terminar, 40) }
            override fun onCancelled(g: GestureDescription?) { principal.postDelayed(terminar, 40) }
        }
        // Espera a que el sistema aplique «no tocable»; si no, el toque reenviado volvería a la franja.
        principal.postDelayed({
            val ok = try {
                s.dispatchGesture(gesto, fin, principal)
            } catch (_: Exception) {
                false
            }
            if (!ok) terminar.run()
        }, 50)
    }

    /** Franja invisible que detecta el deslizamiento hacia abajo. */
    @SuppressLint("ViewConstructor")
    private inner class ZonaGesto(c: Context) : View(c) {
        private var x0 = 0f
        private var y0 = 0f
        private var t0 = 0L
        private var disparado = false
        private val puntos = ArrayList<FloatArray>()
        private val umbral = dp(36)

        fun mostrarGuia(si: Boolean) {
            background = if (si) redondeado(0x550A84FF, dp(16).toFloat()) else null
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (reproduciendo) return true
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.rawX; y0 = ev.rawY; t0 = ev.eventTime
                    disparado = false
                    puntos.clear()
                    puntos += floatArrayOf(ev.rawX, ev.rawY)
                }
                MotionEvent.ACTION_MOVE -> {
                    puntos += floatArrayOf(ev.rawX, ev.rawY)
                    val dy = ev.rawY - y0
                    val dx = ev.rawX - x0
                    if (!disparado && dy > umbral && dy > abs(dx) * 1.3f) disparar()
                }
                MotionEvent.ACTION_UP -> {
                    puntos += floatArrayOf(ev.rawX, ev.rawY)
                    if (!disparado) reproducir(ArrayList(puntos), ev.eventTime - t0)
                }
                MotionEvent.ACTION_CANCEL -> {
                    // HyperOS 4 se queda el deslizamiento hacia abajo para bajar las notificaciones y nos
                    // manda CANCEL a mitad. Si ya iba claramente hacia abajo, era nuestro gesto. (Se mira el
                    // último punto recibido: algunos sistemas mandan el CANCEL sin coordenadas.)
                    val ultimo = puntos.lastOrNull() ?: floatArrayOf(x0, y0)
                    val dy = ultimo[1] - y0
                    val dx = ultimo[0] - x0
                    if (!disparado && dy > umbralCorto && dy > abs(dx) * 1.3f) disparar()
                    disparado = false
                }
            }
            return true
        }

        private val umbralCorto = dp(10)

        private fun disparar() {
            disparado = true
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            abrirBuscador(true)
            cerrarPanelSistema()
        }
    }
}
