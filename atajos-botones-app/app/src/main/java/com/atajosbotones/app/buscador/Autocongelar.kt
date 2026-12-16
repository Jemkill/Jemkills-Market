package com.atajosbotones.app.buscador

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * Autocongelación (como Ice Box o Hail): las apps elegidas se congelan un minuto después de apagar la pantalla,
 * para que no gasten memoria ni batería por detrás, y se descongelan solas al abrirlas desde la pantalla de inicio
 * de Catapult o el Buscador.
 *
 * Se congelan **suspendiéndolas** (`am force-stop` + `pm suspend`, con Shizuku), no desactivándolas: así siguen en
 * el cajón y en la pantalla de inicio. Una app suspendida no se abre ni hace nada en segundo plano, y sus
 * notificaciones no salen hasta descongelarla. Ligero: no hay ningún servicio; solo un receptor de «pantalla
 * apagada» registrado en el proceso, que ya está vivo por el servicio de accesibilidad.
 */
object Autocongelar {
    private const val PREFS = "autocongelar"
    private const val ESPERA = 60_000L

    private val hilo = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())
    private var pendiente: Runnable? = null
    private var iniciado = false

    private fun sp(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lista(c: Context): Set<String> = sp(c).getStringSet("paquetes", emptySet()) ?: emptySet()

    fun contiene(c: Context, paquete: String) = paquete in lista(c)

    /** Añade o quita la app de la lista. Al quitarla, se descongela. */
    fun alternar(c: Context, paquete: String): Boolean {
        val l = lista(c).toMutableSet()
        val ahora = if (l.remove(paquete)) {
            hilo.execute { suspender(listOf(paquete), false) }
            false
        } else {
            l += paquete
            true
        }
        sp(c).edit().putStringSet("paquetes", l).apply()
        return ahora
    }

    fun iniciar(c: Context) {
        if (iniciado) return
        iniciado = true
        val app = c.applicationContext
        val receptor = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) {
                pendiente?.let { principal.removeCallbacks(it) }
                pendiente = null
                if (i.action != Intent.ACTION_SCREEN_OFF || lista(app).isEmpty()) return
                // Un minuto de margen: si se vuelve a encender enseguida, no se toca nada.
                val r = Runnable { hilo.execute { congelarTodas(app) } }
                pendiente = r
                principal.postDelayed(r, ESPERA)
            }
        }
        try {
            app.registerReceiver(receptor, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            })
        } catch (_: Exception) {
        }
    }

    /** Congela ya todas las de la lista (fuera del hilo principal). */
    fun congelarTodas(c: Context) {
        val l = lista(c).filter { it != c.packageName }
        if (l.isEmpty() || !EnlacesBuscador.conShizuku()) return
        suspender(l, true)
    }

    fun descongelarTodas(c: Context, despues: (() -> Unit)? = null) {
        val l = lista(c).toList()
        hilo.execute {
            suspender(l, false)
            if (despues != null) principal.post(despues)
        }
    }

    private fun suspender(paquetes: List<String>, si: Boolean) {
        if (paquetes.isEmpty()) return
        val q = paquetes.joinToString(" ") { EnlacesBuscador.comillas(it) }
        val orden = if (si) {
            paquetes.joinToString("; ") { "am force-stop ${EnlacesBuscador.comillas(it)}" } + "; pm suspend --user 0 $q"
        } else {
            "pm unsuspend --user 0 $q"
        }
        EnlacesBuscador.ejecutar(orden)
    }

    fun congelada(c: Context, paquete: String): Boolean = try {
        c.packageManager.getApplicationInfo(paquete, 0).flags and ApplicationInfo.FLAG_SUSPENDED != 0
    } catch (_: Exception) {
        false
    }

    /**
     * Para abrir una app: si está congelada, la descongela (con Shizuku) y luego llama a [abrir] en el hilo
     * principal; si no, llama a [abrir] directamente.
     */
    fun antesDeAbrir(c: Context, paquete: String, abrir: () -> Unit) {
        if (!congelada(c, paquete)) {
            abrir()
            return
        }
        hilo.execute {
            suspender(listOf(paquete), false)
            principal.post(abrir)
        }
    }
}
