package com.catapult.lanzadera

import android.app.Activity
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.SearchActivity

/** Un mosaico del centro de control. */
class Mosaico(val id: String, val nombre: String, val icono: Int)

/**
 * Los mosaicos que se pueden poner en el centro de control. Android no deja a las apps normales encender
 * el wifi, el Bluetooth o los datos: sin Shizuku esos abren su panel del sistema (el de wifi sale encima,
 * sin salir de la pantalla de inicio). **Con Shizuku** se encienden y apagan de verdad, con las mismas
 * órdenes que por ADB (comprobadas en HyperOS 4 / Android 17, que ya no tiene `svc wifi` ni `svc data`).
 * Linterna, no molestar, rotación y sonido se cambian directamente siempre.
 */
object Mosaicos {

    val todos = listOf(
        Mosaico("wifi", "Wi-Fi", R.drawable.ic_wifi),
        Mosaico("bluetooth", "Bluetooth", R.drawable.ic_bluetooth),
        Mosaico("datos", "Internet", R.drawable.ic_datos),
        Mosaico("linterna", "Linterna", R.drawable.ic_linterna),
        Mosaico("nomolestar", "No molestar", R.drawable.ic_no_molestar),
        Mosaico("sonido", "Sonido", R.drawable.ic_volumen),
        Mosaico("rotacion", "Girar pantalla", R.drawable.ic_rotacion),
        Mosaico("avion", "Modo avión", R.drawable.ic_avion),
        Mosaico("ubicacion", "Ubicación", R.drawable.ic_ubicacion),
        Mosaico("ahorro", "Ahorro de batería", R.drawable.ic_bateria),
        Mosaico("oscuro", "Tema oscuro", R.drawable.ic_oscuro),
        Mosaico("notificaciones", "Notificaciones", R.drawable.ic_notificaciones),
        Mosaico("camara", "Cámara", R.drawable.ic_camara),
        Mosaico("alarma", "Alarmas", R.drawable.ic_alarma),
        Mosaico("calculadora", "Calculadora", R.drawable.ic_calculadora),
        Mosaico("buscador", "Buscador", R.drawable.ic_buscar),
        Mosaico("catapult", "Catapult", R.drawable.ic_catapulta),
        Mosaico("ajustes", "Ajustes", R.drawable.ic_ajustes),
    )

    private const val POR_DEFECTO = "wifi,bluetooth,datos,linterna,nomolestar,sonido,rotacion,ahorro"

    fun activos(c: Context): List<Mosaico> {
        val ids = Ajustes.s(c, Ajustes.MOSAICOS).ifEmpty { POR_DEFECTO }.split(',')
        return ids.mapNotNull { id -> todos.firstOrNull { it.id == id } }
    }

    fun guardar(c: Context, lista: List<Mosaico>) = Ajustes.poner(c, Ajustes.MOSAICOS, lista.joinToString(",") { it.id })

    // ------------------------------------------------------------------ linterna

    @Volatile
    var linterna = false
        private set
    private var camara: String? = null
    private var oyenteLinterna: (() -> Unit)? = null

