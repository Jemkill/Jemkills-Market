package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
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
        if (!Ajustes.b(s, Ajustes.PANELES_EN_APPS)) return false
        if (s.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return false
        // Con la pantalla apagada o el móvil bloqueado, fuera: en el bloqueo manda el panel de HyperOS.
        if (s.getSystemService(android.os.PowerManager::class.java)?.isInteractive == false) return false
        if (s.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return false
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

    fun quitar() {
        val v = vista ?: return
        vista = null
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
    private class Toque(s: ServicioAtajos) : View(s) {
        private val umbral = ViewConfiguration.get(s).scaledTouchSlop
        private var y0 = 0f
        private var x0 = 0f
        private var enInicio: Deslizable? = null
        private var fuera = false
        private var vt: VelocityTracker? = null

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val copia = MotionEvent.obtain(ev).apply { setLocation(ev.rawX, ev.rawY) }
            vt?.addMovement(copia)
            copia.recycle()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    y0 = ev.rawY
                    x0 = ev.rawX
                    enInicio = null
                    fuera = false
                    vt?.recycle()
                    vt = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.rawY - y0
                    if (enInicio == null && !fuera && dy > umbral && dy > kotlin.math.abs(ev.rawX - x0)) {
                        empezar()
                        y0 += umbral
                    }
                    enInicio?.mover(ev.rawY - y0)
                    if (fuera) PanelesActivity.seguir(ev.rawY - y0)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vt?.computeCurrentVelocity(1000)
                    val cancelado = ev.actionMasked == MotionEvent.ACTION_CANCEL
                    val v = if (cancelado) 0f else vt?.yVelocity ?: 0f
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
            val act = inicio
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
