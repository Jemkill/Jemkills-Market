package com.atajosbotones.app.barra

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import com.atajosbotones.app.buscador.ModuloGesto

/**
 * Parte de la barra de navegación dentro del servicio de accesibilidad único (ServicioAtajos), que
 * le pasa sus eventos. Pone una ventana de accesibilidad pegada al borde de abajo, encima de la barra
 * del sistema, y la quita cuando no conviene (horizontal, pantalla completa, bloqueo, teclado).
 *
 * Solo mira qué tipo de ventanas hay y dónde están, y dónde quedan los botones de la barra del sistema
 * para poner los suyos encima; no lee el contenido de la pantalla.
 */
class ModuloBarra(private val s: AccessibilityService) {
    private val principal = Handler(Looper.getMainLooper())
    private val wm = s.getSystemService(WindowManager::class.java)
    private val vistas = mutableListOf<VistaBarra>()
    private var ajustes = PrefsBarra.leer(s)

    /**
     * Pantalla completa: se mira la barra de estado (arriba), que existe con botones y con gestos aunque se
     * oculte el indicador de gestos. ¿Se ha visto alguna vez? Si no, no se intenta adivinar.
     */
    private var barraEstadoVista = false
    private var barraEstadoPresente = true
    private var tecladoDelante = false

    /** Giro actual de la flecha de Atrás (0 normal, -90 hacia abajo con el teclado). */
    private var giroAtras = 0f
    private var animGiro: ValueAnimator? = null

