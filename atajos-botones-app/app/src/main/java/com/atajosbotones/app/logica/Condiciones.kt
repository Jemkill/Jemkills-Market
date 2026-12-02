package com.atajosbotones.app.logica

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import com.atajosbotones.app.datos.Condicion
import com.atajosbotones.app.datos.pendiente
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap

/** Lo que se sabe del móvil por los eventos recibidos (Bluetooth conectados). */
object EstadoDispositivo {
    val bluetoothConectados: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun bluetooth(direccion: String, conectado: Boolean) {
        if (conectado) bluetoothConectados += direccion.uppercase() else bluetoothConectados -= direccion.uppercase()
    }
}

object Condiciones {
    fun evaluar(contexto: Context, c: Condicion): Boolean = if (c.pendiente) false else when (c) {
        is Condicion.Wifi -> {
            val (conectado, ssid) = wifiActual(contexto)
            conectado && (c.ssid == null || c.ssid.equals(ssid, ignoreCase = true))
        }
        is Condicion.Bluetooth -> bluetoothConectado(contexto, c.direccion)
        Condicion.Cargando -> contexto.getSystemService(BatteryManager::class.java).isCharging
        is Condicion.BateriaMenor -> nivelBateria(contexto) < c.nivel
        is Condicion.Horas -> {
            val ahora = LocalTime.now().let { it.hour * 60 + it.minute }
            if (c.desde <= c.hasta) ahora >= c.desde && ahora < c.hasta else ahora >= c.desde || ahora < c.hasta
        }
        is Condicion.Dias -> LocalDate.now().dayOfWeek.value in c.dias
        Condicion.NoMolestarActivo ->
            contexto.getSystemService(NotificationManager::class.java).currentInterruptionFilter !=
                NotificationManager.INTERRUPTION_FILTER_ALL
    }

    fun nivelBateria(contexto: Context) =
        contexto.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    /** (hay Wi-Fi conectado, nombre de la red si Android lo deja leer). */
    fun wifiActual(contexto: Context): Pair<Boolean, String?> {
        val cm = contexto.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) return false to null
        @Suppress("DEPRECATION")
        val ssid = contexto.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid
        return true to limpiarSsid(ssid)
    }

    fun limpiarSsid(s: String?): String? =
        s?.removePrefix("\"")?.removeSuffix("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }

    @SuppressLint("MissingPermission")
    fun bluetoothConectado(contexto: Context, direccion: String?): Boolean {
        if (direccion != null && direccion.uppercase() in EstadoDispositivo.bluetoothConectados) return true
        if (direccion == null && EstadoDispositivo.bluetoothConectados.isNotEmpty()) return true
        if (!Permisos.bluetooth(contexto)) return false
        val adaptador = contexto.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        return try {
            if (direccion == null) {
                listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET).any {
                    adaptador.getProfileConnectionState(it) == BluetoothProfile.STATE_CONNECTED
                }
            } else {
                val dispositivo = adaptador.getRemoteDevice(direccion)
                dispositivo.javaClass.getMethod("isConnected").invoke(dispositivo) as? Boolean ?: false
            }
        } catch (_: Exception) {
            false
        }
    }

    /** (nombre, dirección) de los dispositivos Bluetooth emparejados. */
    @SuppressLint("MissingPermission")
    fun bluetoothEmparejados(contexto: Context): List<Pair<String, String>> {
        if (!Permisos.bluetooth(contexto)) return emptyList()
        return try {
            contexto.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
                .map { (it.name ?: it.address) to it.address }
                .sortedBy { it.first.lowercase() }
        } catch (_: SecurityException) {
            emptyList()
        }
    }
}
