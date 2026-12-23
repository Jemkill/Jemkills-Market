package com.atajosbotones.app.lanzadera

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.atajosbotones.app.servicio.ServicioAtajos
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Navegación por gestos hecha por Catapult, porque HyperOS no deja usar la suya con otra pantalla de inicio (con
 * `force_fsg_nav_bar = 1` quita los botones, pero ni inicio, ni recientes ni atrás responden; probado en el Redmi
 * 17 5G con HyperOS 4 el 2026-12-21).
 *
 * Tres franjas invisibles de la accesibilidad de Catapult:
 * - **abajo**, justo encima de la barra de botones (o en el borde si no hay barra): deslizar hacia arriba va a la
 *   pantalla de inicio; deslizar y frenar (sin soltar) abre las apps recientes. En la pantalla de inicio de
 *   Catapult, deslizar hacia arriba se le pasa a ella (abre el cajón; si ya está abierto, se cierra), y mantener
 *   sigue abriendo recientes.
 *   Mantener el dedo quieto en ella abre «Rodear para buscar» ([RodearActivity]), como en los Pixel.
 *   Deslizar de lado pasa de una app reciente a otra ([SaltoApps], con Shizuku).
 * - **izquierda y derecha**, en la parte central de los bordes: deslizar hacia dentro es «atrás».
 *
 * Lo que no es un gesto (un toque, desplazar una lista junto al borde) se **repite debajo** con la accesibilidad,
 * igual que hace [FranjaSuperior], para no quitar esa zona a las apps.
 * Solo con el ajuste [Ajustes.GESTOS_NAVEGACION], en vertical, con la pantalla encendida y el móvil desbloqueado.
 */
object GestosNavegacion {

    private var servicio: ServicioAtajos? = null
    private val vistas = mutableListOf<Pair<View, WindowManager.LayoutParams>>()
    private val principal = Handler(Looper.getMainLooper())

    /** La pantalla de inicio de Catapult avisa al ponerse delante o quitarse. */
    var enInicio: InicioActivity? = null

    /** ¿Ocultar los botones del sistema? Solo con los gestos de Catapult puestos. */
    private fun ocultarBotones(s: ServicioAtajos) =
        Ajustes.b(s, Ajustes.GESTOS_NAVEGACION) && Ajustes.b(s, Ajustes.OCULTAR_BOTONES)

