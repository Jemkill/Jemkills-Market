package com.atajosbotones.app.lanzadera

import android.content.ComponentName
import android.content.Context
import com.atajosbotones.app.logica.Funciones
import kotlinx.coroutines.launch

/**
 * Tesela ya no es una app aparte: sus widgets están dentro de Catapult. Los que se pusieron en la pantalla de
 * inicio desde la app Tesela (`com.tesela.widgets`) se cambian solos por el mismo widget de Catapult, en la misma
 * casilla y con el mismo tamaño, para que se pueda desinstalar Tesela sin perder nada. Los colores de la app
 * Tesela no se pueden leer (son suyos), así que el widget nuevo sale con la paleta predeterminada de Catapult.
 */
object PasarDeTesela {
    private const val TESELA = "com.tesela.widgets"
    private const val PAQUETE_WIDGETS = "com.atajosbotones.app.tesela.widgets."

    /** Cambia los que se pueda; devuelve cuántos ha cambiado. Rápido si no hay ninguno. */
    fun pasar(c: Context): Int {
        if (!Funciones.extras) return 0
        // Sin la app Tesela instalada no hay nada que pasar (y no se mira cada página).
        try {
            c.packageManager.getPackageInfo(TESELA, 0)
        } catch (_: Exception) {
            return 0
        }
        var cambiados = 0
        for (pagina in 0 until Escritorio.paginas(c)) {
            val piezas = Escritorio.inicio(c, pagina)
            var tocada = false
            for (p in piezas) {
                for (viejo in p.e.widgets) {
                    val info = Widgets.info(c, viejo) ?: continue
                    if (info.provider.packageName != TESELA) continue
                    val nuevo = reemplazo(c, info.provider) ?: continue
                    p.e = Elemento.deWidgets(p.e.widgets.map { if (it == viejo) nuevo else it }) ?: continue
                    Widgets.borrar(c, viejo)
                    tocada = true
                    cambiados++
                }
            }
            if (tocada) Escritorio.guardarInicio(c, piezas, pagina)
        }
        if (cambiados > 0) Ajustes.cambios++
        return cambiados
    }

    /** Pone el mismo widget de Catapult en un id nuevo; null si no existe o Android pide permiso. */
    private fun reemplazo(c: Context, viejo: ComponentName): Int? {
        val cn = ComponentName(c.packageName, PAQUETE_WIDGETS + viejo.className.substringAfterLast('.'))
        val info = try {
            Widgets.gestor(c).getInstalledProvidersForProfile(android.os.Process.myUserHandle()).firstOrNull { it.provider == cn }
        } catch (_: Exception) {
            null
        } ?: return null
        val id = try {
            Widgets.reservar(c)
        } catch (_: Exception) {
            return null
        }
        if (!Widgets.vincular(c, id, info)) {
            Widgets.borrar(c, id)
            return null
        }
        val tipo = com.atajosbotones.app.tesela.widgets.Actualizador.colocados(c).firstOrNull { it.id == id }?.tipo
        if (tipo != null) {
            com.atajosbotones.app.tesela.Tesela.alcance.launch(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.atajosbotones.app.tesela.widgets.Actualizador.actualizar(c, id, tipo) }
            }
        }
        return id
    }
}
