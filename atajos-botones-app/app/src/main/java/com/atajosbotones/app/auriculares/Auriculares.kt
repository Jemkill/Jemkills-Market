package com.atajosbotones.app.auriculares

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.R
import com.atajosbotones.app.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * AirPods en Android: batería de cada auricular y del estuche, aviso al abrir el estuche, aviso de batería
 * baja, pausa al quitarse un auricular y ecualizador.
 *
 * La batería sale del anuncio Bluetooth LE que los AirPods emiten siempre ([LectorAnuncio]). Se escucha
 * con un escaneo «con PendingIntent»: lo hace el chip Bluetooth con un filtro (solo anuncios de Apple de
 * ese tipo) y despierta a [ReceptorEscaneo] aunque la app esté cerrada. En reposo usa el modo de bajo
 * consumo; con los AirPods conectados, el equilibrado, para que la pausa al quitárselos sea rápida.
 */
object Auriculares {
    const val DESTINO = "auriculares"

    private const val CANAL_ESTADO = "auriculares_estado"
    private const val CANAL_ESTUCHE = "auriculares_estuche"
    private const val CANAL_BATERIA = "auriculares_bateria"
    private const val ID_ESTADO = 930_001
    private const val ID_ESTUCHE = 930_002
    private const val ID_BATERIA = 930_003

    /** Cobertura mínima para aceptar un anuncio (para no leer los AirPods de otra persona). */
    // Con el móvil en el bolsillo los AirPods puestos llegan a -75/-80: -72 descartaba casi todo.
    private const val RSSI_CONECTADOS = -85
    private const val RSSI_SUELTOS = -58
    private const val RSSI_ESTUCHE = -55

    private val _estado = MutableStateFlow<EstadoAirPods?>(null)
    val estado: StateFlow<EstadoAirPods?> get() = _estado

    private val _conectados = MutableStateFlow(false)
    val conectadosFlujo: StateFlow<Boolean> get() = _conectados

    /** Para la tarjeta «Diagnóstico»: cuántos anuncios llegan y el último en crudo. */
    data class Diagnostico(
        val anunciosApple: Int = 0,
        val anunciosAirPods: Int = 0,
        val ultimoRssi: Int? = null,
        val ultimoCrudo: String? = null,
        val hora: Long = 0,
        val ultimosApple: List<String> = emptyList(),
    )

    private val _diagnostico = MutableStateFlow(Diagnostico())
    val diagnostico: StateFlow<Diagnostico> get() = _diagnostico

    private var iniciado = false
    private var modoEscaneo = -1
    private var ultimoAvisoEstuche = 0L
    private var avisoBajaDado = false
    private var pausadoPorNosotros = 0L

    // ------------------------------------------------------------------ Arranque

