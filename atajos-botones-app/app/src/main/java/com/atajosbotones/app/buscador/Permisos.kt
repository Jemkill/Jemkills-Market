package com.atajosbotones.app.buscador

import com.atajosbotones.app.R

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** Comprobaciones de permisos e intents que llevan directamente a cada pantalla del sistema. */
object Permisos {

    /**
     * El servicio de accesibilidad de Catapult, por su nombre y no por la clase: así esta carpeta compila
     * también en Lanzadera, que no lo lleva (ahí nunca está activo).
     */
    private fun servicio(c: Context) = ComponentName(c.packageName, "com.atajosbotones.app.servicio.ServicioAtajos")

    val esXiaomi: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.equals("Xiaomi", true) || it.equals("Redmi", true) || it.equals("POCO", true)
        }

    fun servicioActivo(c: Context): Boolean {
        val nuestro = servicio(c)
        val activos = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return activos.split(':').any { ComponentName.unflattenFromString(it) == nuestro }
    }

    fun sinOptimizacionBateria(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** null si el sistema no deja saberlo. */
    fun esAsistente(c: Context): Boolean? = try {
        val v = Settings.Secure.getString(c.contentResolver, "assistant")
            ?: Settings.Secure.getString(c.contentResolver, "voice_interaction_service")
        v?.contains(c.packageName)
    } catch (_: Exception) {
        null
    }

    // ----- Intents -----

    fun intentInfoApp(c: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    fun intentsAccesibilidad(c: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= 33) {
            // Lleva directamente a la ficha de nuestro servicio (Android 13+).
            add(
                Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME, servicio(c).flattenToString()),
            )
        }
        // Resalta nuestro servicio en la lista de accesibilidad.
        val clave = servicio(c).flattenToString()
        add(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .putExtra(":settings:fragment_args_key", clave)
                .putExtra(":settings:show_fragment_args", android.os.Bundle().apply { putString(":settings:fragment_args_key", clave) }),
        )
    }

    fun intentsArchivos(c: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${c.packageName}")))
            add(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
        add(intentInfoApp(c))
    }

    fun intentsAsistente(): List<Intent> = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    @SuppressLint("BatteryLife")
    fun intentsOptimizacionBateria(c: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    fun intentsInicioAutomatico(c: Context): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ),
        intentInfoApp(c),
    )

    fun intentsAhorroBateriaXiaomi(c: Context): List<Intent> = listOf(
        Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .putExtra("package_name", c.packageName)
            .putExtra("package_label", "Buscador"),
        intentInfoApp(c),
    )

    /** «Otros permisos» de Xiaomi: ventanas emergentes en segundo plano. */
    fun intentsOtrosPermisosXiaomi(c: Context): List<Intent> = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", c.packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")
            .putExtra("extra_pkgname", c.packageName),
        intentInfoApp(c),
    )

    /** Ajustes de la pantalla de inicio de HyperOS (cajón de apps, gestos del launcher). */
    fun intentsLauncherXiaomi(): List<Intent> = listOf(
        Intent().setComponent(ComponentName("com.miui.home", "com.miui.home.settings.HomeSettingsActivity")),
        Intent().setComponent(ComponentName("com.miui.home", "com.miui.home.launcher.setting.HomeSettingsActivity")),
        Intent(Settings.ACTION_HOME_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    /** Pide al sistema añadir el mosaico de ajustes rápidos (Android 13+). */
    fun pedirMosaico(c: Context, alTerminar: (Boolean) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val sbm = c.getSystemService(StatusBarManager::class.java) ?: return false
        return try {
            sbm.requestAddTileService(
                ComponentName(c, SearchTileService::class.java),
                "Buscador",
                Icon.createWithResource(c, R.drawable.ic_lupa),
                c.mainExecutor,
            ) { codigo -> alTerminar(codigo == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || codigo == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Abre el primer intent que funcione. */
    fun abrir(c: Context, intents: List<Intent>, nuevaTarea: Boolean = true): Boolean {
        for (intent in intents) {
            try {
                c.startActivity(if (nuevaTarea) Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        return false
    }
}