    private val alCambiarPrefs = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        ajustes = PrefsBarra.leer(s)
        actualizar()
    }

    private val receptorPantalla = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // Al encender o desbloquear, la pantalla de bloqueo tarda un poco en irse y luego no siempre llega
            // otro evento: se mira varias veces seguidas hasta que la barra pueda salir.
            finRevision = SystemClock.uptimeMillis() + 2000
            principal.removeCallbacks(revisarBloqueo)
            principal.post(revisarBloqueo)
        }
    }

    private var finRevision = 0L

    private val revisarBloqueo = object : Runnable {
        override fun run() {
            evaluar.run()
            if (vistas.isNotEmpty() || !ajustes.activa) return
            val bloqueado = s.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            val encendida = s.getSystemService(PowerManager::class.java)?.isInteractive == true
            // Mientras se ve la pantalla de bloqueo se sigue mirando (es solo una consulta, cada 200 ms).
            if (encendida && (bloqueado || SystemClock.uptimeMillis() < finRevision)) {
                principal.postDelayed(this, if (bloqueado) 200 else 100)
            }
        }
    }

    private val evaluar = Runnable {
        try {
            mirarVentanas()
        } catch (_: Exception) {
        }
        actualizar()
    }

    fun conectar() {
        instancia = this
        PrefsBarra.p(s).registerOnSharedPreferenceChangeListener(alCambiarPrefs)
        ContextCompat.registerReceiver(
            s, receptorPantalla,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        actualizar()
    }

    fun desconectar() {
        if (instancia === this) instancia = null
        PrefsBarra.p(s).unregisterOnSharedPreferenceChangeListener(alCambiarPrefs)
        try {
            s.unregisterReceiver(receptorPantalla)
        } catch (_: Exception) {
        }
        principal.removeCallbacksAndMessages(null)
        animGiro?.cancel()
        quitar()
    }

    fun alEvento(e: AccessibilityEvent) {
        if (!ajustes.activa) return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) actualizarPronto()
    }

    fun alCambiarConfiguracion() {
        actualizarPronto()
    }

    private fun actualizarPronto() {
        principal.removeCallbacks(evaluar)
        principal.postDelayed(evaluar, 40)
    }

    // ------------------------------------------------------------------ qué hay en pantalla

    private fun mirarVentanas() {
        val (anchoPantalla, altoPantalla) = tamanoPantalla()
        val vertical = s.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val altoNav = altoBarraSistema().coerceAtLeast(dp(24))
        val altoEstado = altoDimen("status_bar_height").coerceAtLeast(dp(16))
        var barra = false
        var teclado = false
        val r = Rect()
        for (v in s.windows) {
            when (v.type) {
                AccessibilityWindowInfo.TYPE_INPUT_METHOD -> teclado = true
                AccessibilityWindowInfo.TYPE_SYSTEM -> {
                    v.getBoundsInScreen(r)
                    // La barra de estado: ventana del sistema ancha, baja y pegada arriba.
                    if (r.top <= 0 && r.height() <= altoEstado * 2 && r.width() >= anchoPantalla * 0.8f) barra = true
                    // La barra de navegación del sistema: ancha, baja y pegada abajo.
                    else if (vertical && ajustes.alinearSistema && r.bottom >= altoPantalla - 2 &&
                        r.height() <= altoNav * 2 && r.width() >= anchoPantalla * 0.8f
                    ) botonesSistema(v, anchoPantalla)?.let { PrefsBarra.guardarCentros(s, it) }
                }
            }
        }
        if (barra) barraEstadoVista = true
        barraEstadoPresente = barra
        tecladoDelante = teclado
        // Tras tocar Atrás con el teclado abierto, la flecha ya ha vuelto: la ventana del teclado sigue un
        // momento mientras se esconde y no debe volver a girarla.
        val ahora = SystemClock.uptimeMillis()
        if (teclado && ahora < ignorarTecladoHasta) {
            principal.postDelayed(evaluar, ignorarTecladoHasta - ahora + 20)
        } else {
            girarAtras(if (teclado && ajustes.atrasConTeclado) -90f else 0f)
        }
    }

    /** Centros de los botones de la barra del sistema (fracción del ancho), de izquierda a derecha. */
    private fun botonesSistema(v: AccessibilityWindowInfo, ancho: Int): List<Float>? {
        val raiz = v.root ?: return null
        val centros = mutableListOf<Float>()
        val r = Rect()
        fun recorrer(n: AccessibilityNodeInfo, profundidad: Int) {
            if (profundidad > 15) return
            if (n.isClickable && n.isVisibleToUser) {
                n.getBoundsInScreen(r)
                if (r.width() in 1 until ancho / 2) {
                    centros += r.exactCenterX() / ancho
                    return
                }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { recorrer(it, profundidad + 1) }
        }
        try {
            recorrer(raiz, 0)
        } catch (_: Exception) {
            return null
        }
        return centros.sorted().takeIf { it.size in 2..AjustesBarra.MAX_BOTONES }
    }

    /** Gira la flecha de Atrás con una animación corta, como la barra del sistema. */
    private fun girarAtras(destino: Float) {
        val enMarcha = animGiro?.isRunning == true
        if ((enMarcha && destinoGiro == destino) || (!enMarcha && giroAtras == destino)) return
        destinoGiro = destino
        animGiro?.cancel()
        animGiro = ValueAnimator.ofFloat(giroAtras, destino).apply {
            // A la ida acompaña al teclado; a la vuelta casi de golpe, que el teclado ya se va.
            duration = if (destino == 0f) 50 else 90
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                giroAtras = it.animatedValue as Float
                vistas.forEach { v -> v.invalidate() }
            }
            start()
        }
    }

    private var destinoGiro = 0f

    /** Hasta cuándo no se hace caso a la ventana del teclado (se está cerrando). */
    private var ignorarTecladoHasta = 0L

    private fun debeVerse(): Boolean {
        val a = ajustes
        if (!a.activa || a.botones.isEmpty()) return false
        if (a.ocultarHorizontal && s.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return false
        if (s.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return false
        if (a.ocultarPantallaCompleta && barraEstadoVista && !barraEstadoPresente) return false
        if (a.ocultarTeclado && tecladoDelante) return false
        return true
    }

    // ------------------------------------------------------------------ ventana

    /**
     * Con fondo, una sola ventana a todo el ancho. Con el fondo al 0 % («pasante»), una ventanita por
     * botón: lo que queda entre ellos no es de la barra y los toques llegan a la app de debajo.
     */
    private fun actualizar() {
        if (!debeVerse()) {
            quitar()
            return
        }
        val alto = if (ajustes.altoDp > 0) dp(ajustes.altoDp) else altoBarraSistema().takeIf { it > 0 } ?: dp(48)
        val pasante = Color.alpha(ajustes.fondoFinal) == 0
        val ventanas: List<Pair<Int?, WindowManager.LayoutParams>> = if (!pasante) {
            listOf(null to parametros(WindowManager.LayoutParams.MATCH_PARENT, alto, 0, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL))
        } else {
            val ancho = tamanoPantalla().first.toFloat()
            Pictogramas.huecos(ancho, alto.toFloat(), ajustes).mapIndexedNotNull { i, r ->
                if (ajustes.botones[i].accion == AccionBarra.VACIO) return@mapIndexedNotNull null
                val w = r.width().coerceAtMost(alto * 1.5f).coerceAtLeast(minOf(r.width(), alto.toFloat())).toInt()
                val x = (r.centerX() - w / 2f).toInt()
                i to parametros(w, alto, x, Gravity.BOTTOM or Gravity.LEFT)
            }
        }
        // Si cambia el número o el tipo de ventanas, se rehacen; si no, solo se recolocan.
        if (vistas.map { it.indice } != ventanas.map { it.first }) quitar()
        if (vistas.isEmpty()) {
            for ((indice, lp) in ventanas) {
                val v = VistaBarra(s, indice)
                v.ajustes = ajustes
                try {
                    wm?.addView(v, lp)
                    vistas += v
                } catch (_: Exception) {
                }
            }
        } else {
            vistas.zip(ventanas).forEach { (v, par) ->
                v.ajustes = ajustes
                v.invalidate()
                try {
                    wm?.updateViewLayout(v, par.second)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun parametros(ancho: Int, alto: Int, x: Int, gravedad: Int) = WindowManager.LayoutParams(
        ancho, alto,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = gravedad
        this.x = x
        y = 0
        title = "Barra de Catapult"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Sin esto Android la colocaría por encima de la barra del sistema en vez de taparla.
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun quitar() {
        val todas = vistas.toList()
        vistas.clear()
        for (v in todas) {
            try {
                wm?.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
    }

    // ------------------------------------------------------------------ acciones

    private fun ejecutar(accion: AccionBarra, larga: Boolean) {
        if (accion == AccionBarra.ATRAS && !larga && tecladoDelante && destinoGiro != 0f) {
            // Atrás cierra el teclado: la flecha vuelve ya, sin esperar a que desaparezca su ventana.
            ignorarTecladoHasta = SystemClock.uptimeMillis() + 500
            girarAtras(0f)
        }
        when {
            larga && accion == AccionBarra.INICIO -> ModuloGesto.instancia?.abrirBuscador(desdeGesto = true)
            larga && accion == AccionBarra.RECIENTES && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ->
                s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            accion == AccionBarra.BUSCADOR -> ModuloGesto.instancia?.abrirBuscador(desdeGesto = true)
            else -> accion.global?.let { s.performGlobalAction(it) }
        }
    }

    // ------------------------------------------------------------------ medidas

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), s.resources.displayMetrics).toInt()

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun altoBarraSistema(): Int {
        val horizontal = s.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return altoDimen(if (horizontal) "navigation_bar_height_landscape" else "navigation_bar_height")
    }

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun altoDimen(nombre: String): Int {
        val id = s.resources.getIdentifier(nombre, "dimen", "android")
        return if (id > 0) s.resources.getDimensionPixelSize(id) else 0
    }

    private fun tamanoPantalla(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm!!.maximumWindowMetrics.bounds
            b.width() to b.height()
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm!!.defaultDisplay.getRealMetrics(m)
            m.widthPixels to m.heightPixels
        }
    }

    // ------------------------------------------------------------------ vista

    @SuppressLint("ViewConstructor")
    private inner class VistaBarra(c: Context, val indice: Int?) : View(c) {
        var ajustes: AjustesBarra = AjustesBarra()
        private var pulsado = -1
        private var larga = false
        private val pulsacionLarga = Runnable {
            val i = pulsado
            if (i < 0) return@Runnable
            val accion = ajustes.botones.getOrNull(i)?.accion ?: return@Runnable
            if (accion != AccionBarra.INICIO && accion != AccionBarra.RECIENTES) return@Runnable
            larga = true
            if (ajustes.vibrar) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            ejecutar(accion, larga = true)
            pulsado = -1
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            if (indice == null) {
                Pictogramas.dibujarBarra(canvas, width.toFloat(), height.toFloat(), ajustes, pulsado, giroAtras)
            } else {
                Pictogramas.dibujarBoton(canvas, RectF(0f, 0f, width.toFloat(), height.toFloat()), ajustes, indice, pulsado == indice, giroAtras)
            }
        }

        /** Botón bajo el dedo, o -1. Una ventana suelta solo tiene el suyo. */
        private fun indice(x: Float, y: Float): Int {
            if (indice != null) return if (x >= 0 && x < width && y >= 0 && y < height) indice else -1
            return Pictogramas.huecos(width.toFloat(), height.toFloat(), ajustes).indexOfFirst { x >= it.left && x < it.right }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val i = indice(ev.x, ev.y)
                    if (i < 0 || ajustes.botones[i].accion == AccionBarra.VACIO) return false
                    pulsado = i
                    larga = false
                    if (ajustes.vibrar) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    principal.postDelayed(pulsacionLarga, 500)
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> if (pulsado >= 0 && indice(ev.x, ev.y) != pulsado) {
                    principal.removeCallbacks(pulsacionLarga)
                    pulsado = -1
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    principal.removeCallbacks(pulsacionLarga)
                    val i = pulsado
                    pulsado = -1
                    invalidate()
                    if (i >= 0 && !larga) ajustes.botones.getOrNull(i)?.let { ejecutar(it.accion, larga = false) }
                }
                MotionEvent.ACTION_CANCEL -> {
                    principal.removeCallbacks(pulsacionLarga)
                    pulsado = -1
                    invalidate()
                }
            }
            return true
        }
    }

    companion object {
        @Volatile
        var instancia: ModuloBarra? = null
            private set
    }
}
