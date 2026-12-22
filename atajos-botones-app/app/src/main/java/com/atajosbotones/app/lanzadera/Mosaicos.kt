package com.atajosbotones.app.lanzadera

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.graphics.drawable.Drawable
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.service.quicksettings.TileService
import android.widget.Toast
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.SearchActivity
import com.atajosbotones.app.servicio.ServicioAtajos

/**
 * Un mosaico del centro de control. [externo]: el de otra app (su TileService), que se pulsa con Shizuku
 * igual que lo haría el panel del sistema.
 */
class Mosaico(val id: String, val nombre: String, val icono: Int, val externo: ComponentName? = null, val app: String? = null)

/**
 * Los mosaicos que se pueden poner en el centro de control. Android no deja a las apps normales encender
 * el wifi, el Bluetooth o los datos: sin Shizuku esos abren su panel del sistema (el de wifi sale encima,
 * sin salir de la pantalla de inicio). **Con Shizuku** se encienden y apagan de verdad, con las mismas
 * órdenes que por ADB (comprobadas en HyperOS 4 / Android 17, que ya no tiene `svc wifi` ni `svc data`).
 * Linterna, no molestar, rotación y sonido se cambian directamente siempre.
 */
object Mosaicos {

    /** Los propios (los de HyperOS que se pueden hacer desde una app, más los accesos de Catapult). */
    val fijos = listOf(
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
        // Los demás del panel de HyperOS 4.
        Mosaico("vibrar", "Vibrar", R.drawable.ic_vibrar),
        Mosaico("silencio", "Silenciar", R.drawable.ic_silencio),
        Mosaico("brilloauto", "Brillo automático", R.drawable.ic_auto),
        Mosaico("lectura", "Modo lectura", R.drawable.ic_lectura),
        Mosaico("nfc", "NFC", R.drawable.ic_nfc),
        Mosaico("puntoacceso", "Punto de acceso", R.drawable.ic_punto_acceso),
        Mosaico("sincronizar", "Sincronizar", R.drawable.ic_sync),
        Mosaico("captura", "Captura de pantalla", R.drawable.ic_captura),
        Mosaico("bloquear", "Bloquear pantalla", R.drawable.ic_candado),
        Mosaico("recientes", "Apps recientes", R.drawable.ic_recientes),
        Mosaico("escaner", "Escáner", R.drawable.ic_qr),
        Mosaico("grabar", "Grabar pantalla", R.drawable.ic_grabar),
        Mosaico("transmitir", "Enviar pantalla", R.drawable.ic_cast),
        Mosaico("wallet", "Wallet", R.drawable.ic_cartera),
        Mosaico("energia", "Menú de apagado", R.drawable.ic_bateria),
    )

    /**
     * Los mosaicos de las otras apps instaladas (los mismos que salen en «Editar» del panel de HyperOS:
     * ahorro extremo, Mi Share, Quick Share, Shazam, calculadora…). Se leen cada vez: cambian al instalar.
     */
    fun externos(c: Context): List<Mosaico> {
        val pm = c.packageManager
        val lista = try {
            pm.queryIntentServices(Intent(TileService.ACTION_QS_TILE), 0)
        } catch (_: Exception) {
            emptyList()
        }
        return lista.mapNotNull { r ->
            val si = r.serviceInfo ?: return@mapNotNull null
            val cn = ComponentName(si.packageName, si.name)
            val nombre = try {
                si.loadLabel(pm).toString()
            } catch (_: Exception) {
                si.name.substringAfterLast('.')
            }
            val app = try {
                pm.getApplicationLabel(pm.getApplicationInfo(si.packageName, 0)).toString()
            } catch (_: Exception) {
                si.packageName
            }
            Mosaico("t:" + cn.flattenToShortString(), nombre, R.drawable.ic_mosaico, cn, app)
        }.sortedBy { it.nombre.lowercase() }
    }

