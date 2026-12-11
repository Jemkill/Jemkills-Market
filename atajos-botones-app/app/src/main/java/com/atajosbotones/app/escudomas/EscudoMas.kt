package com.atajosbotones.app.escudomas

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import com.atajosbotones.app.diablo.Consola

/**
 * Herramientas de Escudo que solo tiene Catapult (con Shizuku o el permiso de ADB). Viven fuera de
 * `escudo/` porque esa carpeta también se compila suelta como Calladito, que no tiene Shizuku.
 *
 * 1. **Cortafuegos por app** (Android 13+): `cmd connectivity set-chain3-enabled true` y
 *    `set-package-networking-enabled false <app>` le quitan internet a una app, sin VPN. Android lo
 *    olvida al reiniciar: Catapult lo vuelve a poner en cuanto Shizuku arranca ([reaplicar]).
 * 2. **DNS privado** del sistema (`private_dns_mode` / `private_dns_specifier`): bloquea anuncios con un
 *    DNS de fuera sin ocupar el hueco de la VPN. Se escribe con WRITE_SECURE_SETTINGS o, si no, por Shizuku.
 * 3. **Servicios de anuncios de Xiaomi**: `pm disable-user` / `pm enable`, y `pm install-existing` para
 *    los que se desinstalaron por ADB. Todo reversible.
 */
object EscudoMas {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("escudo_mas", Context.MODE_PRIVATE)

    private val NOMBRE_PAQUETE = Regex("[A-Za-z0-9_.]+")

    // ------------------------------------------------------------------ cortafuegos

    val cortafuegosDisponible get() = Build.VERSION.SDK_INT >= 33

    fun sinInternet(c: Context): Set<String> = prefs(c).getStringSet("sin_internet", emptySet())!!.toSet()

    /** Quita o devuelve internet a [paquete]. Bloquea (llamar fuera del hilo principal). Devuelve un error o null. */
    fun cortar(c: Context, paquete: String, cortar: Boolean): String? {
        if (!cortafuegosDisponible) return "Hace falta Android 13 o superior"
        if (!Consola.listo(c)) return "Hace falta Shizuku en marcha"
        if (!paquete.matches(NOMBRE_PAQUETE)) return "Nombre de app no válido"
        val lista = sinInternet(c).toMutableSet()
        if (cortar) lista += paquete else lista -= paquete
        val ordenes = buildList {
            if (cortar) add("cmd connectivity set-chain3-enabled true")
            add("cmd connectivity set-package-networking-enabled ${!cortar} $paquete")
            if (lista.isEmpty()) add("cmd connectivity set-chain3-enabled false")
        }
        val salida = Consola.ejecutar(ordenes.joinToString("; "))
        if (salida.contains("Unknown command", true) || salida.contains("Exception", true)) {
            return "El sistema no lo permite: ${salida.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()}"
        }
        prefs(c).edit().putStringSet("sin_internet", lista).apply()
        return null
    }

    /** Vuelve a cortar internet a las apps de la lista (tras reiniciar). Bloquea. */
    fun reaplicar(c: Context) {
        val lista = sinInternet(c)
        if (lista.isEmpty() || !cortafuegosDisponible || !Consola.listo(c)) return
        val ordenes = listOf("cmd connectivity set-chain3-enabled true") +
            lista.filter { it.matches(NOMBRE_PAQUETE) }.map { "cmd connectivity set-package-networking-enabled false $it" }
        runCatching { Consola.ejecutar(ordenes.joinToString("; ")) }
    }

    // ------------------------------------------------------------------ DNS privado

    data class ProveedorDns(val nombre: String, val servidor: String?, val explicacion: String)

    /** `servidor` null = apagado; vacío = lo escribe el usuario (NextDNS o propio). */
    val PROVEEDORES = listOf(
        ProveedorDns("Apagado", null, "El DNS normal de tu red (o el de Escudo, si está encendido)."),
        ProveedorDns("AdGuard", "dns.adguard-dns.com", "Bloquea anuncios y rastreadores."),
        ProveedorDns("AdGuard Familia", "family.adguard-dns.com", "Además, contenido para adultos y búsqueda segura."),
        ProveedorDns("Mullvad con bloqueo", "adblock.dns.mullvad.net", "Anuncios y rastreadores, sin registros."),
        ProveedorDns("Otro", "", "NextDNS (tuid.dns.nextdns.io) u otro servidor DNS-over-TLS."),
    )

