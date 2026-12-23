package com.atajosbotones.app.lanzadera

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.atajosbotones.app.datos.TipoGesto
import com.atajosbotones.app.servicio.ServicioAtajos

/**
 * Una franja invisible encima de la barra de estado: deslizar hacia abajo desde el borde de arriba baja las
 * notificaciones (mitad izquierda) o el centro de control (mitad derecha) de Catapult.
 *
 * - Con «Paneles de Catapult en todas las apps» (y Catapult como pantalla de inicio) está **en cualquier app**,
 *   en vertical y con el móvil desbloqueado; los paneles salen en [PanelesActivity]. Mientras está puesta, el
 *   panel de HyperOS se bloquea también fuera de la pantalla de inicio ([Bloqueo.ponerGlobal]).
 * - Si no, solo con el cajón de apps abierto del todo (ahí el sistema se queda los toques de la barra de
 *   estado aunque su panel esté bloqueado).
 *
 * Es una ventana de accesibilidad (la del servicio de Catapult), la única que puede ir por encima de la barra.
 * Sin la accesibilidad activa no hay franja.
 *
 * Solo se queda el deslizamiento hacia abajo: un toque o una pulsación larga se **reenvían** a lo que hay debajo
 * (la isla de HyperOS, la barra de estado de la app…) volviendo la franja «atravesable» un momento y
 * repitiendo el gesto con la accesibilidad, como hace el Buscador (`buscador/ModuloGesto.kt`).
 */
object FranjaSuperior {

    private var vista: View? = null
    private var servicio: ServicioAtajos? = null

    /** La pantalla de inicio, mientras está delante; [cajon]: con el cajón abierto del todo. */
    private var inicio: InicioActivity? = null
    private var cajon = false

    /** La pantalla de inicio avisa al ponerse delante o quitarse y con cada movimiento del cajón. */
    fun alInicio(act: InicioActivity?, cajonAbierto: Boolean) {
        val nuevo = act != null && cajonAbierto
        if (inicio === act && cajon == nuevo) return
        inicio = act
        cajon = nuevo
        actualizar()
    }

    /** ¿Va la franja en todas las apps ahora mismo? */
    private fun global(s: ServicioAtajos): Boolean {
        if (s.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return false
        if (s.getSystemService(android.os.PowerManager::class.java)?.isInteractive == false) return false
        // Bloqueado: solo con la pantalla de bloqueo de Catapult delante (en la de HyperOS manda su panel).
        if (s.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) {
            return com.atajosbotones.app.profundidad.BloqueoProfundidadActivity.aLaVista && esInicio(s)
        }
        if (!Ajustes.b(s, Ajustes.PANELES_EN_APPS)) return false
        return esInicio(s)
    }

    private var esInicioCache = false
    private var esInicioHora = 0L

    /** ¿Es Catapult la pantalla de inicio? Se mira como mucho cada 30 s. */
    private fun esInicio(s: ServicioAtajos): Boolean {
        val ahora = android.os.SystemClock.elapsedRealtime()
        if (esInicioHora != 0L && ahora - esInicioHora < 30_000) return esInicioCache
        esInicioHora = ahora
        esInicioCache = try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            s.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == s.packageName
        } catch (_: Exception) {
            false
        }
        return esInicioCache
    }

    /** Pone o quita la franja según toque. La llaman el servicio (pantalla, giro) y la pantalla de inicio. */
    fun actualizar() {
        val s = ServicioAtajos.instancia
        if (s == null) {
            quitar()
            return
        }
        val enTodas = global(s)
        Bloqueo.ponerGlobal(s, enTodas)
        if (enTodas || cajon) mostrar(s) else quitar()
    }

