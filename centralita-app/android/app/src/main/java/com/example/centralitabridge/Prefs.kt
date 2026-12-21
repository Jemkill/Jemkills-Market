package com.example.centralitabridge

import android.content.Context
import java.security.SecureRandom

/** Guarda el token que el PC debe enviar para poder controlar el móvil y si el servicio arranca solo. */
object Prefs {
    private const val NAME = "bridge"
    private const val KEY_TOKEN = "token"
    private const val KEY_AUTOSTART = "autostart"

    fun token(ctx: Context): String {
        val prefs = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_TOKEN, null) ?: regenerateToken(ctx)
    }

    fun regenerateToken(ctx: Context): String {
        val token = (10_000_000 + SecureRandom().nextInt(90_000_000)).toString()
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, token).apply()
        return token
    }

    fun autoStart(ctx: Context): Boolean =
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE).getBoolean(KEY_AUTOSTART, true)

    fun setAutoStart(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTOSTART, on).apply()
    }
}
