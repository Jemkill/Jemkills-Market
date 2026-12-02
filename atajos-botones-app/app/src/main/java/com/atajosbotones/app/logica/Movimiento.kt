package com.atajosbotones.app.logica

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import com.atajosbotones.app.datos.Disparador
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Reconoce «agitar el móvil» y «doble / triple toque en la trasera» con el acelerómetro.
 *
 * Solo se usa con la pantalla encendida: con la pantalla apagada habría que mantener el móvil
 * despierto todo el rato y gastaría mucha batería.
 *
 * - Agitar: varios picos de aceleración fuertes seguidos (un vaivén de ida y vuelta).
 * - Toque trasero: un golpe seco y breve que empuja el móvil hacia ti (eje Z positivo, el que sale
 *   de la pantalla), con el móvil quieto justo antes. Los toques en la pantalla lo empujan en
 *   sentido contrario y por eso no cuentan. No es tan preciso como el de los Pixel (que usan un
 *   modelo entrenado por Google): se ajusta con la sensibilidad y se puede probar en Ajustes.
 *
 * Los cálculos van en un hilo propio; [alDetectar] se llama en el hilo principal.
 */
class Movimiento(contexto: Context, private val alDetectar: (Disparador) -> Unit) : SensorEventListener {
    private val sensores = contexto.getSystemService(SensorManager::class.java)
    private val acelerometro: Sensor? = sensores?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val principal = Handler(Looper.getMainLooper())
    private var hilo: HandlerThread? = null
    private var manejador: Handler? = null
    private var periodoActual = 0

    /** Qué gestos se buscan (los que usan los atajos activos). */
    @Volatile var agitar = false
    @Volatile var toques: Set<Int> = emptySet()
    @Volatile var sensibilidadAgitar = 3
    @Volatile var sensibilidadToque = 3

    val disponible get() = acelerometro != null

    /** Empieza o deja de escuchar el sensor según lo que haga falta. Llamar en el hilo principal. */
    fun actualizar(encendido: Boolean) {
        val periodo = when {
            !encendido || acelerometro == null -> 0
            toques.isNotEmpty() -> PERIODO_TOQUES_US // los toques duran pocos ms: hace falta más frecuencia
            agitar -> SensorManager.SENSOR_DELAY_GAME
            else -> 0
        }
        if (periodo == periodoActual) return
        detener()
        if (periodo == 0) return
        val h = HandlerThread("movimiento").apply { start() }
        val m = Handler(h.looper)
        hilo = h
        manejador = m
        reiniciar()
        try {
            sensores?.registerListener(this, acelerometro, periodo, m)
            periodoActual = periodo
        } catch (_: Exception) {
            detener()
        }
    }

    fun detener() {
        try {
            sensores?.unregisterListener(this)
        } catch (_: Exception) {
        }
        hilo?.quitSafely()
        hilo = null
        manejador = null
        periodoActual = 0
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    // ----- Estado de los cálculos (solo en el hilo del sensor) -----
    private val gravedad = FloatArray(3)
    private var iniciado = false
    private var agitacion = 0f // media de lo que se mueve el móvil (para saber si estaba quieto)

    private var picosAgitar = 0
    private var ultimoPicoAgitar = 0L

    private var numToques = 0
    private var ultimoToque = 0L
    private val cerrarToques = Runnable { finalizarToques() }

    private var silencioHasta = 0L // tras reconocer un gesto, un momento sin escuchar

    private fun reiniciar() {
        iniciado = false
        agitacion = 0f
        picosAgitar = 0
        numToques = 0
    }

    override fun onSensorChanged(e: SensorEvent) {
        val ahora = SystemClock.elapsedRealtime()
        val x = e.values[0]
        val y = e.values[1]
        val z = e.values[2]
        if (!iniciado) {
            gravedad[0] = x
            gravedad[1] = y
            gravedad[2] = z
            iniciado = true
            return
        }
        // Gravedad = media lenta; lo que queda es el movimiento.
        gravedad[0] = ALFA * gravedad[0] + (1 - ALFA) * x
        gravedad[1] = ALFA * gravedad[1] + (1 - ALFA) * y
        gravedad[2] = ALFA * gravedad[2] + (1 - ALFA) * z
        val lx = x - gravedad[0]
        val ly = y - gravedad[1]
        val lz = z - gravedad[2]
        val fuerza = sqrt(lx * lx + ly * ly + lz * lz)
        val quietoAntes = agitacion
        agitacion = 0.97f * agitacion + 0.03f * fuerza

        if (ahora < silencioHasta) return

        if (agitar) comprobarAgitar(sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH, ahora)
        if (toques.isNotEmpty()) comprobarToque(lx, ly, lz, quietoAntes, ahora)
    }

    private fun comprobarAgitar(g: Float, ahora: Long) {
        if (ahora - ultimoPicoAgitar > 700) picosAgitar = 0
        if (g > UMBRAL_AGITAR[sensibilidadAgitar.coerceIn(1, 5) - 1] && ahora - ultimoPicoAgitar > 120) {
            picosAgitar++
            ultimoPicoAgitar = ahora
            if (picosAgitar >= PICOS_AGITAR) {
                picosAgitar = 0
                numToques = 0
                reconocido(Disparador.Agitar, ahora)
            }
        }
    }

    private fun comprobarToque(lx: Float, ly: Float, lz: Float, quietoAntes: Float, ahora: Long) {
        val umbral = UMBRAL_TOQUE[sensibilidadToque.coerceIn(1, 5) - 1]
        val esToque = lz > umbral &&
            lz > 1.5f * max(abs(lx), abs(ly)) &&
            quietoAntes < umbral * 0.35f &&
            ahora - ultimoToque > 100
        if (!esToque) return
        if (ahora - ultimoToque > 550) numToques = 0
        numToques++
        ultimoToque = ahora
        val h = manejador ?: return
        h.removeCallbacks(cerrarToques)
        // Si ya se llegó al número más alto que se usa, no hace falta esperar a otro toque.
        if (numToques >= (toques.maxOrNull() ?: 2)) finalizarToques() else h.postDelayed(cerrarToques, 450)
    }

    private fun finalizarToques() {
        val n = numToques
        numToques = 0
        if (n in toques) reconocido(Disparador.ToqueTrasero(n), SystemClock.elapsedRealtime())
    }

    private fun reconocido(d: Disparador, ahora: Long) {
        silencioHasta = ahora + 1_200
        principal.post { alDetectar(d) }
    }

    companion object {
        private const val ALFA = 0.95f
        private const val PERIODO_TOQUES_US = 5_000 // 200 Hz, lo máximo sin permisos especiales
        private const val PICOS_AGITAR = 4

        /** En «g» (1 = gravedad), de sensibilidad 1 a 5. */
        private val UMBRAL_AGITAR = floatArrayOf(3.0f, 2.6f, 2.2f, 1.9f, 1.6f)

        /** En m/s² de golpe en el eje Z, de sensibilidad 1 a 5. */
        private val UMBRAL_TOQUE = floatArrayOf(4.5f, 3.4f, 2.5f, 1.9f, 1.4f)

        /** Mientras se prueba en Ajustes, el servicio no ejecuta atajos con los gestos. */
        @Volatile var enPrueba = false
    }
}
