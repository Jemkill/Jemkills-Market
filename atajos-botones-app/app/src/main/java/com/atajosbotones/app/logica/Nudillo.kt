package com.atajosbotones.app.logica

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.atajosbotones.app.datos.TipoGesto
import com.atajosbotones.app.servicio.ServicioAtajos
import kotlin.math.abs
import kotlin.math.max

/**
 * Dos golpes con el nudillo en la pantalla (idea del usuario), para activar un atajo. HyperOS tiene su propio gesto de nudillo, pero
 * apagado en el Redmi 17 5G (`mKnockFeatureState: 0`), así que lo hace Catapult: una ventana invisible de 1 píxel se entera de que ha habido un toque
 * fuera (`ACTION_OUTSIDE`, sin saber dónde) y el acelerómetro dice si ha sido un golpe seco: un nudillo sacude el móvil mucho más que
 * la yema. Para no gastar batería, el sensor solo se enciende [ESCUCHA_MS] tras cada toque, y se mide el **segundo** golpe.
 * Solo hay ventana si algún atajo activo lo usa, en vertical, con la pantalla encendida y el móvil desbloqueado.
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

    private var vista: View? = null
    private var servicio: ServicioAtajos? = null

    /** Pone o quita la escucha. La llama el servicio (atajos, pantalla, giro). */
    @SuppressLint("ClickableViewAccessibility")
    fun actualizar(s: ServicioAtajos) {
        val toca = s.tieneGesto(TipoGesto.NUDILLO) &&
            s.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE &&
            s.getSystemService(android.os.PowerManager::class.java)?.isInteractive != false &&
            s.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != true
        if (!toca) return quitar()
        if (vista != null && servicio === s) return
        quitar()
        val v = View(s)
        v.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) toque(s)
            false
        }
        val lp = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            s.getSystemService(WindowManager::class.java)?.addView(v, lp)
            vista = v
            servicio = s
        } catch (e: Exception) {
            Log.w("Nudillo", "no se ha podido escuchar", e)
        }
    }

    fun quitar() {
        val v = vista ?: return
        try {
            servicio?.getSystemService(WindowManager::class.java)?.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        vista = null
        servicio = null
        hilo.post { parar() }
    }

    private fun toque(c: Context) {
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
        Handler(c.mainLooper).post { servicio?.gesto(TipoGesto.NUDILLO) }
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