    /** Servidor del DNS privado puesto ahora, o null si está apagado o en automático. */
    fun dnsActual(c: Context): String? {
        val modo = Settings.Global.getString(c.contentResolver, "private_dns_mode")
        if (modo != "hostname") return null
        return Settings.Global.getString(c.contentResolver, "private_dns_specifier")?.takeIf { it.isNotBlank() }
    }

    /** Pone el DNS privado ([servidor] null = apagado). Bloquea. Devuelve un error o null. */
    fun ponerDns(c: Context, servidor: String?): String? {
        val host = servidor?.trim()?.lowercase()
        if (host != null && !host.matches(Regex("[a-z0-9.-]+\\.[a-z]{2,}"))) return "Servidor no válido"
        // Primero con el permiso de ADB que Catapult ya tiene (WRITE_SECURE_SETTINGS).
        try {
            val cr = c.contentResolver
            if (host == null) {
                Settings.Global.putString(cr, "private_dns_mode", "opportunistic")
            } else {
                Settings.Global.putString(cr, "private_dns_specifier", host)
                Settings.Global.putString(cr, "private_dns_mode", "hostname")
            }
            return null
        } catch (_: SecurityException) {
        }
        if (!Consola.listo(c)) return "Hace falta el permiso de ADB de Catapult o Shizuku en marcha"
        val orden = if (host == null) {
            "settings put global private_dns_mode opportunistic"
        } else {
            "settings put global private_dns_specifier $host; settings put global private_dns_mode hostname"
        }
        Consola.ejecutar(orden)
        return null
    }

    // ------------------------------------------------------------------ servicios de Xiaomi

    data class Servicio(val paquete: String, val nombre: String, val explicacion: String)

    val SERVICIOS_XIAOMI = listOf(
        Servicio("com.miui.msa.global", "Anuncios del sistema (MSA)", "Pone anuncios en Temas, Seguridad, Descargas, Limpiador…"),
        Servicio("com.miui.systemAdSolution", "Anuncios del sistema (versión china)", "Lo mismo que MSA en algunas ROM."),
        Servicio("com.miui.analytics", "Estadísticas de Xiaomi", "Manda datos de uso. En alguna versión antigua Temas fallaba sin él: si pasa, vuelve a activarlo."),
        Servicio("com.miui.daemon", "Servicio de calidad", "Recoge datos de rendimiento para Xiaomi."),
        Servicio("com.miui.hybrid", "Aplicaciones rápidas", "Mini apps y anuncios que salen en el buscador y el cajón."),
        Servicio("com.facebook.services", "Servicios de Facebook", "Preinstalado: funciona aunque no tengas Facebook."),
        Servicio("com.facebook.system", "Instalador de Facebook", "Preinstalado."),
        Servicio("com.facebook.appmanager", "Gestor de apps de Facebook", "Preinstalado: actualiza las apps de Facebook en segundo plano."),
    )

    enum class EstadoServicio(val texto: String) {
        ACTIVO("Activo"),
        DESACTIVADO("Desactivado"),
        DESINSTALADO("Quitado por ADB"),
        NO_EXISTE("No está en este móvil"),
    }

    fun estado(c: Context, paquete: String): EstadoServicio {
        val pm = c.packageManager
        val info = try {
            pm.getApplicationInfo(paquete, PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (_: PackageManager.NameNotFoundException) {
            return EstadoServicio.NO_EXISTE
        }
        if (info.flags and ApplicationInfo.FLAG_INSTALLED == 0) return EstadoServicio.DESINSTALADO
        return when (pm.getApplicationEnabledSetting(paquete)) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> EstadoServicio.DESACTIVADO
            else -> if (info.enabled) EstadoServicio.ACTIVO else EstadoServicio.DESACTIVADO
        }
    }

    /** Activa o desactiva el servicio (reinstalándolo si se quitó por ADB). Bloquea. Devuelve un error o null. */
    fun activarServicio(c: Context, paquete: String, activar: Boolean): String? {
        if (!Consola.listo(c)) return "Hace falta Shizuku en marcha"
        if (!paquete.matches(NOMBRE_PAQUETE)) return "Nombre de app no válido"
        val orden = if (activar) {
            "pm install-existing --user 0 $paquete; pm enable --user 0 $paquete"
        } else {
            "pm disable-user --user 0 $paquete"
        }
        val salida = Consola.ejecutar(orden)
        return if (salida.contains("Exception", true) || salida.contains("Error", true)) {
            salida.lineSequence().firstOrNull { it.isNotBlank() }
        } else {
            null
        }
    }
}
