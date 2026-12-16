package com.atajosbotones.app.lanzadera

import android.content.Context
import android.content.res.Resources
import android.media.AudioManager
import android.provider.Settings
import kotlin.math.sqrt

/** Cosas del sistema: panel de notificaciones, brillo y volumen. */
object Sistema {

    /** Baja el panel de notificaciones del sistema (como deslizar desde arriba). */
    fun abrirNotificaciones(c: Context) {
        try {
            @Suppress("WrongConstant")
            val sbm = c.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sbm)
        } catch (_: Throwable) {
        }
    }

    // ------------------------------------------------------------------ brillo

    /** El máximo de brillo del sistema (en algunos Xiaomi no es 255). */
    private val maxBrillo: Int by lazy {
        try {
            val id = Resources.getSystem().getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
            if (id != 0) Resources.getSystem().getInteger(id).coerceAtLeast(1) else 255
        } catch (_: Exception) {
            255
        }
    }

    fun puedeEscribir(c: Context) = Settings.System.canWrite(c)

    /** Brillo de 0 a 1 tal como se ve en la barra (con curva, como en Android: más fino en lo bajo). */
    fun brillo(c: Context): Float = try {
        val v = Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        val max = maxOf(maxBrillo, v)
        sqrt(v.toFloat() / max).coerceIn(0f, 1f)
    } catch (_: Exception) {
        0.5f
    }

    fun ponerBrillo(c: Context, f: Float) {
        if (!puedeEscribir(c)) return
        try {
            if (brilloAuto(c)) ponerBrilloAuto(c, false)
            val v = (f * f * maxBrillo).toInt().coerceIn(1, maxBrillo)
            Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
        } catch (_: Exception) {
        }
    }

    fun brilloAuto(c: Context) = try {
        Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    } catch (_: Exception) {
        false
    }

    fun ponerBrilloAuto(c: Context, si: Boolean) {
        if (!puedeEscribir(c)) return
        try {
            Settings.System.putInt(
                c.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (si) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ volumen

    fun volumen(c: Context): Float {
        val am = c.getSystemService(AudioManager::class.java) ?: return 0f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    fun ponerVolumen(c: Context, f: Float) {
        val am = c.getSystemService(AudioManager::class.java) ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        try {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(f * max), 0)
        } catch (_: Exception) {
        }
    }
}