    fun iniciar(c: Context, alCambiar: () -> Unit) {
        oyenteLinterna = alCambiar
        if (camara != null) return
        val cm = c.getSystemService(CameraManager::class.java) ?: return
        try {
            camara = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(id: String, encendida: Boolean) {
                    if (id == camara) {
                        linterna = encendida
                        oyenteLinterna?.invoke()
                    }
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ estado

    /** null: el mosaico no tiene encendido/apagado (es un acceso). */
    fun encendido(c: Context, id: String): Boolean? = try {
        when (id) {
            "wifi" -> c.getSystemService(WifiManager::class.java)?.isWifiEnabled
            "bluetooth" -> c.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
            "linterna" -> linterna
            "nomolestar" -> c.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
                ?.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
            "sonido" -> c.getSystemService(AudioManager::class.java)?.ringerMode == AudioManager.RINGER_MODE_NORMAL
            "rotacion" -> Settings.System.getInt(c.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            "avion" -> Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            "datos" -> if (Consola.listo(c)) Settings.Global.getInt(c.contentResolver, "mobile_data", 1) == 1 else null
            "ubicacion" -> c.getSystemService(LocationManager::class.java)?.isLocationEnabled
            "ahorro" -> c.getSystemService(PowerManager::class.java)?.isPowerSaveMode
            "oscuro" -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    fun subtitulo(c: Context, id: String, on: Boolean?): String = when (id) {
        "sonido" -> when (c.getSystemService(AudioManager::class.java)?.ringerMode) {
            AudioManager.RINGER_MODE_VIBRATE -> "Vibración"
            AudioManager.RINGER_MODE_SILENT -> "Silencio"
            else -> "Sonido"
        }
        "datos" -> if (on == null) "Datos y redes" else if (on) "Datos móviles" else "Datos desactivados"
        else -> when (on) {
            true -> "Activado"
            false -> "Desactivado"
            null -> "Abrir"
        }
    }

    // ------------------------------------------------------------------ acciones

    /** Devuelve true si hay que cerrar el centro de control (se ha abierto otra pantalla). */
    fun tocar(a: Activity, id: String): Boolean {
        if (Consola.listo(a)) {
            val on = encendido(a, id) == true
            val orden = when (id) {
                "wifi" -> "cmd wifi set-wifi-enabled " + if (on) "disabled" else "enabled"
                "datos" -> "cmd phone data " + if (on) "disable" else "enable"
                "bluetooth" -> "cmd bluetooth_manager " + if (on) "disable" else "enable"
                "avion" -> "cmd connectivity airplane-mode " + if (on) "disable" else "enable"
                "ubicacion" -> "cmd location set-location-enabled " + if (on) "false" else "true"
                "ahorro" -> "cmd power set-mode " + if (on) "0" else "1"
                "oscuro" -> "cmd uimode night " + if (on) "no" else "yes"
                else -> null
            }
            if (orden != null) {
                Consola.enCola(orden)
                return false
            }
        }
        when (id) {
            "wifi" -> return abrir(a, Intent(Settings.Panel.ACTION_WIFI), cerrar = false)
            "datos" -> return abrir(a, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), cerrar = false)
            "bluetooth" -> return abrir(a, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "avion" -> return abrir(a, Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            "ubicacion" -> return abrir(a, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            "ahorro" -> return abrir(a, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            "oscuro" -> return abrir(a, Intent(Settings.ACTION_DISPLAY_SETTINGS))
            "ajustes" -> return abrir(a, Intent(Settings.ACTION_SETTINGS))
            "camara" -> return abrir(a, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            "alarma" -> return abrir(a, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            "calculadora" -> return abrir(a, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
            "buscador" -> return abrir(a, Intent(a, SearchActivity::class.java))
            "notificaciones" -> {
                // Si el panel del sistema está bloqueado en la pantalla de inicio, se suelta antes.
                Bloqueo.soltarPara(a) { Sistema.abrirNotificaciones(a) }
                return true
            }
            "catapult" -> {
                val i = a.packageManager.getLaunchIntentForPackage("com.atajosbotones.app")
                    ?: a.packageManager.getLaunchIntentForPackage("com.atajosbotones.app.poco")
                if (i == null) {
                    Toast.makeText(a, "Catapult no está instalada", Toast.LENGTH_SHORT).show()
                    return false
                }
                return abrir(a, i)
            }
            "linterna" -> {
                val cam = camara ?: return false.also { Toast.makeText(a, "Este móvil no tiene linterna", Toast.LENGTH_SHORT).show() }
                try {
                    a.getSystemService(CameraManager::class.java)?.setTorchMode(cam, !linterna)
                } catch (_: Exception) {
                    Toast.makeText(a, "La cámara está ocupada", Toast.LENGTH_SHORT).show()
                }
                return false
            }
            "nomolestar" -> {
                val nm = a.getSystemService(NotificationManager::class.java) ?: return false
                if (!nm.isNotificationPolicyAccessGranted) return pedirNoMolestar(a)
                val on = encendido(a, id) == true
                nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                return false
            }
            "sonido" -> {
                val am = a.getSystemService(AudioManager::class.java) ?: return false
                val nm = a.getSystemService(NotificationManager::class.java)
                // Sonido → vibración → silencio (este último solo con permiso de «No molestar»).
                val siguiente = when (am.ringerMode) {
                    AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                    AudioManager.RINGER_MODE_VIBRATE ->
                        if (nm?.isNotificationPolicyAccessGranted == true) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
                try {
                    am.ringerMode = siguiente
                } catch (_: SecurityException) {
                    return pedirNoMolestar(a)
                }
                return false
            }
            "rotacion" -> {
                if (!Settings.System.canWrite(a)) return pedirAjustesSistema(a, "girar la pantalla")
                val on = encendido(a, id) == true
                Settings.System.putInt(a.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 0 else 1)
                return false
            }
        }
        return false
    }

    /** Mantener pulsado: abre los ajustes de esa función. */
    fun mantener(a: Activity, id: String): Boolean = when (id) {
        "wifi" -> abrir(a, Intent(Settings.ACTION_WIFI_SETTINGS))
        "datos" -> abrir(a, Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
        "nomolestar" -> abrir(a, Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS).takeIf { it.resolveActivity(a.packageManager) != null }
            ?: Intent(Settings.ACTION_SOUND_SETTINGS))
        "sonido" -> abrir(a, Intent(Settings.ACTION_SOUND_SETTINGS))
        "rotacion", "oscuro" -> abrir(a, Intent(Settings.ACTION_DISPLAY_SETTINGS))
        "linterna" -> false
        else -> tocar(a, id)
    }

    fun pedirNoMolestar(a: Activity): Boolean {
        Toast.makeText(a, "Permite a Lanzadera el acceso a «No molestar»", Toast.LENGTH_LONG).show()
        return abrir(a, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    fun pedirAjustesSistema(a: Activity, para: String): Boolean {
        Toast.makeText(a, "Permite «Modificar ajustes del sistema» para $para", Toast.LENGTH_LONG).show()
        return abrir(a, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + a.packageName)))
    }

    private fun abrir(a: Activity, i: Intent, cerrar: Boolean = true): Boolean = try {
        a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        cerrar
    } catch (_: Exception) {
        Toast.makeText(a, "No se puede abrir en este móvil", Toast.LENGTH_SHORT).show()
        false
    }
}
