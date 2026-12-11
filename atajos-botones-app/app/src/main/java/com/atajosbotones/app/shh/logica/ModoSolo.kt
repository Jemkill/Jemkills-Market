package com.atajosbotones.app.shh.logica

import android.content.Context

/**
 * Perfiles en modo «solo estos»: al revés de lo normal, se silencia a **todos** menos a los contactos de
 * la lista (llamadas, incluidas las de números desconocidos, y mensajes de WhatsApp, Telegram y SMS).
 * Se guarda aparte (SharedPreferences `shh_solo`) para no tocar la base de datos.
 */
object ModoSolo {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("shh_solo", Context.MODE_PRIVATE)

    fun activo(c: Context, perfilId: Long): Boolean =
        perfilId.toString() in prefs(c).getStringSet("perfiles", emptySet())!!

    fun poner(c: Context, perfilId: Long, valor: Boolean) {
        val s = prefs(c).getStringSet("perfiles", emptySet())!!.toMutableSet()
        if (valor) s += perfilId.toString() else s -= perfilId.toString()
        prefs(c).edit().putStringSet("perfiles", s).apply()
        com.atajosbotones.app.shh.servicio.FiltroNotificacionesService.instancia?.alCambiarModoSolo()
    }
}
