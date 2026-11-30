package com.atajosbotones.app.logica

import android.os.Handler
import android.view.KeyEvent
import com.atajosbotones.app.datos.Disparador
import com.atajosbotones.app.datos.Tecla
import java.util.EnumMap

/**
 * Reconoce combinaciones de los botones de volumen.
 *
 * Solo intercepta los botones que aparecen en algún atajo. Para poder distinguir una pulsación
 * simple de una doble, retiene la pulsación un momento (la «ventana») y, si al final no era un
 * atajo, la reproduce como un cambio de volumen normal con [reproducir].
 *
 * Todo se ejecuta en el hilo principal (el mismo que entrega las teclas al servicio).
 */
class Detector(
    private val handler: Handler,
    private val alDisparar: (Disparador) -> Unit,
    private val reproducir: (Tecla) -> Unit,
) {
    var ventanaMs = 350L
    var largaMs = 600L

    var disparadores: Set<Disparador> = emptySet()
        set(valor) {
            field = valor
            teclasImplicadas = valor.flatMap { it.teclas }.toSet()
            reiniciar()
        }

    var teclasImplicadas: Set<Tecla> = emptySet()
        private set

    private val pulsada = EnumMap<Tecla, Boolean>(Tecla::class.java)

    /** Teclas cuya pulsación ya se ha usado (larga o a la vez): su «soltar» se ignora. */
    private val consumidas = mutableSetOf<Tecla>()
    private val secuencia = mutableListOf<Tecla>()

    private val finSecuencia = Runnable { cerrarSecuencia() }
    private val temporizadorLarga = EnumMap<Tecla, Runnable>(Tecla::class.java)
    private val repeticion = EnumMap<Tecla, Runnable>(Tecla::class.java)

    init {
        Tecla.entries.forEach { t ->
            pulsada[t] = false
            temporizadorLarga[t] = Runnable { alMantener(t) }
            repeticion[t] = object : Runnable {
                override fun run() {
                    if (pulsada[t] == true) {
                        reproducir(t)
                        handler.postDelayed(this, REPETICION_MS)
                    }
                }
            }
        }
    }

    fun reiniciar() {
        handler.removeCallbacks(finSecuencia)
        Tecla.entries.forEach { t ->
            handler.removeCallbacks(temporizadorLarga.getValue(t))
            handler.removeCallbacks(repeticion.getValue(t))
            pulsada[t] = false
        }
        consumidas.clear()
        secuencia.clear()
    }

    /** Devuelve true si el evento se queda aquí (no llega al sistema). */
    fun alEvento(tecla: Tecla, evento: KeyEvent): Boolean {
        when (evento.action) {
            KeyEvent.ACTION_DOWN -> alPulsar(tecla)
            KeyEvent.ACTION_UP -> alSoltar(tecla)
        }
        return true
    }

    private fun alPulsar(tecla: Tecla) {
        if (pulsada[tecla] == true) return // repetición automática
        pulsada[tecla] = true
        handler.removeCallbacks(finSecuencia)

        val otra = if (tecla == Tecla.ARRIBA) Tecla.ABAJO else Tecla.ARRIBA
        if (Disparador.Ambas in disparadores && pulsada[otra] == true && otra !in consumidas) {
            Tecla.entries.forEach {
                handler.removeCallbacks(temporizadorLarga.getValue(it))
                handler.removeCallbacks(repeticion.getValue(it))
            }
            consumidas += Tecla.entries
            secuencia.clear()
            alDisparar(Disparador.Ambas)
            return
        }
        handler.postDelayed(temporizadorLarga.getValue(tecla), largaMs)
    }

    private fun alMantener(tecla: Tecla) {
        if (pulsada[tecla] != true || tecla in consumidas) return
        consumidas += tecla
        val larga = Disparador.Larga(tecla)
        if (larga in disparadores) {
            secuencia.clear()
            alDisparar(larga)
        } else {
            // No hay atajo de mantener: se comporta como el botón normal (sube o baja sin parar).
            vaciarSecuencia()
            reproducir(tecla)
            handler.postDelayed(repeticion.getValue(tecla), REPETICION_MS)
        }
    }

    private fun alSoltar(tecla: Tecla) {
        pulsada[tecla] = false
        handler.removeCallbacks(temporizadorLarga.getValue(tecla))
        handler.removeCallbacks(repeticion.getValue(tecla))
        if (consumidas.remove(tecla)) return

        secuencia += tecla
        // Lo que ya no puede ser el principio de ningún atajo se devuelve como volumen normal.
        while (secuencia.isNotEmpty() && !esPrincipio(secuencia)) reproducir(secuencia.removeAt(0))
        if (secuencia.isEmpty()) return

        val exacta = Disparador.Secuencia(secuencia.toList())
        val hayMasLarga = secuenciasMasLargas(secuencia)
        if (exacta in disparadores && !hayMasLarga) {
            secuencia.clear()
            alDisparar(exacta)
        } else {
            handler.postDelayed(finSecuencia, ventanaMs)
        }
    }

    private fun cerrarSecuencia() {
        if (Tecla.entries.any { pulsada[it] == true }) return
        val exacta = Disparador.Secuencia(secuencia.toList())
        if (exacta in disparadores) {
            secuencia.clear()
            alDisparar(exacta)
        } else {
            vaciarSecuencia()
        }
    }

    private fun vaciarSecuencia() {
        handler.removeCallbacks(finSecuencia)
        secuencia.forEach(reproducir)
        secuencia.clear()
    }

    private fun esPrincipio(teclas: List<Tecla>) = disparadores.any {
        it is Disparador.Secuencia && it.pasos.size >= teclas.size && it.pasos.subList(0, teclas.size) == teclas
    }

    private fun secuenciasMasLargas(teclas: List<Tecla>) = disparadores.any {
        it is Disparador.Secuencia && it.pasos.size > teclas.size && it.pasos.subList(0, teclas.size) == teclas
    }

    private companion object {
        const val REPETICION_MS = 120L
    }
}