    fun iniciar(app: Application) {
        if (iniciado) return
        iniciado = true
        _estado.value = PrefsAuriculares.ultimo(app)
        crearCanales(app)
        Ecualizador.iniciar(app)

        val audio = app.getSystemService(AudioManager::class.java)
        audio?.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(nuevos: Array<out AudioDeviceInfo>?) = alCambiarConexion(app)
            override fun onAudioDevicesRemoved(quitados: Array<out AudioDeviceInfo>?) = alCambiarConexion(app)
        }, Handler(Looper.getMainLooper()))

        // Al encender el Bluetooth hay que volver a pedir el escaneo.
        ContextCompat.registerReceiver(
            app,
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) {
                        modoEscaneo = -1
                        arrancarEscaneo(c)
                    }
                }
            },
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        alCambiarConexion(app)
    }

    fun tienePermiso(c: Context): Boolean {
        val permiso = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN
        else Manifest.permission.ACCESS_FINE_LOCATION
        return ContextCompat.checkSelfPermission(c, permiso) == PackageManager.PERMISSION_GRANTED
    }

    /** ¿Hay unos AirPods conectados como salida de audio? */
    fun conectados(c: Context): Boolean {
        val audio = c.getSystemService(AudioManager::class.java) ?: return false
        return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            (it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) &&
                it.productName?.toString()?.contains("airpods", ignoreCase = true) == true
        }
    }

    private fun alCambiarConexion(c: Context) {
        val ahora = conectados(c)
        val antes = _conectados.value
        _conectados.value = ahora
        if (ahora != antes) {
            avisoBajaDado = false
            if (!ahora) pausadoPorNosotros = 0L
        }
        arrancarEscaneo(c)
        Ecualizador.aplicar(c)
        actualizarNotificacionFija(c)
    }

    // ------------------------------------------------------------------ Escaneo

    private fun pendienteEscaneo(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 0, Intent(c, ReceptorEscaneo::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    @SuppressLint("MissingPermission")
    fun arrancarEscaneo(c: Context) {
        val a = PrefsAuriculares.leer(c)
        val escaner = c.getSystemService(BluetoothManager::class.java)?.adapter
            ?.takeIf { it.isEnabled }?.bluetoothLeScanner
        if (!a.activo || !tienePermiso(c) || escaner == null) {
            pararEscaneo(c)
            return
        }
        val modo = if (_conectados.value) ScanSettings.SCAN_MODE_BALANCED else ScanSettings.SCAN_MODE_LOW_POWER
        if (modo == modoEscaneo) return
        try {
            escaner.stopScan(pendienteEscaneo(c))
        } catch (_: Exception) {
        }
        // Solo por fabricante (Apple), sin datos: en el Redmi 17 5G el filtro por hardware con datos y máscara
        // ([0x07]) no dejaba pasar ningún anuncio (0 resultados en `dumpsys bluetooth_manager`). El tipo 0x07
        // se comprueba después en [LectorAnuncio].
        val filtro = ScanFilter.Builder()
            .setManufacturerData(0x004C, byteArrayOf())
            .build()
        val ajustes = ScanSettings.Builder()
            .setScanMode(modo)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .build()
        try {
            escaner.startScan(listOf(filtro), ajustes, pendienteEscaneo(c))
            modoEscaneo = modo
        } catch (_: Exception) {
            modoEscaneo = -1
        }
    }

    @SuppressLint("MissingPermission")
    fun pararEscaneo(c: Context) {
        modoEscaneo = -1
        try {
            c.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner?.stopScan(pendienteEscaneo(c))
        } catch (_: Exception) {
        }
    }

    /** Resultados del escaneo (desde [ReceptorEscaneo]). */
    fun alEscanear(c: Context, resultados: List<ScanResult>) {
        val conectados = _conectados.value
        val ahora = System.currentTimeMillis()
        val leidos = resultados.mapNotNull { r ->
            val datos = r.scanRecord?.getManufacturerSpecificData(0x004C) ?: return@mapNotNull null
            LectorAnuncio.leer(datos, r.rssi, ahora)?.let { it to datos }
        }
        // Los anuncios de Apple más cercanos, en crudo, para ver qué mandan si no se reconocen.
        val crudos = resultados.sortedByDescending { it.rssi }.mapNotNull { r ->
            r.scanRecord?.getManufacturerSpecificData(0x004C)?.let { b ->
                "${r.rssi} dBm: " + b.joinToString(" ") { "%02X".format(it) }
            }
        }
        _diagnostico.value = _diagnostico.value.let { d ->
            d.copy(
                ultimosApple = (crudos + d.ultimosApple).distinct().take(5),
                anunciosApple = d.anunciosApple + resultados.size,
                anunciosAirPods = d.anunciosAirPods + leidos.size,
                ultimoRssi = leidos.maxOfOrNull { it.first.rssi } ?: d.ultimoRssi,
                ultimoCrudo = leidos.maxByOrNull { it.first.rssi }?.second?.joinToString(" ") { "%02X".format(it) } ?: d.ultimoCrudo,
                hora = if (leidos.isEmpty()) d.hora else ahora,
            )
        }
        val mejor = leidos.map { it.first }.maxByOrNull { it.rssi } ?: return

        val umbral = if (conectados) RSSI_CONECTADOS else RSSI_SUELTOS
        if (mejor.rssi < umbral) return
        val anterior = _estado.value
        // Si hace nada teníamos unos mucho más cerca, este anuncio es de otros AirPods.
        if (anterior != null && ahora - anterior.hora < 10_000 && mejor.rssi < anterior.rssi - 15) return

        // Los auriculares fuera del estuche no informan de él: se conserva el último dato.
        val nuevo = if (mejor.estuche == null && anterior?.estuche != null) {
            mejor.copy(estuche = anterior.estuche, cargaEstuche = anterior.cargaEstuche)
        } else {
            mejor
        }
        _estado.value = nuevo
        if (nuevo.mismosDatos(anterior) && anterior != null && ahora - anterior.hora < 60_000) return

        PrefsAuriculares.guardarUltimo(c, nuevo)
        WidgetAuriculares.actualizarTodos(c)
        actualizarNotificacionFija(c)
        revisarOreja(c, anterior, nuevo)
        revisarEstuche(c, nuevo)
        revisarBateria(c, nuevo)
    }

    // ------------------------------------------------------------------ Oreja

    private fun revisarOreja(c: Context, antes: EstadoAirPods?, ahora: EstadoAirPods) {
        if (!PrefsAuriculares.leer(c).pausaOreja || !_conectados.value || antes == null) return
        val audio = c.getSystemService(AudioManager::class.java) ?: return
        when {
            // Se ha quitado uno (o los dos) mientras sonaba algo: pausa.
            ahora.enOreja < antes.enOreja && audio.isMusicActive -> {
                tecla(audio, KeyEvent.KEYCODE_MEDIA_PAUSE)
                pausadoPorNosotros = System.currentTimeMillis()
            }
            // Vuelven a estar los dos puestos poco después: sigue.
            ahora.enOreja == 2 && antes.enOreja < 2 && pausadoPorNosotros > 0 &&
                System.currentTimeMillis() - pausadoPorNosotros < 5 * 60_000 -> {
                tecla(audio, KeyEvent.KEYCODE_MEDIA_PLAY)
                pausadoPorNosotros = 0L
            }
        }
    }

    private fun tecla(audio: AudioManager, codigo: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, codigo))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, codigo))
    }

    // ------------------------------------------------------------------ Notificaciones

    private fun crearCanales(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannels(listOf(
            NotificationChannel(CANAL_ESTADO, "AirPods conectados", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Batería de los AirPods mientras están conectados"
                setShowBadge(false)
            },
            NotificationChannel(CANAL_ESTUCHE, "Al abrir el estuche", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Ventana con la batería al abrir el estuche cerca del móvil"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
            NotificationChannel(CANAL_BATERIA, "Batería baja de los AirPods", NotificationManager.IMPORTANCE_DEFAULT),
        ))
    }

    private fun abrirApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 930,
        Intent(c, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ABRIR, DESTINO)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun resumen(e: EstadoAirPods): String {
        fun t(n: Int?, carga: Boolean) = (n?.let { "$it %" } ?: "—") + if (carga) " ⚡" else ""
        return "Izq. ${t(e.izquierdo, e.cargaIzquierdo)} · Der. ${t(e.derecho, e.cargaDerecho)} · " +
            "Estuche ${t(e.estuche, e.cargaEstuche)}"
    }

    @SuppressLint("MissingPermission")
    private fun publicar(c: Context, id: Int, n: android.app.Notification) {
        if (!NotificationManagerCompat.from(c).areNotificationsEnabled()) return
        try {
            NotificationManagerCompat.from(c).notify(id, n)
        } catch (_: Exception) {
        }
    }

    fun actualizarNotificacionFija(c: Context) {
        val e = _estado.value
        val a = PrefsAuriculares.leer(c)
        if (!a.activo || !a.notificacionFija || !_conectados.value || e == null) {
            NotificationManagerCompat.from(c).cancel(ID_ESTADO)
            return
        }
        publicar(c, ID_ESTADO, NotificationCompat.Builder(c, CANAL_ESTADO)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setContentTitle(e.modelo)
            .setContentText(resumen(e))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(abrirApp(c))
            .build())
    }

    /** Estuche abierto cerca del móvil con los auriculares dentro: ventana como la del iPhone. */
    private fun revisarEstuche(c: Context, e: EstadoAirPods) {
        if (!PrefsAuriculares.leer(c).avisoEstuche) return
        if (!e.enEstuche || e.rssi < RSSI_ESTUCHE) return
        val ahora = System.currentTimeMillis()
        if (ahora - ultimoAvisoEstuche < 3 * 60_000) return
        ultimoAvisoEstuche = ahora
        val imagen = DibujoAirPods.dibujar(960, 420, e, PrefsAuriculares.leer(c).paletaWidget)
        publicar(c, ID_ESTUCHE, NotificationCompat.Builder(c, CANAL_ESTUCHE)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setContentTitle(e.modelo)
            .setContentText(resumen(e))
            .setStyle(NotificationCompat.BigPictureStyle().bigPicture(imagen))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setTimeoutAfter(15_000)
            .setAutoCancel(true)
            .setContentIntent(abrirApp(c))
            .build())
    }

    private fun revisarBateria(c: Context, e: EstadoAirPods) {
        if (!PrefsAuriculares.leer(c).avisoBateriaBaja || !_conectados.value) return
        val minimo = listOfNotNull(
            e.izquierdo.takeIf { e.orejaIzquierdo },
            e.derecho.takeIf { e.orejaDerecho },
        ).minOrNull() ?: return
        if (minimo > 20) {
            avisoBajaDado = false
            return
        }
        if (avisoBajaDado) return
        avisoBajaDado = true
        publicar(c, ID_BATERIA, NotificationCompat.Builder(c, CANAL_BATERIA)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setContentTitle("Batería baja en los AirPods")
            .setContentText(resumen(e))
            .setAutoCancel(true)
            .setContentIntent(abrirApp(c))
            .build())
    }

    /** Tras cambiar las opciones en la pantalla. */
    fun alCambiarAjustes(c: Context) {
        modoEscaneo = -1
        arrancarEscaneo(c)
        Ecualizador.aplicar(c)
        actualizarNotificacionFija(c)
        WidgetAuriculares.actualizarTodos(c)
    }
}

/** Recibe los anuncios que encuentra el escaneo en segundo plano. */
class ReceptorEscaneo : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val lista = androidx.core.content.IntentCompat.getParcelableArrayListExtra(
            intent, android.bluetooth.le.BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java,
        ) ?: return
        Auriculares.alEscanear(contexto.applicationContext, lista)
    }
}