    fun todos(c: Context): List<Mosaico> = fijos + externos(c)

    /**
     * El icono: el propio o, en los de otras apps, el de su mosaico. Se lee el recurso tal cual de la app: con
     * `loadIcon()` HyperOS le pone el fondo de su tema de iconos (o devuelve el de la app si el mosaico no declara
     * uno) y, al pintarlo de un color, salía un cuadrado blanco. Sin icono propio, el genérico de mosaico.
     */
    fun dibujo(c: Context, m: Mosaico): Drawable? {
        val cn = m.externo ?: return c.getDrawable(m.icono)
        return try {
            val pm = c.packageManager
            val si = pm.getServiceInfo(cn, android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS)
            if (si.icon == 0) null
            else pm.getResourcesForApplication(si.applicationInfo).getDrawable(si.icon, null)?.mutate()
        } catch (_: Exception) {
            null
        } ?: c.getDrawable(m.icono)
    }

    private const val POR_DEFECTO = "wifi,bluetooth,datos,linterna,nomolestar,sonido,rotacion,ahorro"

    /**
     * Las páginas del centro de control con sus botones. Se guarda como «id,id*1,|,id*4»: `*` y el tamaño
     * ([TamanoMosaico]; sin él, mediano) y `|` donde empieza otra página.
     */
    fun paginas(c: Context): MutableList<MutableList<Puesto>> {
        val partes = Ajustes.s(c, Ajustes.MOSAICOS).ifEmpty { POR_DEFECTO }.split(',')
        val externos = if (partes.any { it.startsWith("t:") }) externos(c) else emptyList()
        val r = mutableListOf(mutableListOf<Puesto>())
        for (parte in partes) {
            if (parte == "|") {
                r.add(mutableListOf())
                continue
            }
            val id = parte.substringBefore('*')
            val m = fijos.firstOrNull { it.id == id } ?: externos.firstOrNull { it.id == id } ?: continue
            r.last().add(Puesto(m, TamanoMosaico.de(parte.substringAfter('*', ""))))
        }
        return r
    }

    fun guardar(c: Context, paginas: List<List<Puesto>>) {
        val texto = paginas.joinToString(",|,") { p ->
            p.joinToString(",") { if (it.tam == TamanoMosaico.MEDIANO) it.m.id else it.m.id + "*" + it.tam.clave }
        }
        Ajustes.poner(c, Ajustes.MOSAICOS, texto.ifEmpty { "|" })
    }

    // ------------------------------------------------------------------ linterna

    @Volatile
    var linterna = false
        private set
    private var camara: String? = null
    private var oyenteLinterna: (() -> Unit)? = null

    /** Modo lectura de HyperOS: es un ajuste oculto que una app no puede leer; se pregunta con Shizuku. */
    @Volatile
    private var lectura: Boolean? = null

    fun iniciar(c: Context, alCambiar: () -> Unit) {
        oyenteLinterna = alCambiar
        if (lectura == null && Consola.listo(c)) {
            Consola.enCola("settings get system screen_paper_mode_enabled") { r ->
                lectura = r?.trim() == "1"
                alCambiar()
            }
        }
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
            "vibrar" -> c.getSystemService(AudioManager::class.java)?.ringerMode == AudioManager.RINGER_MODE_VIBRATE
            "silencio" -> c.getSystemService(AudioManager::class.java)?.ringerMode == AudioManager.RINGER_MODE_SILENT
            "brilloauto" -> Sistema.brilloAuto(c)
            "lectura" -> lectura
            "nfc" -> NfcAdapter.getDefaultAdapter(c)?.isEnabled
            "sincronizar" -> ContentResolver.getMasterSyncAutomatically()
            else -> propio(c, id)?.first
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
        "nfc" -> if (NfcAdapter.getDefaultAdapter(c) == null) "No disponible" else if (on == true) "Activado" else "Desactivado"
        else -> if (id.startsWith("t:")) propio(c, id)?.second ?: externoDe(c, id) else when (on) {
            true -> "Activado"
            false -> "Desactivado"
            null -> "Abrir"
        }
    }

