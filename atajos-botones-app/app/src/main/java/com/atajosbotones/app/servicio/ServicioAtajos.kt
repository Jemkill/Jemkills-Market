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
import com.atajosbotones.app.datos.TipoGesto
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
        com.atajosbotones.app.lanzadera.GestosNavegacion.actualizar()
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
                    seguro { com.atajosbotones.app.logica.Nudillo.actualizar(this@ServicioAtajos) }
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
        mirarEmergencia(event)
        filtrarTecla(event)
    } catch (e: Exception) {
        // Un fallo aquí no debe cerrar el servicio: la tecla sigue su camino normal.
        RegistroErrores.guardar(this, e, fatal = false)
        false
    }

    /** Últimas pulsaciones de volumen (tecla y momento), para la combinación de emergencia. */
    private val pulsaciones = ArrayDeque<Pair<Int, Long>>()

    /**
     * ▼▼▼▲▲▲ en menos de 4 segundos: devuelve los botones de navegación (o los vuelve a ocultar). Solo mira, no se
     * queda las teclas, y funciona aunque los atajos estén en pausa.
     */
    private fun mirarEmergencia(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && event.keyCode != KeyEvent.KEYCODE_VOLUME_UP) return
        pulsaciones.addLast(event.keyCode to event.eventTime)
        while (pulsaciones.size > 6) pulsaciones.removeFirst()
        if (pulsaciones.size < 6 || event.eventTime - pulsaciones.first().second > 4_000) return
        val bien = pulsaciones.withIndex().all { (i, p) ->
            p.first == if (i < 3) KeyEvent.KEYCODE_VOLUME_DOWN else KeyEvent.KEYCODE_VOLUME_UP
        }
        if (!bien) return
        pulsaciones.clear()
        handler.post {
            seguro {
                val aviso = com.atajosbotones.app.lanzadera.GestosNavegacion.alternarBotones(this)
                android.util.Log.w("Catapult", "combinación de emergencia: $aviso")
                getSystemService(android.os.Vibrator::class.java)
                    ?.vibrate(android.os.VibrationEffect.createOneShot(200, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                android.widget.Toast.makeText(this, aviso, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun filtrarTecla(event: KeyEvent): Boolean {
        if (!::detector.isInitialized) return false
        val tecla = Tecla.deKeyCode(event.keyCode) ?: return false
        val motivo = when {
            pausado -> "pausado"
            enLlamada() -> "en llamada (modo de audio ${audio.mode})"
            tecla !in detector.teclasImplicadas -> "ningún atajo usa ${tecla.name}"
            else -> null
        }
        if (motivo != null) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (motivo == "pausado" || motivo.startsWith("en llamada")) detector.reiniciar()
                android.util.Log.w("Catapult", "botón ${tecla.name} sin atajo: $motivo")
            }
            return false
        }
        return detector.alEvento(tecla, event)
    }

    /**
     * En llamadas, o mientras suena el teléfono, los botones hacen lo de siempre.
     * Algunas apps dejan el audio en «comunicación» al colgar: solo cuenta como llamada si además el micrófono
     * se está usando de verdad (o es una llamada de teléfono o está sonando).
     */
    private fun enLlamada(): Boolean {
        val modo = audio.mode
        if (modo == AudioManager.MODE_RINGTONE || modo == AudioManager.MODE_IN_CALL) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && modo == AudioManager.MODE_CALL_SCREENING) return true
        if (modo == AudioManager.MODE_IN_COMMUNICATION) {
            return try {
                audio.activeRecordingConfigurations.isNotEmpty()
            } catch (_: Exception) {
                true
            }
        }
        return false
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

    // ---------------------------------------------------------------------------------------
    // Gestos en la pantalla: los detectan Nudillo, FranjaSuperior y la pantalla de inicio
    // ---------------------------------------------------------------------------------------

    /** ¿Lo usa algún atajo activo? */
    fun tieneGesto(g: TipoGesto) = !pausado && Disparador.Gesto(g) in porDisparador

    /** Lanza el atajo de ese gesto; `false` si no hay ninguno. */
    fun gesto(g: TipoGesto): Boolean {
        if (!tieneGesto(g) || enLlamada()) return false
        disparar(Disparador.Gesto(g))
        return true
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
                } else {
                    handler.postDelayed({
                        seguro { com.atajosbotones.app.profundidad.Profundidad.alEncenderPantalla(this@ServicioAtajos) }
                    }, 400)
                }
                latido(pantallaEncendida)
            }
            // Con el móvil bloqueado no hay franja de los paneles; al desbloquearlo, vuelve.
            FranjaSuperior.actualizar()
            com.atajosbotones.app.lanzadera.GestosNavegacion.actualizar()
            com.atajosbotones.app.logica.Nudillo.actualizar(this@ServicioAtajos)
        }
    }

    /**
     * Mientras la pantalla está encendida, cada 4 s se vuelve a mirar si tocan las franjas de los gestos y de los
     * paneles (las dos llamadas no hacen nada si ya está todo bien). Así, si algún aviso del sistema se pierde
     * (desbloquear con la cara, una ventana que se cierra sola…), se arregla en unos segundos y no a la siguiente
     * vez que se apague la pantalla.
     */
    private val cadaPoco = object : Runnable {
        override fun run() {
            seguro {
                FranjaSuperior.actualizar()
                com.atajosbotones.app.lanzadera.GestosNavegacion.actualizar()
                com.atajosbotones.app.logica.Nudillo.actualizar(this@ServicioAtajos)
            }
            handler.postDelayed(this, 4_000)
        }
    }

    private fun latido(encendida: Boolean) {
        handler.removeCallbacks(cadaPoco)
        if (encendida) handler.postDelayed(cadaPoco, 4_000)
    }

    private fun vigilarPantalla() {
        val filtro = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receptorPantalla, filtro, ContextCompat.RECEIVER_NOT_EXPORTED)
        latido(pantallaEncendida)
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
            com.atajosbotones.app.lanzadera.GestosNavegacion.actualizar()
            com.atajosbotones.app.logica.Nudillo.actualizar(this)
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
        com.atajosbotones.app.lanzadera.GestosNavegacion.alPararServicio()
        com.atajosbotones.app.logica.Nudillo.quitar()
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
        try {
            com.atajosbotones.app.profundidad.Profundidad.alCambiarVentana(this, paquete)
        } catch (ex: Exception) {
            RegistroErrores.guardar(this, ex, fatal = false)
        }
        // Ajustes por app: la pantalla de inicio de Catapult cuenta como «ninguna app» (vuelve todo a como estaba).
        if (paquete == packageName && e.className?.toString()?.endsWith("lanzadera.InicioActivity") == true && appActual != null) {
            appActual = null
            if (Funciones.extras) porApp(null)
            return
        }
        if (paquete in ignoradas || paquete == appActual) return
        if (Funciones.extras) porApp(paquete)
        val anterior = appActual
        appActual = paquete
        if (Funciones.extras) try {
            com.atajosbotones.app.diablo.ModoDiablo.alCambiarApp(this, paquete)
        } catch (e: Exception) {
            RegistroErrores.guardar(this, e, fatal = false)
        }
        if (rutinas.none { it.disparador is DisparadorRutina.App }) return
        if (anterior != null) emitir(Evento.App(anterior, abierta = false, bateria = nivelAnterior))
        emitir(Evento.App(paquete, abierta = true, bateria = nivelAnterior))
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

    private fun porApp(paquete: String?) {
        val c = applicationContext
        // En otro hilo: lee preferencias y escribe ajustes del sistema.
        alcance.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                com.atajosbotones.app.porapp.AjustesPorApp.alCambiarApp(c, paquete)
            } catch (e: Exception) {
                RegistroErrores.guardar(c, e, fatal = false)
            }
        }
    }

    // --- Auriculares (con cable, USB o Bluetooth) ---
    private var auriculares = -1 // -1: aún no se sabe (la primera llamada trae los que ya estaban)
    private val tiposAuriculares = setOf(
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET, android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        android.media.AudioDeviceInfo.TYPE_USB_HEADSET, android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
    )
    private val oyenteAudio = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(nuevos: Array<out android.media.AudioDeviceInfo>) = seguro { contarAuriculares() }
        override fun onAudioDevicesRemoved(quitados: Array<out android.media.AudioDeviceInfo>) = seguro { contarAuriculares() }
    }

    private fun contarAuriculares() {
        val am = getSystemService(android.media.AudioManager::class.java) ?: return
        val n = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).count { it.type in tiposAuriculares }
        val antes = auriculares
        auriculares = n
        if (antes < 0) return
        if (antes == 0 && n > 0) emitir(Evento.Auriculares(true))
        if (antes > 0 && n == 0) emitir(Evento.Auriculares(false))
    }

    // --- Notificaciones (se las pasa el lector de Shh) ---
    private val vistas = ArrayDeque<String>()

    /** Una notificación nueva: si alguna rutina la espera, se lanza (una vez por notificación y texto). */
    fun alNotificacion(sbn: android.service.notification.StatusBarNotification) {
        if (rutinas.none { it.disparador is DisparadorRutina.Notificacion }) return
        val n = sbn.notification
        if (sbn.isOngoing || sbn.packageName == packageName || n.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras
        val texto = listOfNotNull(
            ex.getCharSequence(android.app.Notification.EXTRA_TITLE),
            ex.getCharSequence(android.app.Notification.EXTRA_TEXT),
            ex.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT),
        ).joinToString(" ")
        val huella = sbn.key + "|" + texto.hashCode()
        if (huella in vistas) return
        vistas.addLast(huella)
        while (vistas.size > 60) vistas.removeFirst()
        emitir(Evento.Notificacion(sbn.packageName, texto))
    }

    private fun vigilarBateria() {
        try {
            getSystemService(android.media.AudioManager::class.java)?.registerAudioDeviceCallback(oyenteAudio, handler)
        } catch (_: Exception) {
        }
        ContextCompat.registerReceiver(
            this,
            receptorBateria,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(cadaPoco)
        FranjaSuperior.alPararServicio(this)
        com.atajosbotones.app.lanzadera.GestosNavegacion.alPararServicio()
        com.atajosbotones.app.logica.Nudillo.quitar()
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
        try {
            getSystemService(android.media.AudioManager::class.java)?.unregisterAudioDeviceCallback(oyenteAudio)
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
