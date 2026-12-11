package com.atajosbotones.app.escudo

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import com.atajosbotones.app.R

/**
 * Lo poco que une Escudo con la app que lo contiene. Escudo no importa nada de fuera de esta carpeta:
 * así la misma carpeta se compila dentro de Catapult y también como app suelta (`escudo-app/`).
 */
object Enlaces {
    /**
     * Tarea extra que la VPN ejecuta cada 30 s. Catapult la usa para vigilar su servicio de
     * accesibilidad; la app suelta la deja vacía.
     */
    @Volatile
    var alRefrescar: ((Context) -> Unit)? = null

    /**
     * «Herramientas avanzadas» (cortafuegos, DNS privado, servicios de Xiaomi): solo las tiene Catapult,
     * que lo rellena al arrancar. En la app suelta se queda en null y la fila no sale.
     */
    @Volatile
    var abrirHerramientas: ((Context) -> Unit)? = null

    enum class Resultado { ANADIDO, YA_ESTABA, RECHAZADO, NO_DISPONIBLE }

    /** Pide al sistema que añada el botón de Escudo al Centro de control (Android 13+). */
    fun anadirMosaico(contexto: Context, alTerminar: (Resultado) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            alTerminar(Resultado.NO_DISPONIBLE)
            return
        }
        val gestor = contexto.getSystemService(StatusBarManager::class.java)
        if (gestor == null) {
            alTerminar(Resultado.NO_DISPONIBLE)
            return
        }
        try {
            gestor.requestAddTileService(
                ComponentName(contexto, Mosaico::class.java),
                contexto.getString(R.string.escudo_nombre),
                Icon.createWithResource(contexto, R.drawable.ic_escudo),
                contexto.mainExecutor,
            ) { codigo ->
                alTerminar(
                    when (codigo) {
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> Resultado.ANADIDO
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> Resultado.YA_ESTABA
                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> Resultado.RECHAZADO
                        else -> Resultado.NO_DISPONIBLE
                    },
                )
            }
        } catch (_: Exception) {
            alTerminar(Resultado.NO_DISPONIBLE)
        }
    }

    fun instruccionesMosaico(c: Context) =
        "1. Desliza hacia abajo desde la esquina superior derecha para abrir el Centro de control.\n" +
            "2. Toca el icono del lápiz (Editar) o desliza un poco más hacia abajo y pulsa «Editar».\n" +
            "3. Busca «${c.getString(R.string.escudo_nombre)}» (${c.getString(R.string.escudo_icono)}) en la lista de iconos disponibles.\n" +
            "4. Mantenlo pulsado y arrástralo a la zona de iconos activos, o toca el «+».\n" +
            "5. Pulsa «Hecho». Desde ahí podrás encender o apagar el bloqueo con un toque."
}
