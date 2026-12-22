package com.atajosbotones.app.logica

import android.Manifest
import com.atajosbotones.app.diablo.Consola
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.atajosbotones.app.servicio.ReceptorVigilante
import com.atajosbotones.app.servicio.ServicioAtajos

/**
 * Vigila que el servicio de accesibilidad siga funcionando.
 *
 * En HyperOS/MIUI el sistema cierra a menudo las apps en segundo plano. Si cierra la de Clic
 * Clac (o la «fuerza a detenerse»), Android deja el servicio de accesibilidad parado o lo
 * desactiva, y no lo vuelve a arrancar hasta que se apaga y se enciende a mano.
 */
object Vigilante {
    enum class Estado { FUNCIONANDO, DESACTIVADO, DETENIDO }

    private const val PREFS = "vigilante"
    private const val DESEADO = "servicio_deseado"
    /**
     * Cada 10 minutos. Con el móvil en reposo (Doze), Android solo deja despertar a una app con una
     * alarma «permitida en reposo» cada ~9 minutos, así que no tiene sentido bajar de aquí.
     */
    private const val INTERVALO_MS = 10 * 60 * 1000L

    private fun prefs(contexto: Context) = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** El usuario quiere el servicio encendido (se ha conectado alguna vez y no lo ha apagado él). */
    fun deseado(contexto: Context) = prefs(contexto).getBoolean(DESEADO, false)

    fun marcarDeseado(contexto: Context, valor: Boolean) = prefs(contexto).edit().putBoolean(DESEADO, valor).apply()

    fun estado(contexto: Context): Estado = when {
        ServicioAtajos.instancia != null -> Estado.FUNCIONANDO
        !Permisos.accesibilidad(contexto) -> Estado.DESACTIVADO
        else -> Estado.DETENIDO
    }

    /** Permiso que solo se puede conceder una vez por ADB; con él la app se reactiva sola. */
    fun puedeReactivarSola(contexto: Context) =
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Si falta el permiso de ADB (por ejemplo, tras reinstalar Catapult) y Shizuku está en marcha,
     * Catapult se lo concede a sí mismo: ya no hace falta el PC. Bloquea un momento. Devuelve si lo tiene.
     */
    fun concederPermisoConShizuku(contexto: Context): Boolean {
        if (puedeReactivarSola(contexto)) return true
        if (!Consola.listo(contexto)) return false
        try {
            Consola.ejecutar("pm grant ${contexto.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}")
        } catch (_: Throwable) {
        }
        return puedeReactivarSola(contexto)
    }

    /** Quita y vuelve a poner el servicio en la lista de Ajustes, para que Android lo arranque. */
    fun reactivar(contexto: Context): Boolean {
        if (!concederPermisoConShizuku(contexto)) return false
        return try {
            val resolver = contexto.contentResolver
            val nuestro = ComponentName(contexto, ServicioAtajos::class.java)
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

    /**
     * Comprueba el servicio y, si se ha parado, intenta reactivarlo o avisa con una notificación.
     * Si funciona, vuelve a poner la notificación fija por si el sistema o el usuario la han quitado.
     */
    fun comprobar(contexto: Context) {
        // Sin servicio no hay gestos de Catapult: que no se queden ocultos los botones del sistema.
        try {
            com.atajosbotones.app.lanzadera.GestosNavegacion.revisarSinServicio(contexto)
        } catch (_: Throwable) {
        }
        com.atajosbotones.app.escudo.EscudoVpn.recuperar(contexto)
        if (!deseado(contexto)) return
        when (estado(contexto)) {
            Estado.FUNCIONANDO -> {
                Avisos.quitarServicioDetenido(contexto)
                ServicioAtajos.instancia?.refrescarPrimerPlano()
            }
            Estado.DESACTIVADO, Estado.DETENIDO ->
                if (!reactivar(contexto)) Avisos.servicioDetenido(contexto)
        }
    }

    /**
     * Comprobación cada 10 minutos, también con la pantalla apagada: alarma que despierta el móvil y
     * funciona en reposo. Es de un solo disparo y [ReceptorVigilante] programa la siguiente; así
     * Android no la agrupa ni la retrasa como hace con las alarmas repetitivas.
     * Exacta si la app tiene «Alarmas y recordatorios»; si no, casi exacta (unos minutos de margen).
     */
    fun programar(contexto: Context) {
        val pendiente = PendingIntent.getBroadcast(
            contexto,
            7_001,
            Intent(contexto, ReceptorVigilante::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val alarmas = contexto.getSystemService(AlarmManager::class.java)
        val cuando = SystemClock.elapsedRealtime() + INTERVALO_MS
        try {
            if (Permisos.alarmasExactas(contexto)) {
                alarmas.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, cuando, pendiente)
            } else {
                alarmas.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, cuando, pendiente)
            }
        } catch (_: SecurityException) {
            // El permiso de alarmas exactas se ha retirado justo ahora.
            alarmas.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, cuando, pendiente)
        }
    }
}

/** Guarda el último error que cerró la app, para poder verlo en Ajustes. */
object RegistroErrores {
    private const val PREFS = "errores"

    fun instalar(contexto: Context) {
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            guardar(contexto, error, fatal = true)
            anterior?.uncaughtException(hilo, error)
        }
    }

    fun guardar(contexto: Context, error: Throwable, fatal: Boolean) {
        try {
            contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("cuando", System.currentTimeMillis())
                .putBoolean("fatal", fatal)
                .putString("traza", error.stackTraceToString().take(4_000))
                .commit()
        } catch (_: Exception) {
        }
    }

    /** (momento, ¿cerró la app?, traza) del último error, o null. */
    fun ultimo(contexto: Context): Triple<Long, Boolean, String>? {
        val p = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val traza = p.getString("traza", null) ?: return null
        return Triple(p.getLong("cuando", 0L), p.getBoolean("fatal", false), traza)
    }

    fun borrar(contexto: Context) = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
}
