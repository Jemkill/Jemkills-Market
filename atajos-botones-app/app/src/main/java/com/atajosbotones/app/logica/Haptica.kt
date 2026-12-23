package com.atajosbotones.app.logica

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.View
import kotlin.math.roundToInt

/**
 * Vibración al estilo de iOS: **un solo golpe corto y seco**, más o menos marcado según lo que pase. No se usa
 * `performHapticFeedback` porque HyperOS lo cambia por un doble golpe (15 ms, pausa y 26 ms) que se nota torpe.
 *
 * El motor del Redmi 17 5G solo se enciende y se apaga (sin fuerza ni efectos: `capabilities = [ON_CALLBACK,
 * PERFORM_CALLBACK]`), así que lo único que cambia es la duración. En un móvil con motor bueno se usan sus golpes.
 */
object Haptica {

    enum class Golpe(val factor: Float) {
        /** Un paso, una tecla, un gesto de navegación. */
        LIGERO(1f),

        /** Mantener pulsado, abrir algo, lanzar un atajo. */
        MEDIO(1.25f),
    }

    const val DEFECTO = 16 // el que el usuario encontró más parecido al teclado de iOS, entre 8, 12, 16, 20 y 26
    const val MIN = 0
    const val MAX = 35

    private fun prefs(c: Context) = c.getSharedPreferences("haptica", Context.MODE_PRIVATE)

    /** Duración de base en ms; 0 = sin vibración. */
    fun base(c: Context) = prefs(c).getInt("base_ms", DEFECTO)

    fun fijarBase(c: Context, ms: Int) = prefs(c).edit().putInt("base_ms", ms.coerceIn(MIN, MAX)).apply()

    private var ultimo = 0L

    fun golpe(c: Context, g: Golpe) {
        val base = base(c)
        if (base <= 0) return
        // Dos avisos casi a la vez (la vista y el menú que abre) son un solo golpe.
        val ahora = SystemClock.uptimeMillis()
        if (ahora - ultimo < 60) return
        ultimo = ahora
        val v = c.getSystemService(Vibrator::class.java) ?: return
        try {
            val efecto = efecto(v, g, base)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                v.vibrate(efecto, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                v.vibrate(efecto)
            }
        } catch (_: Exception) {
        }
    }

    private fun efecto(v: Vibrator, g: Golpe, base: Int): VibrationEffect {
        val fuerza = (base / DEFECTO.toFloat() * if (g == Golpe.LIGERO) 0.45f else 0.8f).coerceIn(0.1f, 1f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
        ) {
            return VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, fuerza)
                .compose()
        }
        val ms = (base * g.factor).roundToInt().coerceAtLeast(1).toLong()
        val amplitud = if (v.hasAmplitudeControl()) (fuerza * 255).roundToInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
        return VibrationEffect.createOneShot(ms, amplitud)
    }
}

/** Un golpe desde una vista; quita el del sistema en ella, para que al mantener pulsado no suenen los dos. */
fun View.golpe(g: Haptica.Golpe) {
    isHapticFeedbackEnabled = false
    Haptica.golpe(context, g)
}

/** Mantener pulsado, con el golpe de Catapult en vez del doble de HyperOS. */
fun View.mantenerPulsado(bloque: (View) -> Boolean) = setOnLongClickListener { v ->
    val hecho = bloque(v)
    if (hecho) v.golpe(Haptica.Golpe.MEDIO)
    hecho
}
