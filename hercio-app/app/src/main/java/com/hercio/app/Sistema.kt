package com.hercio.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Permisos, pantallas de Ajustes y notificaciones. */
object Sistema {
    private const val CANAL_SERVICIO = "servicio"
    private const val CANAL_AVISOS = "avisos"
    const val ID_SERVICIO = 1
    private const val ID_PARADO = 2

    const val COMANDO_ADB =
        "adb shell pm grant com.hercio.app android.permission.WRITE_SECURE_SETTINGS"

    fun crearCanales(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_SERVICIO, "Hercio activo", NotificationManager.IMPORTANCE_MIN),
                NotificationChannel(CANAL_AVISOS, "Avisos de Hercio", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    private fun abrirApp(c: Context) = PendingIntent.getActivity(
        c,
        0,
        Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun notificacionServicio(c: Context): Notification =
        NotificationCompat.Builder(c, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle("Hercio está activo")
            .setContentText("Cambia la tasa de refresco según la app abierta")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(abrirApp(c))
            .build()

    @SuppressLint("MissingPermission")
    private fun avisarParado(c: Context) {
        if (!notificacionesPermitidas(c)) return
        NotificationManagerCompat.from(c).notify(
            ID_PARADO,
            NotificationCompat.Builder(c, CANAL_AVISOS)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle("Hercio se ha parado")
                .setContentText("Toca para volver a activarlo")
                .setAutoCancel(true)
                .setContentIntent(abrirApp(c))
                .build(),
        )
    }

    fun quitarAvisoParado(c: Context) = NotificationManagerCompat.from(c).cancel(ID_PARADO)

    // ----- Permisos -----

    fun accesibilidadActivada(c: Context): Boolean {
        val nuestro = ComponentName(c, ServicioRefresco::class.java)
        val activos = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        return activos.split(':').any { ComponentName.unflattenFromString(it) == nuestro }
    }

    fun notificacionesPermitidas(c: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(c).areNotificationsEnabled()

    fun sinOptimizacionBateria(c: Context) =
        c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)

    /** Permiso que solo se puede conceder por ADB; con él la app se reactiva sola. */
    fun permisoAdb(c: Context) =
        ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    val esXiaomi: Boolean
        get() = listOf(Build.MANUFACTURER, Build.BRAND).any {
            it.equals("Xiaomi", true) || it.equals("Redmi", true) || it.equals("POCO", true)
        }

    // ----- Vigilante: HyperOS cierra a menudo el servicio de accesibilidad -----

    private const val PREFS = "vigilante"
    private const val DESEADO = "deseado"

    fun marcarDeseado(c: Context, valor: Boolean) =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DESEADO, valor).apply()

    private fun deseado(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DESEADO, false)

    /** Quita y vuelve a poner el servicio en la lista de Ajustes para que Android lo arranque. */
    fun reactivar(c: Context): Boolean {
        if (!permisoAdb(c)) return false
        return try {
            val resolver = c.contentResolver
            val nuestro = ComponentName(c, ServicioRefresco::class.java)
            val otros = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty()
                .split(':')
                .filter { it.isNotBlank() && ComponentName.unflattenFromString(it) != nuestro }
            Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, otros.joinToString(":"))
            Settings.Secure.putString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                (otros + nuestro.flattenToString()).joinToString(":"),
            )
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Si el servicio debería estar funcionando y no lo está, lo reactiva o avisa. */
    fun comprobar(c: Context) {
        if (!deseado(c)) return
        if (ServicioRefresco.instancia != null) {
            quitarAvisoParado(c)
            return
        }
        if (!reactivar(c)) avisarParado(c)
    }

    /** Comprobación cada ~15 minutos (sin despertar el móvil a propósito). */
    fun programarVigilante(c: Context) {
        val pendiente = PendingIntent.getBroadcast(
            c,
            7_001,
            Intent(c, ReceptorVigilante::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        c.getSystemService(AlarmManager::class.java).setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            pendiente,
        )
    }

    // ----- Pantallas de Ajustes -----

    private fun infoApp(c: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    fun intentsAccesibilidad(c: Context): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= 33) {
            add(
                Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra(Intent.EXTRA_COMPONENT_NAME, ComponentName(c, ServicioRefresco::class.java).flattenToString()),
            )
        }
        add(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun intentsInfoApp(c: Context) = listOf(infoApp(c))

    @SuppressLint("BatteryLife")
    fun intentsBateria(c: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    fun intentsInicioAutomatico(c: Context): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ),
        infoApp(c),
    )

    fun intentsAhorroXiaomi(c: Context): List<Intent> = listOf(
        Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .putExtra("package_name", c.packageName)
            .putExtra("package_label", "Hercio"),
        infoApp(c),
    )

    fun intentsNotificaciones(c: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName),
        infoApp(c),
    )

    fun intentsPantalla(): List<Intent> = listOf(
        Intent(Settings.ACTION_DISPLAY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    /** Abre el primer intent que funcione. */
    fun abrir(c: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
        return false
    }
}
