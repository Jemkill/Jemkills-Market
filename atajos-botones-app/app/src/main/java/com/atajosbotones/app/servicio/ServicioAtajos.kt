package com.atajosbotones.app.servicio

import android.accessibilityservice.AccessibilityService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Disparador
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.Tecla
import com.atajosbotones.app.logica.Detector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Servicio de accesibilidad que recibe los botones de volumen antes que el sistema
 * (flagRequestFilterKeyEvents). Solo funciona con la pantalla encendida: con la pantalla
 * apagada Android no entrega las teclas a los servicios de accesibilidad.
 */
class ServicioAtajos : AccessibilityService() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private lateinit var detector: Detector

    private var porDisparador: Map<Disparador, Mapeo> = emptyMap()
    private var pausado = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        audio = getSystemService(AudioManager::class.java)
        detector = Detector(handler, ::disparar, ::reproducir)
        instancia = this

        alcance.launch {
            combine(app.repo.mapeos, app.preferencias.ajustes) { mapeos, ajustes -> mapeos to ajustes }
                .collect { (mapeos, ajustes) ->
                    porDisparador = mapeos
                        .filter { it.activo && it.disparador != null && it.pasos.isNotEmpty() }
                        .associateBy { it.disparador!! }
                    pausado = ajustes.pausado
                    detector.ventanaMs = ajustes.ventanaMs.toLong()
                    detector.largaMs = ajustes.largaMs.toLong()
                    if (detector.disparadores != porDisparador.keys) detector.disparadores = porDisparador.keys
                }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!::detector.isInitialized) return false
        val tecla = Tecla.deKeyCode(event.keyCode) ?: return false
        if (pausado || enLlamada()) {
            if (event.action == KeyEvent.ACTION_DOWN) detector.reiniciar()
            return false
        }
        if (tecla !in detector.teclasImplicadas) return false
        return detector.alEvento(tecla, event)
    }

    /** En llamadas, o mientras suena el teléfono, los botones hacen lo de siempre. */
    private fun enLlamada(): Boolean {
        val modo = audio.mode
        return modo == AudioManager.MODE_RINGTONE ||
            modo == AudioManager.MODE_IN_CALL ||
            modo == AudioManager.MODE_IN_COMMUNICATION ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && modo == AudioManager.MODE_CALL_SCREENING)
    }

    private fun disparar(d: Disparador) {
        val mapeo = porDisparador[d] ?: return
        _ultimo.value = "${d.descripcion} → ${mapeo.nombre}"
        app.ejecutor.lanzar(mapeo)
    }

    /** Devuelve una pulsación retenida como si fuera el botón normal. */
    private fun reproducir(t: Tecla) {
        audio.adjustSuggestedStreamVolume(
            if (t == Tecla.ARRIBA) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.USE_DEFAULT_STREAM_TYPE,
            AudioManager.FLAG_SHOW_UI,
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instancia === this) instancia = null
        if (::detector.isInitialized) detector.reiniciar()
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instancia: ServicioAtajos? = null
            private set

        private val _ultimo = MutableStateFlow<String?>(null)

        /** Último atajo reconocido, para mostrarlo en la app como comprobación. */
        val ultimoDisparo: StateFlow<String?> = _ultimo
    }
}