    /**
     * Los mosaicos de la propia Catapult (Escudo, Shh, #ModoDiablo…) se ven como los del sistema: encendido o
     * apagado y qué hacen, leído directamente (no hace falta preguntar al mosaico). null: no es de Catapult.
     */
    private fun propio(c: Context, id: String): Pair<Boolean?, String>? {
        if (!id.startsWith("t:")) return null
        val cn = ComponentName.unflattenFromString(id.substring(2)) ?: return null
        if (cn.packageName != c.packageName) return null
        return when (cn.className.substringAfterLast('.')) {
            "Mosaico" -> {
                val on = com.atajosbotones.app.escudo.EscudoVpn.activo
                val n = com.atajosbotones.app.escudo.Registro.bloqueadas.get()
                on to if (on) (if (n == 1L) "1 bloqueado" else "$n bloqueados") else "Desactivado"
            }
            "ModoTileService" -> {
                // Shh guarda su estado en DataStore: ya está en memoria tras la primera lectura (es muy rápido).
                val e = try {
                    kotlinx.coroutines.runBlocking {
                        kotlinx.coroutines.withTimeoutOrNull(200) {
                            val repo = com.atajosbotones.app.shh.Shh.repo(c)
                            val est = repo.estado.first()
                            est.activo to if (est.activo) repo.db.perfiles().porId(est.perfilId)?.nombre else null
                        }
                    }
                } catch (_: Exception) {
                    null
                }
                if (e == null) null to "Abrir"
                else e.first to if (e.first) listOfNotNull("Activado", e.second).joinToString(" · ") else "Desactivado"
            }
            "MosaicoDiablo" -> {
                val e = com.atajosbotones.app.diablo.ModoDiablo.estado.value
                e.activo to if (e.activo) e.nombreJuego ?: "Activado" else "Desactivado"
            }
            else -> null to "Abrir"
        }
    }

