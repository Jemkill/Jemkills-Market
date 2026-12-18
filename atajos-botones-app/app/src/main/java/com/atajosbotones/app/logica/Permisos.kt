package com.atajosbotones.app.logica

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.datos.Condicion
import com.atajosbotones.app.datos.DisparadorRutina
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.todos
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.atajosbotones.app.servicio.ServicioAtajos

/** Permisos que pueden necesitar las rutinas y los atajos. */
enum class Requisito(val titulo: String, val detalle: String) {
    ACCESIBILIDAD(
        "Servicio de accesibilidad",
        "Para los disparadores de Wi-Fi, batería y apps, y para abrir apps desde segundo plano.",
    ),
    UBICACION("Ubicación", "Para saber el nombre de la red Wi-Fi y usar tu ubicación actual."),
    UBICACION_SIEMPRE(
        "Ubicación «Permitir todo el tiempo»",
        "Para detectar cuándo llegas o sales de un lugar aunque no uses la app.",
    ),
    BLUETOOTH("Dispositivos cercanos", "Para saber qué dispositivo Bluetooth se conecta."),
    NOTIFICACIONES("Notificaciones", "Para los avisos, las preguntas y los menús."),
    ALARMAS("Alarmas y recordatorios", "Para ejecutar las rutinas a la hora exacta."),
    AJUSTES_SISTEMA("Modificar ajustes del sistema", "Para cambiar el brillo."),
    NO_MOLESTAR("Acceso a «No molestar»", "Para activar No molestar o poner el móvil en silencio."),
}

object Permisos {
    /** El servicio de accesibilidad está activado en Ajustes. */
    fun accesibilidad(contexto: Context): Boolean {
        val nuestro = ComponentName(contexto, ServicioAtajos::class.java)
        val activos = Settings.Secure.getString(
            contexto.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return activos.split(':').any { ComponentName.unflattenFromString(it) == nuestro }
    }

    fun noMolestar(contexto: Context) =
        contexto.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun sinOptimizacionBateria(contexto: Context) =
        contexto.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(contexto.packageName)

    private fun concedido(contexto: Context, permiso: String) =
        ContextCompat.checkSelfPermission(contexto, permiso) == PackageManager.PERMISSION_GRANTED

    fun ubicacion(contexto: Context) = concedido(contexto, Manifest.permission.ACCESS_FINE_LOCATION)

    fun ubicacionSiempre(contexto: Context) =
        ubicacion(contexto) && concedido(contexto, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    fun bluetooth(contexto: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || concedido(contexto, Manifest.permission.BLUETOOTH_CONNECT)

    fun notificaciones(contexto: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || concedido(contexto, Manifest.permission.POST_NOTIFICATIONS)) &&
            NotificationManagerCompat.from(contexto).areNotificationsEnabled()

    fun alarmasExactas(contexto: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            contexto.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun ajustesSistema(contexto: Context) = Settings.System.canWrite(contexto)

    fun concedido(contexto: Context, r: Requisito): Boolean = when (r) {
        Requisito.ACCESIBILIDAD -> accesibilidad(contexto)
        Requisito.UBICACION -> ubicacion(contexto)
        Requisito.UBICACION_SIEMPRE -> ubicacionSiempre(contexto)
        Requisito.BLUETOOTH -> bluetooth(contexto)
        Requisito.NOTIFICACIONES -> notificaciones(contexto)
        Requisito.ALARMAS -> alarmasExactas(contexto)
        Requisito.AJUSTES_SISTEMA -> ajustesSistema(contexto)
        Requisito.NO_MOLESTAR -> noMolestar(contexto)
    }

    /** Qué permisos necesita una rutina o un atajo según su disparador y sus pasos. */
    fun requisitos(disparador: DisparadorRutina?, pasos: List<Paso>, avisos: Boolean): List<Requisito> {
        val r = linkedSetOf<Requisito>()
        when (disparador) {
            is DisparadorRutina.Zona -> r += Requisito.UBICACION_SIEMPRE
            is DisparadorRutina.Wifi -> {
                r += Requisito.ACCESIBILIDAD
                if (disparador.ssid != null) r += Requisito.UBICACION
            }
            is DisparadorRutina.Bluetooth -> r += Requisito.BLUETOOTH
            is DisparadorRutina.Horario -> r += Requisito.ALARMAS
            is DisparadorRutina.BateriaBaja, is DisparadorRutina.App, is DisparadorRutina.Auriculares,
            is DisparadorRutina.Notificacion -> r += Requisito.ACCESIBILIDAD
            is DisparadorRutina.Cargador, null -> Unit
        }
        val todos = pasos.todos()
        if (avisos || todos.any { it is Paso.Notificacion || it is Paso.Confirmar || it is Paso.Menu }) {
            r += Requisito.NOTIFICACIONES
        }
        if (disparador != null && todos.any { it.abrePantalla || it is Paso.Sistema }) r += Requisito.ACCESIBILIDAD
        if (todos.any { it is Paso.Brillo || it is Paso.Rotacion }) r += Requisito.AJUSTES_SISTEMA
        if (todos.any { it is Paso.NoMolestar || it is Paso.Sonido }) r += Requisito.NO_MOLESTAR
        todos.filterIsInstance<Paso.Si>().forEach { si ->
            val c = si.condicion
            if (c is Condicion.Wifi && c.ssid != null) r += Requisito.UBICACION
            if (c is Condicion.Bluetooth) r += Requisito.BLUETOOTH
        }
        return r.toList()
    }

    fun intentsAlarmas(contexto: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${contexto.packageName}")))
        }
        add(intentInfoApp(contexto))
    }

    fun intentsAjustesSistema(contexto: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${contexto.packageName}")),
        intentInfoApp(contexto),
    )

    fun intentsNotificacionesApp(contexto: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName),
        intentInfoApp(contexto),
    )

    val esXiaomi: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.equals("Xiaomi", true) || it.equals("Redmi", true) || it.equals("POCO", true)
        }

    // ----- Intents a pantallas del sistema -----

    fun intentInfoApp(contexto: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${contexto.packageName}"))

    fun intentsAccesibilidad(contexto: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= 33) {
            // Lleva directamente a la ficha de nuestro servicio (Android 13+).
            add(
                Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(
                        Intent.EXTRA_COMPONENT_NAME,
                        ComponentName(contexto, ServicioAtajos::class.java).flattenToString(),
                    ),
            )
        }
        add(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun intentsNoMolestar(): List<Intent> = listOf(
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    @SuppressLint("BatteryLife")
    fun intentsOptimizacionBateria(contexto: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${contexto.packageName}")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    fun intentsInicioAutomatico(contexto: Context): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ),
        intentInfoApp(contexto),
    )

    fun intentsAhorroBateriaXiaomi(contexto: Context): List<Intent> = listOf(
        Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .putExtra("package_name", contexto.packageName)
            .putExtra("package_label", "Catapult"),
        intentInfoApp(contexto),
    )

    /** «Otros permisos» de Xiaomi: ventanas emergentes en segundo plano y pantalla de bloqueo. */
    fun intentsOtrosPermisosXiaomi(contexto: Context): List<Intent> = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", contexto.packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
            .putExtra("extra_pkgname", contexto.packageName),
        intentInfoApp(contexto),
    )

    fun intentsGestosXiaomi(): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName("com.android.settings", "com.android.settings.Settings\$KeyShortcutSettingsFragmentActivity"),
        ),
        Intent(Settings.ACTION_SETTINGS),
    )

    /** Abre el primer intent que funcione. */
    fun abrir(contexto: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                contexto.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        return false
    }
}
