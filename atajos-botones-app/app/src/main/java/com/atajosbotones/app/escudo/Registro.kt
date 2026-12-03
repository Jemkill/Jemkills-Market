package com.atajosbotones.app.escudo

import android.content.Context
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicLong

/** Contadores y últimas consultas DNS, para enseñarlos en la app. Solo en memoria salvo los totales. */
object Registro {

    class Entrada(val dominio: String, val bloqueado: Boolean, val hora: Long)

    private const val MAXIMO = 500

    private val recientes = ArrayDeque<Entrada>(MAXIMO)

    /** Desde que se encendió el escudo. */
    val consultas = AtomicLong()
    val bloqueadas = AtomicLong()

    /** Pendiente de sumar a los totales históricos guardados. */
    private val consultasSinGuardar = AtomicLong()
    private val bloqueadasSinGuardar = AtomicLong()

    fun anotar(dominio: String, bloqueado: Boolean) {
        consultas.incrementAndGet()
        consultasSinGuardar.incrementAndGet()
        if (bloqueado) {
            bloqueadas.incrementAndGet()
            bloqueadasSinGuardar.incrementAndGet()
        }
        synchronized(recientes) {
            // El sistema repite consultas (A y AAAA a la vez): no llenar el registro de duplicados.
            val ultima = recientes.peekFirst()
            if (ultima != null && ultima.dominio == dominio && System.currentTimeMillis() - ultima.hora < 2000) return
            if (recientes.size == MAXIMO) recientes.removeLast()
            recientes.addFirst(Entrada(dominio, bloqueado, System.currentTimeMillis()))
        }
    }

    fun recientes(): List<Entrada> = synchronized(recientes) { recientes.toList() }

    fun reiniciarSesion() {
        consultas.set(0)
        bloqueadas.set(0)
        synchronized(recientes) { recientes.clear() }
    }

    /** Suma a los totales históricos lo acumulado desde la última vez. */
    fun guardar(c: Context) {
        val cons = consultasSinGuardar.getAndSet(0)
        val bloq = bloqueadasSinGuardar.getAndSet(0)
        if (cons == 0L && bloq == 0L) return
        val p = Prefs.p(c)
        p.edit()
            .putLong(Prefs.TOTAL_CONSULTAS, p.getLong(Prefs.TOTAL_CONSULTAS, 0) + cons)
            .putLong(Prefs.TOTAL_BLOQUEADAS, p.getLong(Prefs.TOTAL_BLOQUEADAS, 0) + bloq)
            .apply()
    }

    fun totalBloqueadas(c: Context) = Prefs.l(c, Prefs.TOTAL_BLOQUEADAS) + bloqueadasSinGuardar.get()
}
