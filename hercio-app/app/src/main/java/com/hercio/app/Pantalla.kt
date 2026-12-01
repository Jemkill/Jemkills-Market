package com.hercio.app

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

/** Modos de la pantalla: qué tasas admite y cuál está puesta ahora. */
object Pantalla {
    private fun display(c: Context): Display? =
        c.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    /** Modos con la misma resolución que el actual (solo cambia la tasa de refresco). */
    private fun modos(c: Context): List<Display.Mode> {
        val d = display(c) ?: return emptyList()
        val actual = d.mode
        return d.supportedModes.filter {
            it.physicalWidth == actual.physicalWidth && it.physicalHeight == actual.physicalHeight
        }
    }

    /** Tasas que admite la pantalla, por ejemplo [60, 120]. */
    fun disponibles(c: Context): List<Int> {
        val lista = modos(c).map { it.refreshRate.roundToInt() }.distinct().sorted()
        return if (lista.size >= 2) lista else listOf(60, 120)
    }

    /** Identificador del modo más cercano a [hz], para pedírselo al sistema. */
    fun modoPara(c: Context, hz: Int): Int? =
        modos(c).minByOrNull { abs(it.refreshRate - hz) }?.modeId

    /** Tasa a la que va la pantalla ahora mismo. */
    fun actual(c: Context): Int = display(c)?.mode?.refreshRate?.roundToInt() ?: 0

    /** Avisa cada vez que la pantalla cambia de tasa. Devuelve la función para dejar de escuchar. */
    fun escuchar(c: Context, alCambiar: (Int) -> Unit): () -> Unit {
        val dm = c.getSystemService(DisplayManager::class.java) ?: return {}
        val oyente = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) alCambiar(actual(c))
            }
        }
        dm.registerDisplayListener(oyente, null)
        alCambiar(actual(c))
        return { dm.unregisterDisplayListener(oyente) }
    }
}
