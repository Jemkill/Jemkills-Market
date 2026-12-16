package com.atajosbotones.app.lanzadera

import android.content.Context
import android.provider.Settings

/**
 * La isla de HyperOS («Xiaomi HyperIsland»). Sin root no se puede quitar del todo: la pinta un complemento de
 * SystemUI (`miui.systemui.plugin/…NotificationDynamicIslandPluginImpl`) que ni ADB ni Shizuku pueden
 * desactivar, y depende de una propiedad del sistema (`persist.sys.feature.island`) que tampoco se puede
 * cambiar. Lo que sí se puede es el ajuste `system notification_focus_protocol` (de serie, 3): a 0, las apps
 * dejan de poder mandar cosas a la isla (y a las «notificaciones de foco»). Lo que pone el propio sistema
 * (música, carga, llamadas) sigue saliendo.
 *
 * Si HyperOS lo vuelve a poner, [Guardian] lo repone en su revisión (cada 15 minutos y al volver al inicio).
 */
object Isla {
    private const val CLAVE = "notification_focus_protocol"
    const val APAGAR = "settings put system $CLAVE 0"
    private const val ENCENDER = "settings put system $CLAVE 3"

    /** El valor actual (null si no se puede leer). */
    fun protocolo(c: Context): String? = try {
        Settings.System.getString(c.contentResolver, CLAVE)
    } catch (_: Exception) {
        null
    }

    fun aplicar(c: Context, apagada: Boolean, alTerminar: () -> Unit = {}) {
        if (!Consola.listo(c)) return
        Consola.enCola(if (apagada) APAGAR else ENCENDER) { alTerminar() }
    }
}
