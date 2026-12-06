package com.atajosbotones.app.auriculares

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * AirPods en Android: solo el ecualizador, mientras están conectados.
 *
 * Hubo batería por el anuncio Bluetooth LE de Apple, widget, avisos y pausa al quitarse un auricular,
 * pero en el Redmi 17 5G con unos AirPods Pro actuales no llega ningún anuncio de proximidad (tipo 0x07),
 * ni puestos ni con el estuche abierto, y la batería tampoco llega por la conexión de llamadas (HFP).
 * Sin esos datos no hay forma (sin root) de saber la batería ni si están en la oreja, así que se quitó.
 */
object Auriculares {
    const val DESTINO = "auriculares"

    /** Canales e IDs de los avisos que había antes, para borrarlos de los ajustes del móvil. */
    private val CANALES_ANTIGUOS = listOf("auriculares_estado", "auriculares_estuche", "auriculares_bateria")
    private val IDS_ANTIGUOS = listOf(930_001, 930_002, 930_003)

    private val _conectados = MutableStateFlow(false)
    val conectadosFlujo: StateFlow<Boolean> get() = _conectados

    private var iniciado = false

    fun iniciar(app: Application) {
        if (iniciado) return
        iniciado = true
        limpiarAntiguo(app)
        Ecualizador.iniciar(app)

        val audio = app.getSystemService(AudioManager::class.java)
        audio?.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(nuevos: Array<out AudioDeviceInfo>?) = alCambiarConexion(app)
            override fun onAudioDevicesRemoved(quitados: Array<out AudioDeviceInfo>?) = alCambiarConexion(app)
        }, Handler(Looper.getMainLooper()))
        alCambiarConexion(app)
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
        _conectados.value = conectados(c)
        Ecualizador.aplicar(c)
    }

    /** Tras cambiar las opciones en la pantalla. */
    fun alCambiarAjustes(c: Context) = Ecualizador.aplicar(c)

    private fun limpiarAntiguo(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        IDS_ANTIGUOS.forEach { runCatching { nm.cancel(it) } }
        CANALES_ANTIGUOS.forEach { runCatching { nm.deleteNotificationChannel(it) } }
        PrefsAuriculares.limpiarAntiguas(c)
    }
}
