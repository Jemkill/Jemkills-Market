package com.atajosbotones.app.servicio

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.lanzadera.FranjaSuperior
import com.atajosbotones.app.logica.Avisos
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.logica.RegistroErrores
import com.atajosbotones.app.logica.Vigilante
import com.atajosbotones.app.buscador.ModuloGesto
import kotlinx.coroutines.CoroutineExceptionHandler
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Disparador
import com.atajosbotones.app.datos.DisparadorRutina
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.datos.Tecla
import com.atajosbotones.app.logica.Condiciones
import com.atajosbotones.app.logica.Detector
import com.atajosbotones.app.logica.Evento
import com.atajosbotones.app.logica.MotorRutinas
import com.atajosbotones.app.logica.Movimiento
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Servicio de accesibilidad.
 *
 * 1. Recibe los botones de volumen antes que el sistema (flagRequestFilterKeyEvents). Solo con la
 *    pantalla encendida: con la pantalla apagada Android no entrega las teclas.
 * 2. Con la pantalla encendida, reconoce agitar el móvil y los toques en la trasera (acelerómetro),
 *    solo si algún atajo activo los usa.
 * 3. Vigila lo que necesitan las rutinas y Android no avisa por su cuenta: Wi-Fi, nivel de
 *    batería y qué app está en primer plano (solo el nombre del paquete).
 */
