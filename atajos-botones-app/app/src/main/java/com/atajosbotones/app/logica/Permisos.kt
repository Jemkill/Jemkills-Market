package com.atajosbotones.app.logica

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.atajosbotones.app.servicio.ServicioAtajos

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
            .putExtra("package_label", "Atajos de botones"),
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
