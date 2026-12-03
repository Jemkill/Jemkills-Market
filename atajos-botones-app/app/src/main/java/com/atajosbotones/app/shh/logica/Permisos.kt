package com.atajosbotones.app.shh.logica

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService

object Permisos {
    fun contactos(contexto: Context) =
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun notificaciones(contexto: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(contexto).areNotificationsEnabled()
        }

    fun accesoNotificaciones(contexto: Context) =
        NotificationManagerCompat.getEnabledListenerPackages(contexto).contains(contexto.packageName)

    private fun roles(contexto: Context) = contexto.getSystemService(RoleManager::class.java)

    fun rolLlamadasDisponible(contexto: Context) =
        roles(contexto)?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true

    fun rolLlamadas(contexto: Context) =
        roles(contexto)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true

    fun intentRolLlamadas(contexto: Context): Intent? =
        roles(contexto)?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)

    fun alarmasExactas(contexto: Context) = Programador.puedeAlarmasExactas(contexto)

    val necesitaAlarmasExactas get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val esXiaomi: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.equals("Xiaomi", true) || it.equals("Redmi", true) || it.equals("POCO", true)
        }

    /** Lo imprescindible para que el modo funcione con mensajes. */
    fun basicosConcedidos(contexto: Context) = contactos(contexto) && accesoNotificaciones(contexto)

    // ----- Intents a pantallas del sistema -----

    fun intentsAccesoNotificaciones(contexto: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(contexto, FiltroNotificacionesService::class.java).flattenToString(),
                ),
            )
        }
        add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    fun intentsAlarmas(contexto: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${contexto.packageName}")))
        }
        add(intentInfoApp(contexto))
    }

    fun intentInfoApp(contexto: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${contexto.packageName}"))

    fun intentsNotificacionesApp(contexto: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, contexto.packageName),
        intentInfoApp(contexto),
    )

    fun intentsInicioAutomatico(contexto: Context): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ),
        intentInfoApp(contexto),
    )

    fun intentsBateria(contexto: Context): List<Intent> = listOf(
        Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .putExtra("package_name", contexto.packageName)
            .putExtra("package_label", "Clic Clac"),
        intentInfoApp(contexto),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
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