    private fun mostrar(s: ServicioAtajos) {
        if (vista != null && servicio === s) return
        quitar()
        val wm = s.getSystemService(WindowManager::class.java) ?: return
        val v = Toque(s)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            altoBarra(s),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        try {
            wm.addView(v, lp)
            vista = v
            params = lp
            servicio = s
        } catch (_: Exception) {
        }
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun altoBarra(s: ServicioAtajos): Int {
        val id = s.resources.getIdentifier("status_bar_height", "dimen", "android")
        val alto = if (id != 0) s.resources.getDimensionPixelSize(id) else 0
        return alto.coerceAtLeast(s.dp(24))
    }

    private var params: WindowManager.LayoutParams? = null
    private val principal = Handler(Looper.getMainLooper())

    /** Deja pasar los toques un momento mientras se repite el gesto debajo. */
    private fun atravesable(si: Boolean) {
        val v = vista ?: return
        val lp = params ?: return
        lp.flags = if (si) lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        else lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        try {
            servicio?.getSystemService(WindowManager::class.java)?.updateViewLayout(v, lp)
        } catch (_: Exception) {
        }
    }

    /** Repite debajo de la franja un toque (o pulsación larga) en (x, y) que no era para abrir los paneles. */
    private fun reenviar(s: ServicioAtajos, x: Float, y: Float, duracion: Long) {
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x, y)
        }
        val dur = duracion.coerceIn(1L, 1500L)
        val gesto = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, dur))
            .build()
        atravesable(true)
        val terminar = Runnable { atravesable(false) }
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

    fun quitar() {
        val v = vista ?: return
        vista = null
        params = null
        try {
            servicio?.getSystemService(WindowManager::class.java)?.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        servicio = null
    }

    /** Para cuando se apaga la accesibilidad: sin franja, el panel de HyperOS no puede quedarse bloqueado. */
    fun alPararServicio(s: ServicioAtajos) {
        quitar()
        Bloqueo.ponerGlobal(s, false)
    }

    /**
     * El arrastre: en la pantalla de inicio baja su propio panel (como si se deslizara en ella); en otra app
     * abre [PanelesActivity] y le va pasando el movimiento del dedo.
     */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class Toque(private val s: ServicioAtajos) : View(s) {
        private var t0 = 0L
        private var movido = false
        private val umbral = ViewConfiguration.get(s).scaledTouchSlop
        private var y0 = 0f
        private var x0 = 0f
        private var enInicio: Deslizable? = null
        private var fuera = false
        private var vt: VelocityTracker? = null

        // Bajar dos o tres dedos: activan atajos. La franja recibe todos los dedos si el primero cae en ella.
        private var dedos = 1
        private var dedosHecho = false

        /** Si algún atajo usa más dedos de los que hay, se espera un instante a que lleguen antes de abrir un panel. */
        private fun faltanDedos(ev: MotionEvent) = ev.eventTime - ev.downTime < 80 &&
            TipoGesto.entries.any { it.dedos > dedos && s.tieneGesto(it) }

        /** Devuelve `true` si el movimiento es de un gesto de varios dedos (y no de los paneles). */
        private fun seguirDedos(ev: MotionEvent, dy: Float): Boolean {
            if (dedosHecho) return true
            if (enInicio != null || fuera) return false
            val g = TipoGesto.entries.firstOrNull { it.dedos == dedos && s.tieneGesto(it) } ?: return false
            // Con dos dedos, si también hay atajo de tres, se da tiempo a que llegue el tercero.
            val esperar = dedos == 2 && s.tieneGesto(TipoGesto.TRES_DEDOS) && ev.eventTime - ev.downTime < 150
            if (dy > s.dp(60) && !esperar) {
                dedosHecho = true
                android.util.Log.i("Gestos", "bajar $dedos dedos")
                s.gesto(g)
            }
            return true
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val copia = MotionEvent.obtain(ev).apply { setLocation(ev.rawX, ev.rawY) }
            vt?.addMovement(copia)
            copia.recycle()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    y0 = ev.rawY
                    x0 = ev.rawX
                    t0 = SystemClock.uptimeMillis()
                    movido = false
                    dedos = 1
                    dedosHecho = false
                    enInicio = null
                    fuera = false
                    vt?.recycle()
                    vt = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    dedos = maxOf(dedos, ev.pointerCount)
                    movido = true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.rawY - y0
                    if (kotlin.math.abs(dy) > umbral || kotlin.math.abs(ev.rawX - x0) > umbral) movido = true
                    if (seguirDedos(ev, dy)) return true
                    if (enInicio == null && !fuera && !faltanDedos(ev) && dy > umbral && dy > kotlin.math.abs(ev.rawX - x0)) {
                        empezar()
                        y0 += umbral
                    }
                    enInicio?.mover(ev.rawY - y0)
                    if (fuera) PanelesActivity.seguir(ev.rawY - y0)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vt?.computeCurrentVelocity(1000)
                    val cancelado = ev.actionMasked == MotionEvent.ACTION_CANCEL
                    // Un toque quieto (sin deslizar): para lo de debajo, por ejemplo la isla de HyperOS.
                    if (!cancelado && !movido && enInicio == null && !fuera) {
                        reenviar(s, x0, y0, SystemClock.uptimeMillis() - t0)
                    }
                    val v = if (cancelado) 0f else vt?.yVelocity ?: 0f
                    // Un deslizamiento de un dedo tan rápido que ha acabado mientras se esperaba a los demás.
                    val dy = ev.rawY - y0
                    if (!cancelado && dedos == 1 && enInicio == null && !fuera && dy > umbral && dy > kotlin.math.abs(ev.rawX - x0)) empezar()
                    enInicio?.soltar(v)
                    // Si el sistema corta el gesto al abrirse la ventana de los paneles, se abre del todo.
                    if (fuera) PanelesActivity.soltar(if (cancelado) 10_000f else v)
                    enInicio = null
                    fuera = false
                    vt?.recycle()
                    vt = null
                }
            }
            return true
        }

        private fun empezar() {
            // Bloqueado, la pantalla de inicio está detrás del bloqueo: su panel no se vería, van los de encima.
            val act = inicio?.takeUnless { TrasDesbloquear.bloqueado(context) }
            if (act != null) {
                enInicio = act.abrirPanelDesdeArriba(x0)
                return
            }
            if (PanelesActivity.abierta) return
            fuera = true
            PanelesActivity.abrir(context, izquierda = x0 < resources.displayMetrics.widthPixels / 2f, conDedo = true)
        }
    }
}
