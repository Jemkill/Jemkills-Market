package com.atajosbotones.app.datos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "mapeos")
data class MapeoEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val activo: Boolean,
    val disparador: String?,
    val pasos: String,
    val pedirDesbloqueo: Boolean,
    val vibrar: Boolean,
    val creado: Long,
)

@Dao
interface MapeoDao {
    @Query("SELECT * FROM mapeos ORDER BY creado")
    fun observar(): Flow<List<MapeoEntidad>>

    @Query("SELECT * FROM mapeos WHERE id = :id")
    suspend fun obtener(id: Long): MapeoEntidad?

    @Insert
    suspend fun insertar(m: MapeoEntidad): Long

    @Update
    suspend fun actualizar(m: MapeoEntidad)

    @Query("UPDATE mapeos SET activo = :activo WHERE id = :id")
    suspend fun activar(id: Long, activo: Boolean)

    @Query("DELETE FROM mapeos WHERE id = :id")
    suspend fun borrar(id: Long)
}

@Database(entities = [MapeoEntidad::class], version = 1, exportSchema = false)
abstract class BaseDatos : RoomDatabase() {
    abstract fun mapeos(): MapeoDao

    companion object {
        fun crear(contexto: Context): BaseDatos =
            Room.databaseBuilder(contexto, BaseDatos::class.java, "atajos.db").build()
    }
}

class Repositorio(private val dao: MapeoDao) {
    val mapeos: Flow<List<Mapeo>> = dao.observar().map { lista -> lista.map { it.aModelo() } }

    suspend fun obtener(id: Long): Mapeo? = dao.obtener(id)?.aModelo()

    /** Devuelve el id con el que queda guardado. */
    suspend fun guardar(m: Mapeo): Long =
        if (m.id == 0L) {
            dao.insertar(m.aEntidad())
        } else {
            dao.actualizar(m.aEntidad())
            m.id
        }

    suspend fun activar(id: Long, activo: Boolean) = dao.activar(id, activo)

    suspend fun borrar(id: Long) = dao.borrar(id)
}

private fun MapeoEntidad.aModelo() = Mapeo(
    id = id,
    nombre = nombre,
    activo = activo,
    disparador = Disparador.desde(disparador),
    pasos = CodecPasos.deJson(pasos),
    pedirDesbloqueo = pedirDesbloqueo,
    vibrar = vibrar,
    creado = creado,
)

private fun Mapeo.aEntidad() = MapeoEntidad(
    id = id,
    nombre = nombre,
    activo = activo,
    disparador = disparador?.clave,
    pasos = CodecPasos.aJson(pasos),
    pedirDesbloqueo = pedirDesbloqueo,
    vibrar = vibrar,
    creado = creado,
)