    /** Otras apps: de cuál es el mosaico (en vez de «Mosaico»). */
    private fun externoDe(c: Context, id: String): String {
        val pkg = ComponentName.unflattenFromString(id.substring(2))?.packageName ?: return "Abrir"
        return try {
            c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            "Abrir"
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
                "nfc" -> "svc nfc " + if (on) "disable" else "enable"
                else -> null
            }
            if (orden != null) {
                Consola.enCola(orden)
                return false
            }
        }
        if (id.startsWith("t:")) return tocarExterno(a, id)
        when (id) {
            "vibrar", "silencio" -> {
                val am = a.getSystemService(AudioManager::class.java) ?: return false
                val modo = if (id == "vibrar") AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
                if (id == "silencio" && a.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted != true) {
                    return pedirNoMolestar(a)
                }
                try {
                    am.ringerMode = if (am.ringerMode == modo) AudioManager.RINGER_MODE_NORMAL else modo
                } catch (_: SecurityException) {
                    return pedirNoMolestar(a)
                }
                return false
            }
            "brilloauto" -> {
                if (!Settings.System.canWrite(a)) return pedirAjustesSistema(a, "el brillo automático")
                Settings.System.putInt(
                    a.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    if (Sistema.brilloAuto(a)) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                )
                return false
            }
            "lectura" -> {
                if (!Consola.listo(a)) return abrir(a, Intent(Settings.ACTION_DISPLAY_SETTINGS))
                val nuevo = lectura != true
                lectura = nuevo
                Consola.enCola("settings put system screen_paper_mode_enabled " + if (nuevo) "1" else "0")
                return false
            }
            "nfc" -> return abrir(a, Intent(Settings.ACTION_NFC_SETTINGS))
            "sincronizar" -> {
                try {
                    ContentResolver.setMasterSyncAutomatically(!ContentResolver.getMasterSyncAutomatically())
                } catch (_: Exception) {
                    return abrir(a, Intent(Settings.ACTION_SYNC_SETTINGS))
                }
                return false
            }
            "puntoacceso" -> return abrir(a, Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"))
                || abrir(a, Intent(Settings.ACTION_WIRELESS_SETTINGS))
            "captura" -> return global(a, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "input keyevent 120", retraso = 700)
            "bloquear" -> return global(a, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "input keyevent 223")
            "recientes" -> return global(a, AccessibilityService.GLOBAL_ACTION_RECENTS, "input keyevent 187")
            "energia" -> return global(a, AccessibilityService.GLOBAL_ACTION_POWER_DIALOG, null)
            "escaner" -> return abrirApp(a, "com.xiaomi.scanner") || abrirApp(a, "com.google.ar.lens")
                || abrir(a, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            "grabar" -> return abrirApp(a, "com.miui.screenrecorder")
            "transmitir" -> return abrir(a, Intent(Settings.ACTION_CAST_SETTINGS))
            "wallet" -> return abrirApp(a, "com.google.android.apps.walletnfcrel")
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
                // La pantalla de inicio va dentro de Catapult: se abre su pantalla principal.
                return abrir(a, Intent(a, com.atajosbotones.app.ui.MainActivity::class.java))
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
    /**
     * Mantener pulsado un mosaico: su página en Ajustes, si la tiene (como en el panel del sistema). Los de otras
     * apps abren la pantalla de ajustes que declara su mosaico o, si no, la información de la app; los de Catapult,
     * su apartado de Catapult. Los que no tienen página no hacen nada.
     */
    fun mantener(a: Activity, id: String): Boolean {
        fun s(accion: String) = Intent(accion)
        val opciones: List<Intent> = when (id) {
            "wifi" -> listOf(s(Settings.ACTION_WIFI_SETTINGS))
            "bluetooth" -> listOf(s(Settings.ACTION_BLUETOOTH_SETTINGS))
            "datos" -> listOf(
                Intent().setClassName("com.android.phone", "com.android.phone.MobileNetworkSettings"),
                s(Settings.ACTION_DATA_ROAMING_SETTINGS), s(Settings.ACTION_WIRELESS_SETTINGS),
            )
            "nomolestar" -> listOf(s(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS), s(Settings.ACTION_SOUND_SETTINGS))
            "sonido", "vibrar", "silencio" -> listOf(s(Settings.ACTION_SOUND_SETTINGS))
            "rotacion" -> listOf(s("android.settings.AUTO_ROTATE_SETTINGS"), s(Settings.ACTION_DISPLAY_SETTINGS))
            "oscuro" -> listOf(s("android.settings.DARK_THEME_SETTINGS"), s(Settings.ACTION_DISPLAY_SETTINGS))
            "brilloauto" -> listOf(s(Settings.ACTION_DISPLAY_SETTINGS))
            "lectura" -> listOf(s(Settings.ACTION_NIGHT_DISPLAY_SETTINGS), s(Settings.ACTION_DISPLAY_SETTINGS))
            "avion" -> listOf(s(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            "ubicacion" -> listOf(s(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            "ahorro" -> listOf(s(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            "notificaciones" -> listOf(s("android.settings.NOTIFICATION_SETTINGS"), s("android.settings.ALL_APPS_NOTIFICATION_SETTINGS"))
            "nfc" -> listOf(s(Settings.ACTION_NFC_SETTINGS))
            "sincronizar" -> listOf(s(Settings.ACTION_SYNC_SETTINGS))
            "puntoacceso" -> listOf(
                Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
                s(Settings.ACTION_WIRELESS_SETTINGS),
            )
            "transmitir" -> listOf(s(Settings.ACTION_CAST_SETTINGS))
            "wallet" -> listOf(s(Settings.ACTION_NFC_PAYMENT_SETTINGS))
            "bloquear" -> listOf(s(Settings.ACTION_SECURITY_SETTINGS))
            "ajustes" -> listOf(s(Settings.ACTION_SETTINGS))
            "buscador" -> listOf(Intent(a, com.atajosbotones.app.buscador.AjustesActivity::class.java))
            "catapult" -> listOf(Intent(a, com.atajosbotones.app.ui.MainActivity::class.java))
            else -> if (id.startsWith("t:")) {
                val cn = ComponentName.unflattenFromString(id.removePrefix("t:")) ?: return false
                ajustesDeMosaico(a, cn)
            } else {
                emptyList()
            }
        }
        val pm = a.packageManager
        val i = opciones.firstOrNull { it.resolveActivity(pm) != null }
        if (i == null) {
            Toast.makeText(a, "Este no tiene página en Ajustes", Toast.LENGTH_SHORT).show()
            return false
        }
        return abrir(a, i)
    }

    /** La pantalla de ajustes de un mosaico de otra app (o de Catapult). */
    private fun ajustesDeMosaico(a: Activity, cn: ComponentName): List<Intent> {
        if (cn.packageName == a.packageName) {
            val principal = Intent(a, com.atajosbotones.app.ui.MainActivity::class.java)
            return listOf(
                when (cn.className.substringAfterLast('.')) {
                    "ModoTileService" -> principal.putExtra(com.atajosbotones.app.ui.MainActivity.EXTRA_ABRIR, com.atajosbotones.app.shh.ui.ShhDestinos.INICIO)
                    "Mosaico" -> Intent(a, com.atajosbotones.app.escudo.EscudoActivity::class.java)
                    "MosaicoDiablo" -> principal.putExtra(com.atajosbotones.app.ui.MainActivity.EXTRA_ABRIR, com.atajosbotones.app.diablo.ModoDiablo.DESTINO)
                    "SearchTileService" -> Intent(a, com.atajosbotones.app.buscador.AjustesActivity::class.java)
                    else -> principal
                },
            )
        }
        // Lo que hace el panel del sistema: la actividad QS_TILE_PREFERENCES de esa app.
        val propia = Intent(TileService.ACTION_QS_TILE_PREFERENCES).setPackage(cn.packageName)
            .putExtra(Intent.EXTRA_COMPONENT_NAME, cn)
        return listOf(
            propia,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + cn.packageName)),
        )
    }

    /**
     * Acciones del sistema (captura, bloquear, recientes): con el servicio de accesibilidad de Catapult o,
     * si no está, con Shizuku. Se cierra antes el centro de control y se espera a que se vaya.
     */
    private fun global(a: Activity, accion: Int, orden: String?, retraso: Long = 350): Boolean {
        val servicio = ServicioAtajos.instancia
        val h = Handler(Looper.getMainLooper())
        when {
            servicio != null -> h.postDelayed({ servicio.performGlobalAction(accion) }, retraso)
            orden != null && Consola.listo(a) -> h.postDelayed({ Consola.enCola(orden) }, retraso)
            else -> {
                Toast.makeText(a, "Hace falta la accesibilidad de Catapult o Shizuku", Toast.LENGTH_LONG).show()
                return false
            }
        }
        return true
    }

    private fun abrirApp(a: Activity, paquete: String): Boolean {
        val i = a.packageManager.getLaunchIntentForPackage(paquete) ?: return false
        return abrir(a, i)
    }

    /**
     * El mosaico de otra app: con Shizuku se pulsa como desde el panel del sistema (`cmd statusbar
     * click-tile`). Si no está puesto en el panel de HyperOS, se pone un momento, se pulsa y se vuelve a
     * quitar (el panel del sistema queda como estaba). Sin Shizuku, se abre la app.
     */
    private fun tocarExterno(a: Activity, id: String): Boolean {
        val cn = ComponentName.unflattenFromString(id.removePrefix("t:")) ?: return false
        tocarPropio(a, cn)?.let { return it }
        if (!Consola.listo(a)) {
            Toast.makeText(a, "Los mosaicos de otras apps necesitan Shizuku", Toast.LENGTH_SHORT).show()
            return abrirApp(a, cn.packageName)
        }
        val c = cn.flattenToShortString()
        val spec = "custom($c)"
        Consola.enCola(
            "if settings get secure sysui_qs_tiles | grep -qF '$spec'; then cmd statusbar click-tile $c; " +
                "else cmd statusbar add-tile $c; sleep 1.5; cmd statusbar click-tile $c; " +
                "setsid sh -c 'sleep 6; cmd statusbar remove-tile $c' >/dev/null 2>&1 & fi",
        )
        // Casi todos abren algo (una app o un diálogo): se cierra el centro de control.
        return true
    }

    /**
     * Los mosaicos de la propia Catapult hacen lo mismo que su `onClick`, pero directamente: con `click-tile`
     * HyperOS no hace nada si el mosaico no está en su propio panel (`isBound: false`, visto en el Redmi).
     * null: no es de Catapult (o no se sabe hacer aquí) y va por `click-tile`.
     */
    private fun tocarPropio(a: Activity, cn: ComponentName): Boolean? {
        if (cn.packageName != a.packageName) return null
        val app = a.applicationContext
        return when (val clase = cn.className.substringAfterLast('.')) {
            "ModoTileService" -> {
                (app as com.atajosbotones.app.AtajosApp).alcance.launch { com.atajosbotones.app.shh.logica.ControlModo.alternar(app) }
                false
            }
            "Mosaico" -> {
                val escudo = Intent(a, com.atajosbotones.app.escudo.EscudoActivity::class.java)
                when {
                    com.atajosbotones.app.escudo.EscudoVpn.activo -> com.atajosbotones.app.escudo.EscudoVpn.parar(app)
                    // Hay que conceder el permiso de VPN desde una pantalla.
                    android.net.VpnService.prepare(a) != null -> return abrir(a, escudo)
                    else -> try {
                        com.atajosbotones.app.escudo.EscudoVpn.iniciar(app)
                    } catch (_: Exception) {
                        return abrir(a, escudo)
                    }
                }
                false
            }
            "MosaicoDiablo" -> {
                val e = com.atajosbotones.app.diablo.ModoDiablo.estado.value
                when {
                    e.trabajando -> false
                    !e.activo && !Consola.listo(a) -> abrir(
                        a,
                        Intent(a, com.atajosbotones.app.ui.MainActivity::class.java)
                            .putExtra(com.atajosbotones.app.ui.MainActivity.EXTRA_ABRIR, com.atajosbotones.app.diablo.ModoDiablo.DESTINO),
                    )
                    else -> {
                        com.atajosbotones.app.diablo.ModoDiablo.alternar(app)
                        false
                    }
                }
            }
            "SearchTileService" -> abrir(a, Intent(a, com.atajosbotones.app.buscador.SearchActivity::class.java))
            "TileAtajo1", "TileAtajo2", "TileAtajo3" -> {
                val indice = clase.last() - '1'
                (app as com.atajosbotones.app.AtajosApp).alcance.launch {
                    val mapeo = (app as com.atajosbotones.app.AtajosApp).preferencias.tileAsignado(indice)
                    val i = if (mapeo != null) com.atajosbotones.app.ui.EjecutarActivity.intent(app, mapeo)
                    else Intent(app, com.atajosbotones.app.ui.MainActivity::class.java)
                        .putExtra(com.atajosbotones.app.ui.MainActivity.EXTRA_ABRIR, com.atajosbotones.app.ui.MainActivity.DESTINO_AJUSTES)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        try {
                            a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {
                        }
                    }
                }
                true
            }
            else -> null
        }
    }

    fun pedirNoMolestar(a: Activity): Boolean {
        Toast.makeText(a, "Permite a Catapult el acceso a «No molestar»", Toast.LENGTH_LONG).show()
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