class ServicioAtajos : AccessibilityService() {
    private val alcance = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error -> RegistroErrores.guardar(this, error, fatal = false) },
    )
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var audio: AudioManager
    private lateinit var detector: Detector
    private lateinit var movimiento: Movimiento
    private var pantallaEncendida = true

    private var porDisparador: Map<Disparador, Mapeo> = emptyMap()
    private var pausado = false
    private var rutinas: List<Rutina> = emptyList()
    private var enPrimerPlano: Boolean? = null

    /** Lo que pide el ajuste «Mantener Catapult activo». */
    private var quiereActivo = true

    /** Parte del Buscador (franja de gesto y sustituir la búsqueda del launcher). */
    private var gesto: ModuloGesto? = null


    override fun onServiceConnected() {
        super.onServiceConnected()
        audio = getSystemService(AudioManager::class.java)
        detector = Detector(handler, ::disparar, ::reproducir)
        movimiento = Movimiento(this, ::alMoverse)
        pantallaEncendida = getSystemService(PowerManager::class.java)?.isInteractive ?: true
        vigilarPantalla()
        instancia = this
        // El gesto es del Buscador, que no va en la build del POCO.
        gesto = if (!Funciones.extras) null else try {
            ModuloGesto(this).also { it.conectar() }
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
            null
        }
        Vigilante.marcarDeseado(this, true)
        Avisos.quitarServicioDetenido(this)
        FranjaSuperior.actualizar()
        mantenerActivo(true)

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
                    movimiento.agitar = Disparador.Agitar in porDisparador.keys
                    movimiento.toques = porDisparador.keys.filterIsInstance<Disparador.ToqueTrasero>().map { it.veces }.toSet()
                    movimiento.sensibilidadAgitar = ajustes.sensibilidadAgitar
                    movimiento.sensibilidadToque = ajustes.sensibilidadToque
                    actualizarMovimiento()
                    quiereActivo = ajustes.mantenerActivo
                    mantenerActivo(ajustes.mantenerActivo)
                }
        }
        alcance.launch { app.repo.rutinas.collect { rutinas = it.filter { r -> r.activa } } }

        vigilarWifi()
        vigilarBateria()
    }

    // ---------------------------------------------------------------------------------------
    // Botones de volumen
    // ---------------------------------------------------------------------------------------

    override fun onKeyEvent(event: KeyEvent): Boolean = try {
        filtrarTecla(event)
    } catch (e: Exception) {
        // Un fallo aquí no debe cerrar el servicio: la tecla sigue su camino normal.
        RegistroErrores.guardar(this, e, fatal = false)
        false
    }

    private fun filtrarTecla(event: KeyEvent): Boolean {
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

    // ---------------------------------------------------------------------------------------
    // Agitar y toques en la trasera
    // ---------------------------------------------------------------------------------------

    private fun actualizarMovimiento() {
        movimiento.actualizar(pantallaEncendida && !pausado)
    }

    private fun alMoverse(d: Disparador) {
        if (Movimiento.enPrueba || pausado || enLlamada()) return
        disparar(d)
    }

    private val receptorPantalla = object : BroadcastReceiver() {
        override fun onReceive(contexto: Context, intent: Intent) = seguro {
            if (intent.action != Intent.ACTION_USER_PRESENT) {
                pantallaEncendida = intent.action == Intent.ACTION_SCREEN_ON
                actualizarMovimiento()
                // La pantalla de bloqueo con efecto profundidad se pone al apagar, para estar ya al encender.
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    com.atajosbotones.app.profundidad.Profundidad.alApagarPantalla(this@ServicioAtajos)
                }
            }
            // Con el móvil bloqueado no hay franja de los paneles; al desbloquearlo, vuelve.
            FranjaSuperior.actualizar()
        }
    }

    private fun vigilarPantalla() {
        val filtro = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receptorPantalla, filtro, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Devuelve una pulsación retenida como si fuera el botón normal. */
    private fun reproducir(t: Tecla) {
        audio.adjustSuggestedStreamVolume(
            if (t == Tecla.ARRIBA) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.USE_DEFAULT_STREAM_TYPE,
            AudioManager.FLAG_SHOW_UI,
        )
    }

    // ---------------------------------------------------------------------------------------
    // Rutinas
    // ---------------------------------------------------------------------------------------

    private fun emitir(evento: Evento) {
        if (rutinas.isEmpty()) return
        val lista = rutinas
        alcance.launch { MotorRutinas.alEvento(this@ServicioAtajos, evento, lista) }
    }

    // --- App en primer plano ---
    private var appActual: String? = null

    /** Última app que se ha puesto delante (sin contar SystemUI ni el teclado); la usa #ModoDiablo. */
    val appEnPrimerPlano: String? get() = appActual
    private val ignoradas by lazy {
        val teclados = try {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }
        } catch (_: Exception) {
            emptyList()
        }
        setOf(packageName, "com.android.systemui", "android", "com.google.android.permissioncontroller") + teclados
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            alCambiarVentana(event)
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
        try {
            if (event != null) gesto?.alEvento(event)
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        try {
            FranjaSuperior.actualizar()
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
        try {
            gesto?.alCambiarConfiguracion()
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        quitarGesto()
        FranjaSuperior.alPararServicio(this)
        return super.onUnbind(intent)
    }

    private fun quitarGesto() {
        try {
            gesto?.desconectar()
        } catch (_: Exception) {
        }
        gesto = null
    }

    private fun alCambiarVentana(event: AccessibilityEvent?) {
        val e = event ?: return
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val paquete = e.packageName?.toString() ?: return
        if (paquete in ignoradas || paquete == appActual) return
        val anterior = appActual
        appActual = paquete
        if (Funciones.extras) try {
            com.atajosbotones.app.diablo.ModoDiablo.alCambiarApp(this, paquete)
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
        if (rutinas.none { it.disparador is DisparadorRutina.App }) return
        if (anterior != null) emitir(Evento.App(anterior, abierta = false))
        emitir(Evento.App(paquete, abierta = true))
    }

    // --- Wi-Fi ---
    private var redWifi: Network? = null
    private var ssidWifi: String? = null
    private var conexionAvisada = false
    private val avisarSinNombre = Runnable { avisarConexion() }

    private fun avisarConexion() {
        if (redWifi == null || conexionAvisada) return
        conexionAvisada = true
        emitir(Evento.Wifi(ssidWifi, conectado = true))
    }

    private fun alCambiarWifi(red: Network, capacidades: NetworkCapabilities) {
        val info = capacidades.transportInfo as? WifiInfo
        @Suppress("DEPRECATION")
        val ssid = Condiciones.limpiarSsid(info?.ssid)
            ?: Condiciones.limpiarSsid(applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid)
        if (redWifi != red) {
            if (redWifi != null && conexionAvisada) emitir(Evento.Wifi(ssidWifi, conectado = false))
            redWifi = red
            ssidWifi = ssid
            conexionAvisada = false
            // Se espera un poco a conocer el nombre de la red antes de avisar.
            handler.removeCallbacks(avisarSinNombre)
            if (ssid != null) avisarConexion() else handler.postDelayed(avisarSinNombre, 4_000)
        } else if (ssid != null && ssidWifi == null) {
            ssidWifi = ssid
            handler.removeCallbacks(avisarSinNombre)
            avisarConexion()
        }
    }

    private fun alPerderWifi(red: Network) {
        if (red != redWifi) return
        handler.removeCallbacks(avisarSinNombre)
        if (conexionAvisada) emitir(Evento.Wifi(ssidWifi, conectado = false))
        redWifi = null
        ssidWifi = null
        conexionAvisada = false
    }

    private var callbackRed: ConnectivityManager.NetworkCallback? = null

    private fun vigilarWifi() {
        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            object : ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
                    seguro { alCambiarWifi(network, networkCapabilities) }

                override fun onLost(network: Network) = seguro { alPerderWifi(network) }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
                    seguro { alCambiarWifi(network, networkCapabilities) }

                override fun onLost(network: Network) = seguro { alPerderWifi(network) }
            }
        }
        try {
            val peticion = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            getSystemService(ConnectivityManager::class.java).registerNetworkCallback(peticion, callback, handler)
            callbackRed = callback
        } catch (_: Exception) {
        }
    }

    // --- Batería ---
    private var nivelAnterior = -1
    private val receptorBateria = object : BroadcastReceiver() {
        override fun onReceive(contexto: Context, intent: Intent) = seguro { alCambiarBateria(intent) }
    }

    private fun alCambiarBateria(intent: Intent) {
        run {
            val nivel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val escala = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (nivel < 0 || escala <= 0) return
            val porcentaje = nivel * 100 / escala
            if (nivelAnterior >= 0 && porcentaje < nivelAnterior) emitir(Evento.Bateria(nivelAnterior, porcentaje))
            nivelAnterior = porcentaje
        }
    }

    private fun seguro(bloque: () -> Unit) {
        try {
            bloque()
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
    }

    // --- Primer plano ---

    /**
     * Con una notificación fija el proceso pasa a «servicio en primer plano» y HyperOS lo cierra
     * mucho menos. Si Android no lo permite en este momento, se ignora sin fallar y se reintenta en
     * la siguiente comprobación del vigilante (cada 10 minutos).
     */
    private fun mantenerActivo(activar: Boolean) {
        if (enPrimerPlano == activar) return
        try {
            if (activar) {
                ServiceCompat.startForeground(
                    this,
                    Avisos.ID_SERVICIO_ACTIVO,
                    Avisos.notificacionServicio(this),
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
        } catch (e: Exception) {
            enPrimerPlano = null
            RegistroErrores.guardar(this, e, fatal = false)
        }
    }

    /**
     * Lo llama el vigilante cada 10 minutos y al borrar la notificación: vuelve a poner el servicio en
     * primer plano si se cayó y vuelve a publicar la notificación fija si ha desaparecido.
     */
    fun refrescarPrimerPlano() {
        handler.post {
            if (!quiereActivo) return@post
            if (enPrimerPlano != true) {
                mantenerActivo(true)
            } else {
                Avisos.reponerNotificacionServicio(this)
            }
        }
    }

    private fun vigilarBateria() {
        ContextCompat.registerReceiver(
            this,
            receptorBateria,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        FranjaSuperior.alPararServicio(this)
        if (instancia === this) instancia = null
        quitarGesto()
        if (::detector.isInitialized) detector.reiniciar()
        if (::movimiento.isInitialized) movimiento.detener()
        try {
            unregisterReceiver(receptorPantalla)
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(receptorBateria)
        } catch (_: Exception) {
        }
        callbackRed?.let {
            try {
                getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        handler.removeCallbacksAndMessages(null)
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
