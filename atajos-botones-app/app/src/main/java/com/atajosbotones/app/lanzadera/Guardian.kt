package com.atajosbotones.app.lanzadera

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.servicio.ServicioAtajos
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService

/**
 * Vigilante de permisos, como el de Catapult: HyperOS a veces le quita a un launcher que no es el suyo
 * permisos especiales (modificar ajustes, «No molestar», widgets) o incluso lo deja de usar como pantalla
 * de inicio. Cada 15 minutos, al encender el móvil, al volver a la pantalla de inicio y en cuanto Shizuku
 * conecta, Lanzadera mira qué le falta y se lo vuelve a dar con los permisos de ADB.
 *
 * Sin Shizuku, si tiene WRITE_SECURE_SETTINGS (se concede una vez por ADB) recupera al menos el acceso a
 * «No molestar», que es un ajuste protegido.
 */
object Guardian {
    private const val CADA = 15 * 60_000L
    private const val NO_ANTES = 2 * 60_000L

    @Volatile
    private var ultima = 0L

    /** Se pide en la pantalla de inicio y al arrancar: sin repetir más de una vez cada 2 minutos. */
    fun revisarSiToca(c: Context) {
        if (SystemClock.elapsedRealtime() - ultima < NO_ANTES) return
        revisar(c)
    }

    /** Mira qué falta y lo concede (en segundo plano). */
    fun revisar(c: Context, alTerminar: ((Int) -> Unit)? = null) {
        ultima = SystemClock.elapsedRealtime()
        val app = c.applicationContext
        anotarSiEsInicio(app)
        if (!Consola.listo(app)) {
            sinShizuku(app)
            alTerminar?.let { f -> Consola.enPrincipal { f(0) } }
            return
        }
        val ordenes = ordenes(app)
        if (ordenes.isEmpty()) {
            alTerminar?.let { f -> Consola.enPrincipal { f(0) } }
            return
        }
        Consola.enCola(ordenes.joinToString("; ")) { alTerminar?.invoke(ordenes.size) }
    }

    /** Las órdenes que hacen falta ahora mismo (vacía si no falta nada). */
    private fun ordenes(c: Context): List<String> {
        val p = c.packageName
        val o = mutableListOf<String>()
        if (c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            o.add("pm grant $p android.permission.WRITE_SECURE_SETTINGS")
        }
        if (!Settings.System.canWrite(c)) o.add("appops set $p WRITE_SETTINGS allow")
        // Lo que antes había que hacer a mano en un móvil nuevo: la accesibilidad (botones, rutinas, la franja
        // de los paneles), el acceso a las notificaciones (Shh, LED, el panel de notificaciones) y avisar.
        if (!accesibilidadActiva(c)) {
            val lista = (Settings.Secure.getString(c.contentResolver, ACCESIBILIDAD).orEmpty().split(':')
                .filter { it.isNotBlank() } + servicioAccesibilidad(c)).distinct().joinToString(":")
            o.add("settings put secure $ACCESIBILIDAD '$lista'")
            o.add("settings put secure accessibility_enabled 1")
        }
        if (Funciones.extras && !lectorActivo(c)) o.add("cmd notification allow_listener ${lector(c)}")
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            o.add("pm grant $p android.permission.POST_NOTIFICATIONS")
        }
        if (Ajustes.b(c, Ajustes.SIN_ISLA) && Isla.protocolo(c) != "0") o.add(Isla.APAGAR)
        if (c.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted != true) {
            o.add("cmd notification allow_dnd $p")
        }
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            o.add("pm grant $p android.permission.READ_CONTACTS")
        }
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) o.add("appops set $p MANAGE_EXTERNAL_STORAGE allow")
        if (c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(p) != true) {
            o.add("dumpsys deviceidle whitelist +$p >/dev/null")
            o.add("appops set $p RUN_ANY_IN_BACKGROUND allow")
        }
        // Widgets sin preguntar (no hay forma de saber si ya lo tiene: la orden es barata y no molesta).
        if (!widgetsConcedidos) {
            o.add("appwidget grantbind --package $p --user 0 >/dev/null")
            widgetsConcedidos = true
        }
        if (debeRecuperarInicio(c)) o.add("cmd role add-role-holder --user 0 android.app.role.HOME $p")
        return o
    }

    @Volatile
    private var widgetsConcedidos = false

    private const val ACCESIBILIDAD = "enabled_accessibility_services"

    private fun servicioAccesibilidad(c: Context) = c.packageName + "/" + ServicioAtajos::class.java.name

    private fun lector(c: Context) = c.packageName + "/" + FiltroNotificacionesService::class.java.name

    fun accesibilidadActiva(c: Context): Boolean =
        Settings.Secure.getString(c.contentResolver, ACCESIBILIDAD).orEmpty().split(':').any {
            it.equals(servicioAccesibilidad(c), ignoreCase = true) ||
                it.equals(c.packageName + "/" + ServicioAtajos::class.java.name.removePrefix("com.atajosbotones.app"), ignoreCase = true)
        }

    fun lectorActivo(c: Context): Boolean =
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

    /** Sin Shizuku: con WRITE_SECURE_SETTINGS se recupera el acceso a «No molestar» escribiendo su ajuste. */
    private fun sinShizuku(c: Context) {
        if (c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted) return
        try {
            val clave = "enabled_notification_policy_access_packages"
            val actual = Settings.Secure.getString(c.contentResolver, clave).orEmpty()
            if (actual.split(':').none { it == c.packageName }) {
                Settings.Secure.putString(c.contentResolver, clave, if (actual.isEmpty()) c.packageName else "$actual:${c.packageName}")
            }
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ pantalla de inicio

    fun esInicio(c: Context): Boolean = try {
        c.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } catch (_: Exception) {
        false
    }

    /** Se apunta que el usuario eligió Lanzadera, para saber si luego se la ha quitado el sistema. */
    private fun anotarSiEsInicio(c: Context) {
        if (esInicio(c) && !Ajustes.b(c, Ajustes.ERA_INICIO)) Ajustes.sp(c).edit().putBoolean(Ajustes.ERA_INICIO, true).apply()
    }

    private fun debeRecuperarInicio(c: Context) =
        Ajustes.b(c, Ajustes.MANTENER_INICIO) && Ajustes.b(c, Ajustes.ERA_INICIO) && !esInicio(c)

    /** Al elegir otro launcher a propósito desde los ajustes de Lanzadera. */
    fun olvidarInicio(c: Context) = Ajustes.sp(c).edit().putBoolean(Ajustes.ERA_INICIO, false).apply()

    // ------------------------------------------------------------------ programación

    fun programar(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            c,
            0,
            Intent(c, ReceptorGuardian::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Inexacta: no necesita permiso de alarmas exactas y Android la junta con otras (gasta menos).
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + CADA, CADA, pi)
    }

    /** Qué tiene ahora y qué no, para la pantalla de ajustes. */
    fun resumen(c: Context): List<Pair<String, Boolean>> = listOf(
        "Modificar ajustes del sistema (brillo, girar)" to Settings.System.canWrite(c),
        "Acceso a «No molestar»" to (c.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true),
        "Ajustes protegidos (WRITE_SECURE_SETTINGS)" to
            (c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED),
        "Contactos (Buscador)" to (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED),
        "Archivos (Buscador)" to (Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()),
        "Sin restricciones de batería" to
            (c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true),
        "Pantalla de inicio predeterminada" to esInicio(c),
        "Accesibilidad de Catapult" to accesibilidadActiva(c),
    ) + (if (Funciones.extras) listOf("Acceso a las notificaciones" to lectorActivo(c)) else emptyList()) + listOf(
        "Mandar notificaciones" to (Build.VERSION.SDK_INT < 33 ||
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED),
    )
}

/** La alarma del vigilante, el encendido del móvil y las actualizaciones de Lanzadera. */
class ReceptorGuardian : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED || i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Guardian.programar(c)
        Guardian.revisar(c)
    }
}

