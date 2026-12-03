package com.atajosbotones.app.shh.logica

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import com.atajosbotones.app.R
import com.atajosbotones.app.shh.servicio.ModoTileService

/** Añadir el icono del modo al Centro de control (ajustes rápidos). */
object CentroControl {
    enum class Resultado { ANADIDO, YA_ESTABA, RECHAZADO, NO_DISPONIBLE }

    /**
     * Pide al sistema que añada un icono. Desde Android 13; si no, devuelve NO_DISPONIBLE.
     * Por defecto el de Shh; Escudo lo usa con su propio mosaico.
     */
    fun solicitar(
        contexto: Context,
        servicio: Class<*> = ModoTileService::class.java,
        nombre: String = "Shh",
        icono: Int = R.drawable.ic_shh,
        alTerminar: (Resultado) -> Unit,
    ) {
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
                ComponentName(contexto, servicio),
                nombre,
                Icon.createWithResource(contexto, icono),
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

    const val INSTRUCCIONES_HYPEROS =
        "1. Desliza hacia abajo desde la esquina superior derecha para abrir el Centro de control.\n" +
            "2. Toca el icono del lápiz (Editar) o desliza un poco más hacia abajo y pulsa «Editar».\n" +
            "3. Busca «Shh» (una cara con el dedo en los labios) en la lista de iconos disponibles.\n" +
            "4. Mantenlo pulsado y arrástralo a la zona de iconos activos, o toca el «+».\n" +
            "5. Pulsa «Hecho». Desde ahí podrás activar o desactivar el modo con un toque."
}
