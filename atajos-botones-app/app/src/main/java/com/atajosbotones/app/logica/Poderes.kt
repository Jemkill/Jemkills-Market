package com.atajosbotones.app.logica

import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.provider.Settings
import com.atajosbotones.app.datos.AccionApp
import com.atajosbotones.app.datos.Modo
import com.atajosbotones.app.datos.TipoConexion
import com.atajosbotones.app.diablo.Consola

/**
 * Pasos de rutinas que Android no deja hacer a una app normal y que Catapult hace con Shizuku (el mismo
 * del #ModoDiablo): datos, wifi, modo avión, Bluetooth, ubicación, y cerrar o congelar apps.
 * Todas las funciones bloquean (llamarlas fuera del hilo principal) y devuelven un error o null.
 */
object Poderes {
    private val NOMBRE_PAQUETE = Regex("[A-Za-z0-9_.]+")

    private fun sinShizuku(c: Context): String? =
        if (Consola.listo(c)) null else "hace falta Shizuku en marcha (mira la sección #ModoDiablo)"

    fun conexion(c: Context, tipo: TipoConexion, modo: Modo): String? {
        sinShizuku(c)?.let { return it }
        val encendida = estaEncendida(c, tipo)
        val encender = when (modo) {
            Modo.ALTERNAR -> !encendida
            Modo.ENCENDER -> true
            Modo.APAGAR -> false
        }
        if (encender == encendida && modo != Modo.ALTERNAR) return null
        val orden = when (tipo) {
            TipoConexion.DATOS -> "svc data ${if (encender) "enable" else "disable"}"
            // `cmd wifi` es la forma nueva; `svc wifi` queda de respaldo en versiones que no la tengan.
            TipoConexion.WIFI -> if (encender) {
                "cmd wifi set-wifi-enabled enabled || svc wifi enable"
            } else {
                "cmd wifi set-wifi-enabled disabled || svc wifi disable"
            }
            TipoConexion.AVION -> "cmd connectivity airplane-mode ${if (encender) "enable" else "disable"}"
            TipoConexion.BLUETOOTH -> "svc bluetooth ${if (encender) "enable" else "disable"}"
            TipoConexion.UBICACION -> "cmd location set-location-enabled $encender"
        }
        val salida = Consola.ejecutar(orden)
        return if (salida.contains("Exception", true) || salida.contains("Unknown", true)) {
            salida.lineSequence().firstOrNull { it.isNotBlank() }
        } else {
            null
        }
    }

    private fun estaEncendida(c: Context, tipo: TipoConexion): Boolean = try {
        val cr = c.contentResolver
        when (tipo) {
            TipoConexion.DATOS -> Settings.Global.getInt(cr, "mobile_data", 0) == 1
            TipoConexion.WIFI -> c.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled == true
            TipoConexion.AVION -> Settings.Global.getInt(cr, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            TipoConexion.BLUETOOTH -> Settings.Global.getInt(cr, Settings.Global.BLUETOOTH_ON, 0) != 0
            TipoConexion.UBICACION -> c.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
        }
    } catch (_: Exception) {
        false
    }

    fun controlApp(c: Context, accion: AccionApp, paquete: String): String? {
        sinShizuku(c)?.let { return it }
        if (!paquete.matches(NOMBRE_PAQUETE) || paquete == c.packageName) return "app no válida"
        val congelar = when (accion) {
            AccionApp.CERRAR -> {
                Consola.ejecutar("am force-stop $paquete")
                return null
            }
            AccionApp.CONGELAR -> true
            AccionApp.DESCONGELAR -> false
            AccionApp.ALTERNAR -> !congelada(c, paquete)
        }
        val salida = Consola.ejecutar(
            if (congelar) "pm disable-user --user 0 $paquete" else "pm enable --user 0 $paquete",
        )
        return if (salida.contains("Exception", true) || salida.contains("Error", true)) {
            salida.lineSequence().firstOrNull { it.isNotBlank() }
        } else {
            null
        }
    }

    fun congelada(c: Context, paquete: String): Boolean = try {
        when (c.packageManager.getApplicationEnabledSetting(paquete)) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> true
            else -> false
        }
    } catch (_: Exception) {
        false
    }
}