    /**
     * Oculta o vuelve a poner los botones del sistema con el ajuste oculto de HyperOS `force_fsg_nav_bar` (necesita
     * `WRITE_SECURE_SETTINGS`). Con 1, HyperOS quita la barra pero sus gestos no funcionan con otro launcher: los
     * hacen las franjas de Catapult. Por eso, si el servicio se para, los botones vuelven ([alPararServicio]).
     */
    fun ponerBotones(c: android.content.Context, ocultar: Boolean): Boolean {
        val valor = if (ocultar) 1 else 0
        return try {
            if (Settings.Global.getInt(c.contentResolver, "force_fsg_nav_bar", 0) != valor) {
                Settings.Global.putInt(c.contentResolver, "force_fsg_nav_bar", valor)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun toca(s: ServicioAtajos): Boolean {
        if (!Ajustes.b(s, Ajustes.GESTOS_NAVEGACION)) return false
        // Sin botones, también en horizontal: si no, en un juego o un vídeo no habría forma de salir.
        if (!ocultarBotones(s) && s.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return false
        if (s.getSystemService(android.os.PowerManager::class.java)?.isInteractive == false) return false
        if (s.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return false
        return true
    }

    /** Pone o quita las franjas. La llaman el servicio (encender, bloquear, girar) y los ajustes. */
    fun actualizar() {
        val s = ServicioAtajos.instancia
        if (s == null) {
            quitar()
            return
        }
        vigilarModo(s)
        if (!toca(s)) {
            // Con «Ocultar los botones», aquí solo se llega con la pantalla apagada o el móvil bloqueado: siguen
            // ocultos (se desbloquea con la cara, la huella o deslizando). Desbloqueado manda la regla de seguridad
            // de abajo: sin las tres franjas puestas, siempre con botones.
            quitar()
            ponerBotones(s, ocultarBotones(s))
            // Al desbloquear, el sistema puede tardar un poco en dejar de decir «bloqueado»: se vuelve a mirar.
            if (Ajustes.b(s, Ajustes.GESTOS_NAVEGACION)) reintentar()
            return
        }
        reintentos = 0
        // Se vuelven a colocar si cambia el giro o aparece o desaparece la barra de botones.
        val clave = "${s.resources.configuration.orientation}/${altoBarraBotones(s)}/${Ajustes.b(s, Ajustes.NUDILLO)}"
        if (!(servicio === s && vistas.isNotEmpty() && clave == colocadas)) {
            if (vistas.isEmpty() && colocadas.isNotEmpty()) android.util.Log.w("Catapult", "gestos: no estaban puestas, se vuelven a poner")
            quitar()
            mostrar(s)
            colocadas = clave
        }
        // Los botones solo se quitan si las franjas están de verdad puestas.
        ponerBotones(s, ocultarBotones(s) && vistas.size == 3)
    }

    private var reintentos = 0
    private val otraVez = Runnable { actualizar() }

    /** Vuelve a mirar dentro de un momento (hasta 6 veces seguidas, cada 700 ms) si las franjas no se pudieron poner. */
    private fun reintentar() {
        if (reintentos >= 6) {
            reintentos = 0
            return
        }
        reintentos++
        principal.removeCallbacks(otraVez)
        principal.postDelayed(otraVez, 700)
    }

    private var colocadas = ""
    private var observador: android.database.ContentObserver? = null

    /** Al ocultar o poner los botones cambia `navigation_mode`: la franja de abajo baja al borde o sube. */
    private fun vigilarModo(s: ServicioAtajos) {
        if (observador != null) return
        val o = object : android.database.ContentObserver(principal) {
            override fun onChange(selfChange: Boolean) {
                principal.postDelayed({ actualizar() }, 300)
            }
        }
        try {
            s.contentResolver.registerContentObserver(Settings.Secure.getUriFor("navigation_mode"), false, o)
            observador = o
        } catch (_: Exception) {
        }
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun altoBarraBotones(s: ServicioAtajos): Int {
        // Con gestos del sistema (modo 2) no hay barra de botones: la franja va pegada al borde.
        val modo = try {
            Settings.Secure.getInt(s.contentResolver, "navigation_mode", 0)
        } catch (_: Exception) {
            0
        }
        if (modo == 2) return 0
        val id = s.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id != 0) s.resources.getDimensionPixelSize(id) else 0
    }

    private fun mostrar(s: ServicioAtajos) {
        val wm = s.getSystemService(WindowManager::class.java) ?: return
        val dm = s.resources.displayMetrics
        val alto = dm.heightPixels
        fun lp(ancho: Int, altoV: Int, gravedad: Int, y: Int) = WindowManager.LayoutParams(
            ancho,
            altoV,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = gravedad
            this.y = y
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val lateralAlto = (alto * 0.5f).toInt()
        val lateralY = (alto * 0.08f).toInt() // un poco por debajo del centro, donde llega el pulgar
        val piezas = listOf(
            Franja(s, Franja.ABAJO) to lp(WindowManager.LayoutParams.MATCH_PARENT, s.dp(18), Gravity.BOTTOM or Gravity.START, altoBarraBotones(s)).apply {
                // Con el gesto del nudillo, se entera también de los toques de fuera (sin quitárselos a nadie).
                if (Ajustes.b(s, Ajustes.NUDILLO)) flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            },
            Franja(s, Franja.IZQUIERDA) to lp(s.dp(14), lateralAlto, Gravity.START or Gravity.CENTER_VERTICAL, lateralY),
            Franja(s, Franja.DERECHA) to lp(s.dp(14), lateralAlto, Gravity.END or Gravity.CENTER_VERTICAL, lateralY),
        )
        for ((v, p) in piezas) {
            try {
                wm.addView(v, p)
                vistas += v to p
            } catch (_: Exception) {
            }
        }
        servicio = s
        principal.removeCallbacks(revisar)
        principal.postDelayed(revisar, CADA_MS)
    }

    // ── Revisión periódica ──────────────────────────────────────────────────────────────────────────────────────
    // Cada 3 s (solo mientras hay franjas, es decir, con la pantalla encendida y desbloqueada) se comprueba que
    // siguen en pantalla, que responden a los toques y que el servicio es el mismo; si algo falla, se rehacen.

    private const val CADA_MS = 3000L
    private val revisar = Runnable { revision() }

    /** Hasta cuándo es normal que las franjas dejen pasar los toques (mientras se repite un gesto debajo). */
    @Volatile
    private var repitiendoHasta = 0L

    private fun revision() {
        val s = servicio
        if (s == null || s !== ServicioAtajos.instancia) {
            rehacer()
            return
        }
        val ahora = SystemClock.uptimeMillis()
        var mal = vistas.size != 3
        var atascadas = false
        for ((v, lp) in vistas) {
            if (!v.isAttachedToWindow || v.windowVisibility != View.VISIBLE) mal = true
            if (lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0 && ahora > repitiendoHasta) atascadas = true
        }
        if (mal) {
            android.util.Log.w("GestosNavegacion", "franjas perdidas: se vuelven a poner")
            rehacer()
            return
        }
        if (atascadas) {
            android.util.Log.w("GestosNavegacion", "franjas sin responder: se arreglan")
            atravesables(false)
        }
        // Que los botones estén como deben (por si otra cosa ha cambiado el ajuste).
        ponerBotones(s, ocultarBotones(s) && vistas.size == 3)
        principal.removeCallbacks(revisar)
        if (vistas.isNotEmpty()) principal.postDelayed(revisar, CADA_MS)
    }

    /**
     * La combinación de emergencia (▼▼▼▲▲▲ con los botones de volumen): si los botones están ocultos, los devuelve y
     * apaga «Ocultar los botones» (si no, se volverían a esconder); repetida, los oculta otra vez. Devuelve el aviso.
     */
    fun alternarBotones(s: ServicioAtajos): String {
        val ocultos = Settings.Global.getInt(s.contentResolver, "force_fsg_nav_bar", 0) == 1
        if (ocultos || ocultarBotones(s)) {
            Ajustes.poner(s, Ajustes.OCULTAR_BOTONES, false)
            val hecho = ponerBotones(s, false)
            rehacer()
            return if (hecho) "Botones de navegación activados" else "Falta el permiso de ajustes seguros"
        }
        if (!Ajustes.b(s, Ajustes.GESTOS_NAVEGACION)) return "Los botones de navegación ya están activados"
        Ajustes.poner(s, Ajustes.OCULTAR_BOTONES, true)
        rehacer()
        return "Botones de navegación ocultos"
    }

    private fun rehacer() {
        quitar()
        colocadas = ""
        actualizar()
    }

    /**
     * Para cuando el servicio no está (Android ha cerrado Catapult): lo llaman el Vigilante y el arranque de la app.
     * Si los botones están ocultos y no hay servicio, no hay franjas: se vuelven a poner los botones.
     */
    fun revisarSinServicio(c: android.content.Context) {
        if (ServicioAtajos.instancia != null) return
        try {
            if (Settings.Global.getInt(c.contentResolver, "force_fsg_nav_bar", 0) == 1) {
                android.util.Log.w("GestosNavegacion", "botones ocultos sin servicio: se vuelven a poner")
                ponerBotones(c, false)
            }
        } catch (_: Exception) {
        }
    }

    fun quitar() {
        principal.removeCallbacks(revisar)
        val wm = servicio?.getSystemService(WindowManager::class.java)
        for ((v, _) in vistas) try {
            wm?.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        vistas.clear()
        servicio = null
    }

    /** Sin el servicio no hay gestos de Catapult: vuelven los botones para no dejar el móvil sin navegación. */
    fun alPararServicio() {
        val s = servicio ?: ServicioAtajos.instancia
        quitar()
        if (s != null) {
            ponerBotones(s, false)
            observador?.let { try { s.contentResolver.unregisterContentObserver(it) } catch (_: Exception) {} }
        }
        observador = null
        colocadas = ""
    }

    /** Deja pasar los toques un momento mientras se repite el gesto debajo de las franjas. */
    private fun atravesables(si: Boolean) {
        val wm = servicio?.getSystemService(WindowManager::class.java) ?: return
        for ((v, lp) in vistas) {
            lp.flags = if (si) lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            else lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            try {
                wm.updateViewLayout(v, lp)
            } catch (_: Exception) {
            }
        }
    }

    /** Repite debajo lo que el dedo hizo en la franja (un toque o un desplazamiento que no era un gesto). */
    private fun repetir(s: ServicioAtajos, puntos: List<Pair<Float, Float>>, duracion: Long) {
        if (puntos.isEmpty()) return
        val path = Path().apply {
            moveTo(puntos[0].first, puntos[0].second)
            if (puntos.size == 1) lineTo(puntos[0].first, puntos[0].second)
            for (i in 1 until puntos.size) lineTo(puntos[i].first, puntos[i].second)
        }
        val gesto = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duracion.coerceIn(1L, 2000L)))
            .build()
        repitiendoHasta = SystemClock.uptimeMillis() + duracion.coerceIn(1L, 2000L) + 900
        atravesables(true)
        val terminar = Runnable { atravesables(false) }
        principal.postDelayed(terminar, duracion.coerceIn(1L, 2000L) + 800)
        val fin = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { principal.postDelayed(terminar, 40) }
            override fun onCancelled(g: GestureDescription?) { principal.postDelayed(terminar, 40) }
        }
        principal.postDelayed({
            val ok = try {
                s.dispatchGesture(gesto, fin, principal)
            } catch (_: Exception) {
                false
            }
            if (!ok) terminar.run()
        }, 50)
    }

    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class Franja(private val s: ServicioAtajos, private val lado: Int) : View(s) {
        companion object {
            const val ABAJO = 0
            const val IZQUIERDA = 1
            const val DERECHA = 2

            /** Con el dedo parado (temblor aparte) durante este tiempo, recientes. */
            private const val PAUSA_MS = 150L

            /** Con el dedo quieto en la barra durante este tiempo, «Rodear para buscar». */
            private const val RODEAR_MS = 450L

            /** Si venía deprisa y ha frenado de golpe, se nota antes. */
            private const val FRENAZO_MS = 100L
        }

        private val puntos = mutableListOf<Pair<Float, Float>>()
        private var t0 = 0L
        private var x0 = 0f
        private var y0 = 0f
        private var hecho = false // ya se ha lanzado una acción (recientes): el resto del gesto se ignora
        private val umbralGesto = s.dp(40)
        private val umbralSalto = s.dp(56)
        private var ultimoY = 0f

        // Recientes: deslizar hacia arriba y pararse sin soltar. Se mira cuánto ha avanzado el dedo en los últimos 100-150 ms: un
        // temblor no cuenta, pero la frenada con la que acaba cualquier deslizamiento tampoco (con 50 ms sí contaba, y
        // siempre salían las recientes). Soltar es siempre volver al inicio.
        private class Punto(val t: Long, val x: Float, val y: Float)
        private val ventana = ArrayDeque<Punto>()
        private var ultimoEvento = 0L
        private var esperado = false
        private val alturaRecientes = s.dp(72)
        private val temblor = s.dp(10)
        private var pico = 0f // la mayor velocidad del gesto, en px por milisegundo
        private val deprisa = s.dp(450) / 1000f

        private fun pausa() = if (pico >= deprisa) FRENAZO_MS else PAUSA_MS

        private fun apuntar(t: Long, x: Float, y: Float) {
            ventana.addLast(Punto(t, x, y))
            val antes = ventana.lastOrNull { it.t <= t - 30 } ?: return
            pico = maxOf(pico, hypot(x - antes.x, y - antes.y) / (t - antes.t))
        }

        /** El dedo se ha quedado del todo quieto (entonces ni siquiera llegan movimientos). */
        private val mantener = object : Runnable {
            override fun run() {
                if (hecho || y0 - ultimoY <= alturaRecientes) return
                // Si el móvil iba atascado, puede haber movimientos sin leer: se les da un momento antes de decidir.
                if (!esperado && SystemClock.uptimeMillis() - ultimoEvento > pausa() + 30) {
                    esperado = true
                    postDelayed(this, 40)
                    return
                }
                recientes()
            }
        }

        /** Si el dedo lleva esa pausa sin salir de un círculo pequeño. */
        private fun parado(ahora: Long, x: Float, y: Float): Boolean {
            // Se conserva un punto de antes de la pausa: sin él todavía no se sabe.
            val desde = ahora - pausa()
            while (ventana.size > 1 && ventana[1].t <= desde) ventana.removeFirst()
            return ventana.first().t <= desde && ventana.all { hypot(it.x - x, it.y - y) <= temblor }
        }

        private val rodear = Runnable {
            if (hecho) return@Runnable
            hecho = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            RodearActivity.abrir(s)
        }

        private fun recientes() {
            if (hecho) return
            hecho = true
            removeCallbacks(mantener)
            Log.i("Recientes", "gesto: pausa a los ${SystemClock.uptimeMillis() - t0} ms, altura ${(y0 - ultimoY).toInt()} px")
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            // Las recientes de Catapult (con Shizuku) o, si no, las de HyperOS.
            if (Ajustes.b(s, Ajustes.RECIENTES_CATAPULT) && com.atajosbotones.app.diablo.Consola.listo(s)) {
                RecientesActivity.abrir(s)
            } else {
                s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            }
        }

        private fun alSubir(ev: MotionEvent, x: Float, y: Float) {
            apuntar(ev.eventTime, x, y)
            ultimoY = y
            ultimoEvento = SystemClock.uptimeMillis()
            removeCallbacks(mantener)
            val sube = y0 - y
            if (sube <= umbralGesto || sube <= abs(x - x0)) return
            // Un deslizamiento rápido (volver al inicio) dura menos: si sigue el dedo, se va preparando la lista.
            if (ultimoEvento - t0 > 130 && Ajustes.b(s, Ajustes.RECIENTES_CATAPULT)) RecientesActivity.preparar(s)
            if (sube <= alturaRecientes) return
            if (parado(ev.eventTime, x, y)) return recientes()
            esperado = false
            postDelayed(mantener, pausa())
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val x = ev.rawX
            val y = ev.rawY
            when (ev.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> {
                    if (resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) Nudillo.toque(s)
                    return false
                }
                MotionEvent.ACTION_DOWN -> {
                    puntos.clear()
                    puntos += x to y
                    t0 = SystemClock.uptimeMillis()
                    x0 = x; y0 = y; ultimoY = y
                    hecho = false
                    ventana.clear()
                    pico = 0f
                    if (lado == ABAJO && Ajustes.b(s, Ajustes.RODEAR)) postDelayed(rodear, RODEAR_MS)
                }
                MotionEvent.ACTION_MOVE -> {
                    puntos += x to y
                    if (hypot(x - x0, y - y0) > temblor) removeCallbacks(rodear)
                    if (lado == ABAJO && !hecho) alSubir(ev, x, y)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(mantener)
                    removeCallbacks(rodear)
                    puntos += x to y
                    val cancelado = ev.actionMasked == MotionEvent.ACTION_CANCEL
                    if (!cancelado && !hecho) {
                        if (lado == ABAJO) Log.i("Recientes", "gesto: suelto a los ${ev.eventTime - ev.downTime} ms, altura ${(y0 - y).toInt()} px")
                        soltar(x, y)
                    }
                }
            }
            return true
        }

        private fun soltar(x: Float, y: Float) {
            val dx = x - x0
            val dy = y - y0
            val dur = SystemClock.uptimeMillis() - t0
            when (lado) {
                ABAJO -> if (abs(dx) > umbralSalto && abs(dx) > abs(dy) * 1.5f && Ajustes.b(s, Ajustes.SALTO_APPS) &&
                    com.atajosbotones.app.diablo.Consola.listo(s)
                ) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    SaltoApps.saltar(s, if (dx > 0) 1 else -1, enInicio != null)
                    return
                } else if (-dy > umbralGesto && -dy > abs(dx)) {
                    if (enInicio?.algoEncima() == false) {
                        // En la pantalla de inicio de Catapult, deslizar hacia arriba es suyo (abre el cajón). Con el
                        // cajón u otra cosa abierta encima, en cambio, vuelve al inicio como en cualquier app.
                        repetir(s, puntos.toList(), dur)
                    } else {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                    }
                    return
                }
                IZQUIERDA -> if (dx > umbralGesto && dx > abs(dy)) return atras()
                DERECHA -> if (-dx > umbralGesto && -dx > abs(dy)) return atras()
            }
            // No era un gesto: para la app de debajo.
            repetir(s, puntos.toList(), dur)
        }

        private fun atras() {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }
}