/**
 * Bloquea el panel del sistema (notificaciones y centro de control de HyperOS) mientras se ve la pantalla
 * de inicio, para que deslizar hacia abajo abra solo el de Lanzadera. Es la orden
 * `cmd statusbar send-disable-flag`, que solo puede dar el usuario shell: hace falta Shizuku.
 * Al salir de la pantalla de inicio (abrir una app, apagar la pantalla) se quita siempre.
 */
object Bloqueo {
    @Volatile
    var enInicio = false
        private set

    @Volatile
    var puesto = false
        private set

    private const val PONER = "cmd statusbar send-disable-flag statusbar-expansion"
    private const val QUITAR = "cmd statusbar send-disable-flag none"

    private fun quiere(c: Context) = Ajustes.b(c, Ajustes.BLOQUEAR_PANEL) && Consola.listo(c)

    fun entrar(c: Context) {
        enInicio = true
        if (puesto || !quiere(c)) return
        puesto = true
        Consola.enCola(PONER)
    }

    /** Vuelve a poner el bloqueo aunque se crea puesto (tras conectar Shizuku). */
    fun reponer(c: Context) {
        puesto = false
        entrar(c)
    }

    fun salir(c: Context) {
        enInicio = false
        if (!global) quitar(c)
    }

    /**
     * Con los paneles de Catapult en todas las apps ([FranjaSuperior]), el de HyperOS se bloquea también
     * fuera de la pantalla de inicio; al quitar la franja (horizontal, bloqueo de pantalla…) se suelta.
     */
    @Volatile
    var global = false
        private set

    fun ponerGlobal(c: Context, si: Boolean) {
        global = si
        if (si) {
            if (!puesto && quiere(c)) {
                puesto = true
                Consola.enCola(PONER)
            }
        } else if (!enInicio) {
            quitar(c)
        }
    }

    /** Quita el bloqueo (si se puso o si no se sabe: tras un cierre inesperado, por ejemplo). */
    fun quitar(c: Context, forzar: Boolean = false) {
        if (!puesto && !forzar) return
        if (!Consola.listo(c)) return
        puesto = false
        Consola.enCola(QUITAR)
    }

    /** Para abrir el panel del sistema a propósito (deslizar con «Notificaciones», el mosaico): se quita antes. */
    fun soltarPara(c: Context, accion: () -> Unit) {
        if (!puesto) {
            accion()
            return
        }
        puesto = false
        Consola.enCola(QUITAR) { accion() }
    }

    /** Si la app se cierra por un error con el bloqueo puesto, se quita antes (si no, se quedaría puesto). */
    fun alFallar() {
        if (!puesto) return
        try {
            Consola.ejecutar(QUITAR)
        } catch (_: Throwable) {
        }
    }
}
