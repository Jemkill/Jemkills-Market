package com.atajosbotones.app.datos

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.almacen by preferencesDataStore("ajustes")

data class Ajustes(
    val pausado: Boolean = false,
    /** Tiempo máximo entre dos pulsaciones de una misma secuencia. */
    val ventanaMs: Int = VENTANA_DEFECTO,
    /** Cuánto hay que mantener un botón para que cuente como pulsación larga. */
    val largaMs: Int = LARGA_DEFECTO,
    /** Atajo asignado a cada botón de Ajustes rápidos (null = sin asignar). */
    val tiles: List<Long?> = List(NUM_TILES) { null },
    /** Servicio en primer plano con notificación fija, para que HyperOS no cierre la app. */
    val mantenerActivo: Boolean = true,
    /** 1 (hay que agitar muy fuerte) … 5 (basta un meneo). */
    val sensibilidadAgitar: Int = SENSIBILIDAD_DEFECTO,
    /** 1 (golpes fuertes) … 5 (toques suaves, más falsos positivos). */
    val sensibilidadToque: Int = SENSIBILIDAD_DEFECTO,
) {
    companion object {
        const val SENSIBILIDAD_DEFECTO = 3
        const val VENTANA_DEFECTO = 350
        const val LARGA_DEFECTO = 600
        const val NUM_TILES = 3
    }
}

class Preferencias(private val contexto: Context) {
    private val pausado = booleanPreferencesKey("pausado")
    private val ventana = intPreferencesKey("ventana_ms")
    private val larga = intPreferencesKey("larga_ms")
    private val mantener = booleanPreferencesKey("mantener_activo")
    private val sensAgitar = intPreferencesKey("sensibilidad_agitar")
    private val sensToque = intPreferencesKey("sensibilidad_toque")
    private fun tile(i: Int) = longPreferencesKey("tile_$i")
    private fun widget(id: Int) = longPreferencesKey("widget_$id")

    val ajustes: Flow<Ajustes> = contexto.almacen.data.map { p ->
        Ajustes(
            pausado = p[pausado] ?: false,
            ventanaMs = p[ventana] ?: Ajustes.VENTANA_DEFECTO,
            largaMs = p[larga] ?: Ajustes.LARGA_DEFECTO,
            tiles = List(Ajustes.NUM_TILES) { i -> p[tile(i)] },
            mantenerActivo = p[mantener] ?: true,
            sensibilidadAgitar = p[sensAgitar] ?: Ajustes.SENSIBILIDAD_DEFECTO,
            sensibilidadToque = p[sensToque] ?: Ajustes.SENSIBILIDAD_DEFECTO,
        )
    }

    private suspend fun editar(bloque: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        contexto.almacen.edit { bloque(it) }
    }

    suspend fun pausar(valor: Boolean) = editar { it[pausado] = valor }
    suspend fun fijarVentana(ms: Int) = editar { it[ventana] = ms }
    suspend fun fijarLarga(ms: Int) = editar { it[larga] = ms }
    suspend fun mantenerActivo(valor: Boolean) = editar { it[mantener] = valor }
    suspend fun fijarSensibilidadAgitar(valor: Int) = editar { it[sensAgitar] = valor.coerceIn(1, 5) }
    suspend fun fijarSensibilidadToque(valor: Int) = editar { it[sensToque] = valor.coerceIn(1, 5) }

    suspend fun asignarTile(indice: Int, mapeoId: Long?) = editar {
        if (mapeoId == null) {
            it.remove(tile(indice))
        } else {
            it[tile(indice)] = mapeoId
        }
    }

    suspend fun tileAsignado(indice: Int): Long? = contexto.almacen.data.first()[tile(indice)]

    suspend fun widgetAsignado(widgetId: Int): Long? = contexto.almacen.data.first()[widget(widgetId)]

    suspend fun asignarWidget(widgetId: Int, mapeoId: Long) = editar { it[widget(widgetId)] = mapeoId }

    suspend fun quitarWidget(widgetId: Int) = editar { it.remove(widget(widgetId)) }

    /** Al borrar un atajo, se libera de los Ajustes rápidos y widgets donde estuviera. */
    suspend fun olvidarMapeo(mapeoId: Long) = editar { p ->
        val claves: List<Preferences.Key<*>> = p.asMap().filter { (k, v) ->
            (k.name.startsWith("tile_") || k.name.startsWith("widget_")) && v == mapeoId
        }.keys.toList()
        claves.forEach { p.remove(it) }
    }
}
