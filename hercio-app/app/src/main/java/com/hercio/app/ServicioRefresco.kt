package com.hercio.app

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Servicio de accesibilidad.
 *
 * 1. Sabe qué app está delante (solo el nombre del paquete, no lee la pantalla).
 * 2. Pide al sistema la tasa de refresco de esa app con una ventana invisible de 1×1 píxel
 *    (superposición de accesibilidad) que lleva `preferredDisplayModeId`. Android hace caso a la
 *    ventana de más arriba que pide un modo de pantalla, y esta está por encima de todas las apps.
 *    El tope sigue siendo el ajuste del sistema: para poder subir a 120 Hz, el móvil tiene que
 *    estar en 120 Hz en *Ajustes › Pantalla*.
 */
class ServicioRefresco : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var vista: View? = null
    private var modoPedido: Int? = null
    private var appActual: String? = null
    private var teclados: Set<String> = emptySet()
    private var enPrimerPlano: Boolean? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instancia = this
        _activo.value = true
        Sistema.marcarDeseado(this, true)
        Sistema.quitarAvisoParado(this)
        teclados = try {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
        reaplicar()
    }

    override fun onAccessibilityEvent(evento: AccessibilityEvent?) {
        if (evento?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val paquete = evento.packageName?.toString() ?: return
        if (paquete == appActual || paquete in IGNORAR || paquete in teclados) return
        // Solo cuenta cuando se abre una pantalla completa de una app (una Activity), no los
        // diálogos, menús o avisos flotantes.
        val clase = evento.className?.toString() ?: return
        val esPantalla = try {
            packageManager.getActivityInfo(ComponentName(paquete, clase), 0)
            true
        } catch (_: Exception) {
            false
        }
        if (!esPantalla) return
        appActual = paquete
        _app.value = paquete
        reaplicar()
    }

    /** Vuelve a calcular la tasa de la app abierta (tras cambiar una regla, por ejemplo). */
    fun reaplicar() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { reaplicar() }
            return
        }
        mantenerActivo(Ajustes.mantenerActivo(this))
        val hz = prueba ?: Ajustes.tasaPara(this, appActual)
        pedir(if (hz == Ajustes.SISTEMA) null else hz)
    }

    /** Prueba desde la app: fuerza una tasa mientras se está en la pantalla de Hercio. */
    fun probar(hz: Int?) {
        prueba = hz
        reaplicar()
    }

    private fun pedir(hz: Int?) {
        val wm = getSystemService(WindowManager::class.java) ?: return
        val modo = hz?.let { Pantalla.modoPara(this, it) }
        if (modo == null) {
            vista?.let { v -> runCatching { wm.removeViewImmediate(v) } }
            vista = null
            modoPedido = null
            return
        }
        if (modo == modoPedido && vista != null) return
        try {
            val actual = vista
            if (actual == null) {
                val parametros = WindowManager.LayoutParams(
                    1,
                    1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    title = "Hercio"
                    preferredDisplayModeId = modo
                }
                val nueva = View(this)
                wm.addView(nueva, parametros)
                vista = nueva
            } else {
                val parametros = actual.layoutParams as WindowManager.LayoutParams
                parametros.preferredDisplayModeId = modo
                wm.updateViewLayout(actual, parametros)
            }
            modoPedido = modo
        } catch (_: Exception) {
            vista = null
            modoPedido = null
        }
    }

    private fun mantenerActivo(activar: Boolean) {
        if (enPrimerPlano == activar) return
        try {
            if (activar) {
                ServiceCompat.startForeground(
                    this,
                    Sistema.ID_SERVICIO,
                    Sistema.notificacionServicio(this),
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    } else {
                        0
                    },
                )
            } else {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            enPrimerPlano = activar
        } catch (_: Exception) {
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        // Si lo ha desactivado el usuario en Ajustes, no hay que reactivarlo solo.
        if (!Sistema.accesibilidadActivada(this)) Sistema.marcarDeseado(this, false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        pedir(null)
        if (instancia === this) instancia = null
        _activo.value = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        /** Paquetes que no cuentan como «app abierta» (barra de estado, pantalla de bloqueo…). */
        private val IGNORAR = setOf("com.android.systemui", "android", "com.miui.securitycenter.remote")

        @Volatile
        var instancia: ServicioRefresco? = null
            private set

        @Volatile
        private var prueba: Int? = null

        private val _activo = MutableStateFlow(false)
        val activo: StateFlow<Boolean> = _activo

        private val _app = MutableStateFlow<String?>(null)

        /** Última app detectada, para mostrarla en la pantalla principal. */
        val app: StateFlow<String?> = _app
    }
}
