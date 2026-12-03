package com.atajosbotones.app.shh.datos

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.almacen by preferencesDataStore(name = "shh_ajustes") // «ajustes» ya lo usa Clic Clac

/** Estado global del modo, guardado con DataStore. */
data class EstadoModo(
    val activo: Boolean,
    val perfilId: Long,
    /** Momento en el que se activó por última vez (para el resumen). */
    val activoDesde: Long,
    /** true si lo activó la programación horaria (y por tanto puede desactivarlo). */
    val porHorario: Boolean,
    val configuracionHecha: Boolean,
)

class Preferencias(contexto: Context) {
    private val almacen = contexto.applicationContext.almacen

    private object Claves {
        val ACTIVO = booleanPreferencesKey("activo")
        val PERFIL = longPreferencesKey("perfil")
        val DESDE = longPreferencesKey("activo_desde")
        val POR_HORARIO = booleanPreferencesKey("por_horario")
        val CONFIGURACION = booleanPreferencesKey("configuracion_hecha")
    }

    val estado: Flow<EstadoModo> = almacen.data.map { p ->
        EstadoModo(
            activo = p[Claves.ACTIVO] ?: false,
            perfilId = p[Claves.PERFIL] ?: 0L,
            activoDesde = p[Claves.DESDE] ?: 0L,
            porHorario = p[Claves.POR_HORARIO] ?: false,
            configuracionHecha = p[Claves.CONFIGURACION] ?: false,
        )
    }

    suspend fun activar(porHorario: Boolean, perfilId: Long?) {
        almacen.edit { p ->
            p[Claves.ACTIVO] = true
            p[Claves.DESDE] = System.currentTimeMillis()
            p[Claves.POR_HORARIO] = porHorario
            if (perfilId != null) p[Claves.PERFIL] = perfilId
        }
    }

    suspend fun desactivar() {
        almacen.edit { p ->
            p[Claves.ACTIVO] = false
            p[Claves.POR_HORARIO] = false
        }
    }

    suspend fun elegirPerfil(id: Long) {
        almacen.edit { it[Claves.PERFIL] = id }
    }

    suspend fun marcarConfiguracionHecha() {
        almacen.edit { it[Claves.CONFIGURACION] = true }
    }
}
