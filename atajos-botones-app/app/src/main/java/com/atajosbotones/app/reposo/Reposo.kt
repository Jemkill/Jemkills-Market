package com.atajosbotones.app.reposo

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.atajosbotones.app.servicio.ServicioAtajos
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * **Reposo** (como el modo StandBy de iOS): con el móvil cargando, en horizontal, quieto y bloqueado,
 * se enciende la pantalla con un reloj grande ([ReposoActivity]).
 *
 * Solo mientras carga (y con la opción encendida) se escucha el acelerómetro, con un bloqueo parcial
 * para que siga funcionando con la pantalla apagada: enchufado, el gasto da igual. Abrir una pantalla
 * desde segundo plano está prohibido a las apps normales; Catapult puede porque tiene un servicio de
 * accesibilidad en marcha.
 *
 * Al tocar la pantalla (o desbloquear) se sale y no vuelve hasta que el móvil cambia de postura o se
 * vuelve a enchufar.
 */
object Reposo : SensorEventListener {
    const val DESTINO = "reposo"

    /** Segundos seguidos en horizontal y quieto antes de encender. */
    private const val ESPERA_MS = 2_500L

    private var app: Application? = null
    private var cargando = false
    private var vigilando = false
    private var bloqueo: PowerManager.WakeLock? = null

    private var horizontalDesde = 0L
    private var fueraDesde = 0L
    private var descartado = false
    private val gravedad = FloatArray(3)
    private var ultimo = FloatArray(3)

    private var actividad: WeakReference<Activity>? = null

    fun iniciar(a: Application) {
        if (app != null) return
        app = a
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_POWER_CONNECTED -> alCargador(true)
                    Intent.ACTION_POWER_DISCONNECTED -> alCargador(false)
                }
            }
        }
        val filtro = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(a, r, filtro, ContextCompat.RECEIVER_NOT_EXPORTED)
        alCargador(estaCargando(a))
    }

    /** Tras cambiar las opciones en Catapult. */
    fun alCambiarAjustes() = actualizarVigilancia()

    fun estaCargando(c: Context): Boolean {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        return i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    fun nivelBateria(c: Context): Int =
        c.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1

    private fun alCargador(si: Boolean) {
        cargando = si
        descartado = false
        if (!si) cerrarPantalla()
        actualizarVigilancia()
    }

    private fun actualizarVigilancia() {
        val a = app ?: return
        val quiere = cargando && PrefsReposo.leer(a).activo
        if (quiere == vigilando) return
        val sm = a.getSystemService(SensorManager::class.java) ?: return
        if (quiere) {
            val acel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            bloqueo = a.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "catapult:reposo")
                ?.apply { setReferenceCounted(false); acquire() }
            horizontalDesde = 0L
            sm.registerListener(this, acel, SensorManager.SENSOR_DELAY_NORMAL)
            vigilando = true
        } else {
            sm.unregisterListener(this)
            runCatching { bloqueo?.release() }
            bloqueo = null
            vigilando = false
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        val a = app ?: return
        // Filtro paso bajo: la gravedad, sin los temblores.
        for (k in 0..2) gravedad[k] = gravedad[k] * 0.8f + e.values[k] * 0.2f
        val (x, y, z) = Triple(gravedad[0], gravedad[1], gravedad[2])
        val movido = (0..2).sumOf { abs(e.values[it] - ultimo[it]).toDouble() } > 1.2
        ultimo = e.values.clone()

        // De lado (eje X hacia abajo), de pie o algo inclinado hacia atrás, no tumbado.
        val horizontal = abs(x) > 6f && abs(y) < 3.5f && abs(z) < 8f
        val ahora = SystemClock.uptimeMillis()
        if (!horizontal) {
            horizontalDesde = 0L
            if (fueraDesde == 0L) fueraDesde = ahora
            // Un segundo en otra postura: se sale y se olvida que se había descartado.
            if (ahora - fueraDesde > 1_000) {
                descartado = false
                cerrarPantalla()
            }
            return
        }
        fueraDesde = 0L
        if (movido) {
            horizontalDesde = ahora
            return
        }
        if (horizontalDesde == 0L) horizontalDesde = ahora
        if (ahora - horizontalDesde < ESPERA_MS || descartado || mostrando()) return
        if (!bloqueado(a)) return
        abrir(a, prueba = false)
    }

    private fun bloqueado(c: Context): Boolean {
        val km = c.getSystemService(KeyguardManager::class.java)
        val pm = c.getSystemService(PowerManager::class.java)
        return km?.isKeyguardLocked == true || pm?.isInteractive == false
    }

    fun abrir(c: Context, prueba: Boolean) {
        val i = Intent(c, ReposoActivity::class.java)
            .putExtra(ReposoActivity.EXTRA_PRUEBA, prueba)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            // Desde el servicio de accesibilidad: es lo que permite abrirla con la app en segundo plano.
            (ServicioAtajos.instancia ?: c).startActivity(i)
        } catch (_: Exception) {
        }
    }

    // --- La pantalla avisa de que está abierta y de cuándo la quita el usuario ---

    fun alMostrar(a: Activity) {
        actividad = WeakReference(a)
    }

    fun alOcultar(a: Activity) {
        if (actividad?.get() === a) actividad = null
    }

    /** El usuario ha tocado para salir: no vuelve hasta cambiar de postura o volver a enchufar. */
    fun descartar() {
        descartado = true
    }

    private fun mostrando() = actividad?.get()?.isFinishing == false

    private fun cerrarPantalla() {
        val a = actividad?.get() ?: return
        if (a is ReposoActivity && a.esPrueba) return
        a.finish()
    }
}
