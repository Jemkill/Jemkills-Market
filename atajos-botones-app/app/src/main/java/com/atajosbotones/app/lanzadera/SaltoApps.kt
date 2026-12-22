package com.atajosbotones.app.lanzadera

import android.app.ActivityOptions
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.atajosbotones.app.R
import java.util.concurrent.Executors

/**
 * Pasar de una app reciente a otra deslizando de lado sobre la barra de gestos, como en el iPhone: hacia la derecha
 * va a la app anterior y hacia la izquierda vuelve a la siguiente (con Shizuku, ver [Recientes]).
 *
 * Al abrir una app el sistema la pone la primera de las recientes. Para que varios saltos seguidos recorran la lista
 * en vez de ir y volver entre dos apps, el orden se guarda y se sigue usando durante [MEMORIA_MS] desde el último
 * salto, siempre que la app de delante siga siendo la del salto.
 */
object SaltoApps {
    private const val MEMORIA_MS = 5_000L

    // Un solo hilo: dos deslizamientos rápidos se hacen uno detrás de otro.
    private val hilo = Executors.newSingleThreadExecutor()
    private var orden = listOf<Recientes.Tarea>()
    private var indice = 0
    private var ultimo = 0L

    /** [paso]: 1 = la app anterior (dedo hacia la derecha), -1 = la siguiente. [desdeInicio]: se está en el inicio. */
    fun saltar(contexto: Context, paso: Int, desdeInicio: Boolean) {
        val c = contexto.applicationContext
        hilo.execute {
            try {
                val ahora = Recientes.lista(c)
                val sigue = !desdeInicio && SystemClock.elapsedRealtime() - ultimo < MEMORIA_MS &&
                    orden.getOrNull(indice)?.id == ahora.firstOrNull()?.id
                if (!sigue) {
                    orden = ahora
                    // Desde el inicio, la primera de la lista ya es «la anterior».
                    indice = if (desdeInicio) -1 else 0
                }
                val abiertas = ahora.mapTo(HashSet()) { it.id }
                var i = indice + paso
                while (i in orden.indices) {
                    // Las que se hayan cerrado mientras tanto se saltan.
                    if (orden[i].id in abiertas && Recientes.abrir(c, orden[i], animacion(c, paso))) {
                        indice = i
                        ultimo = SystemClock.elapsedRealtime()
                        break
                    }
                    i += paso
                }
            } catch (e: Throwable) {
                Log.w("Catapult", "salto entre apps: ${e.cause ?: e}")
            }
        }
    }

    /** La app nueva entra por el lado del que viene el dedo. */
    private fun animacion(c: Context, paso: Int): Bundle? = try {
        val o = if (paso > 0) ActivityOptions.makeCustomAnimation(c, R.anim.salto_entra_izquierda, R.anim.salto_sale_derecha)
        else ActivityOptions.makeCustomAnimation(c, R.anim.salto_entra_derecha, R.anim.salto_sale_izquierda)
        // Sin esto, el sistema usa su propia animación al cambiar de app. Pide START_TASKS_FROM_RECENTS, que shell tiene
        // (es lo que hace la API oculta ActivityOptions.makeCustomTaskAnimation).
        o.toBundle().apply { putBoolean("android:activity.overrideTaskTransition", true) }
    } catch (_: Throwable) {
        null
    }
}
