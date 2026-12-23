package com.atajosbotones.app.lanzadera

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import kotlin.math.abs
import kotlin.math.max

/**
 * Dos golpes con el nudillo en la pantalla (idea del usuario) → [RodearActivity]. HyperOS tiene su propio gesto de nudillo, pero
 * apagado en el Redmi 17 5G (`mKnockFeatureState: 0`), así que lo hace Catapult: la franja de abajo se entera de que ha habido un toque
 * fuera (`ACTION_OUTSIDE`, sin saber dónde) y el acelerómetro dice si ha sido un golpe seco: un nudillo sacude el móvil mucho más que
 * la yema. Para no gastar batería, el sensor solo se enciende [ESCUCHA_MS] tras cada toque, y se mide el **segundo** golpe.
 * Los golpes también le llegan a la app de debajo: eso no se puede evitar.
 */
object Nudillo : SensorEventListener {

    private const val ESCUCHA_MS = 500L
    private const val ENTRE_MIN = 80L
    private const val ENTRE_MAX = 450L

    /** Salto entre dos lecturas seguidas (m/s²) a partir del cual es un golpe de nudillo. */
    private const val GOLPE = 12f

    private val hilo by lazy { Handler(HandlerThread("nudillo").apply { start() }.looper) }
    private var sensores: SensorManager? = null
    private var encendido = false

    // Últimas lecturas: cuándo (ms desde el arranque) y cuánto cambió la aceleración.
    private val cuando = LongArray(256)
    private val salto = FloatArray(256)
    private var n = 0
    private val antes = FloatArray(3)
    private var hayAntes = false
    private var ultimoToque = 0L

    private val apagar = Runnable { parar() }

    /** Lo llama la franja de abajo con cada toque fuera de ella. */
    fun toque(c: Context) {
        val t = SystemClock.elapsedRealtime()
        val app = c.applicationContext
        hilo.post {
            val entre = t - ultimoToque
            ultimoToque = t
            if (encendido && entre in ENTRE_MIN..ENTRE_MAX) {
                hilo.postDelayed({ medir(app, t, entre) }, 50)
            }
            encender(app)
            hilo.removeCallbacks(apagar)
            hilo.postDelayed(apagar, ESCUCHA_MS)
        }
    }

    private fun medir(c: Context, t: Long, entre: Long) {
        var pico = 0f
        var lecturas = 0
        for (k in 0 until minOf(n, cuando.size)) if (abs(cuando[k] - t) <= 45) {
            pico = max(pico, salto[k])
            lecturas++
        }
        Log.i("Nudillo", "doble toque a los $entre ms, golpe ${"%.1f".format(pico)} ($lecturas lecturas)")
        if (pico < GOLPE) return
        ultimoToque = 0L
        parar()
        Handler(c.mainLooper).post { RodearActivity.abrir(c) }
    }

    private fun encender(c: Context) {
        if (encendido) return
        val sm = c.getSystemService(SensorManager::class.java) ?: return
        val s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        n = 0
        hayAntes = false
        encendido = sm.registerListener(this, s, SensorManager.SENSOR_DELAY_FASTEST, hilo)
        sensores = sm
    }

    private fun parar() {
        hilo.removeCallbacks(apagar)
        if (encendido) sensores?.unregisterListener(this)
        encendido = false
    }

    override fun onSensorChanged(e: SensorEvent) {
        val v = e.values
        if (hayAntes) {
            val i = n % cuando.size
            cuando[i] = e.timestamp / 1_000_000
            salto[i] = max(abs(v[0] - antes[0]), max(abs(v[1] - antes[1]), abs(v[2] - antes[2])))
            n++
        }
        v.copyInto(antes, 0, 0, 3)
        hayAntes = true
    }

    override fun onAccuracyChanged(s: Sensor?, precision: Int) = Unit
}
