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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

@Entity(tableName = "rutinas")
data class RutinaEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val activa: Boolean,
    val disparador: String?,
    val pasos: String,
    val preguntar: Boolean,
    val notificar: Boolean,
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

@Dao
interface RutinaDao {
    @Query("SELECT * FROM rutinas ORDER BY creado")
    fun observar(): Flow<List<RutinaEntidad>>

    @Query("SELECT * FROM rutinas ORDER BY creado")
    suspend fun todas(): List<RutinaEntidad>

    @Query("SELECT * FROM rutinas WHERE id = :id")
    suspend fun obtener(id: Long): RutinaEntidad?

    @Insert
    suspend fun insertar(r: RutinaEntidad): Long

    @Update
    suspend fun actualizar(r: RutinaEntidad)

    @Query("UPDATE rutinas SET activa = :activa WHERE id = :id")
    suspend fun activar(id: Long, activa: Boolean)

    @Query("DELETE FROM rutinas WHERE id = :id")
    suspend fun borrar(id: Long)
}

@Database(entities = [MapeoEntidad::class, RutinaEntidad::class], version = 2, exportSchema = false)
abstract class BaseDatos : RoomDatabase() {
    abstract fun mapeos(): MapeoDao
    abstract fun rutinas(): RutinaDao

    companion object {
        /** Versión 2: tabla de rutinas automáticas (los atajos se conservan). */
        private val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rutinas` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`nombre` TEXT NOT NULL, " +
                        "`activa` INTEGER NOT NULL, " +
                        "`disparador` TEXT, " +
                        "`pasos` TEXT NOT NULL, " +
                        "`preguntar` INTEGER NOT NULL, " +
                        "`notificar` INTEGER NOT NULL, " +
                        "`creado` INTEGER NOT NULL)",
                )
            }
        }

        fun crear(contexto: Context): BaseDatos =
            Room.databaseBuilder(contexto, BaseDatos::class.java, "atajos.db")
                .addMigrations(MIGRACION_1_2)
                .build()
    }
}

class Repositorio(private val dao: MapeoDao, private val daoRutinas: RutinaDao) {
    // ----- Atajos de botones -----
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

    // ----- Rutinas automáticas -----
    val rutinas: Flow<List<Rutina>> = daoRutinas.observar().map { lista -> lista.map { it.aModelo() } }

    suspend fun todasLasRutinas(): List<Rutina> = daoRutinas.todas().map { it.aModelo() }

    suspend fun obtenerRutina(id: Long): Rutina? = daoRutinas.obtener(id)?.aModelo()

    suspend fun guardarRutina(r: Rutina): Long =
        if (r.id == 0L) {
            daoRutinas.insertar(r.aEntidad())
        } else {
            daoRutinas.actualizar(r.aEntidad())
            r.id
        }

    suspend fun activarRutina(id: Long, activa: Boolean) = daoRutinas.activar(id, activa)

    suspend fun borrarRutina(id: Long) = daoRutinas.borrar(id)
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

private fun RutinaEntidad.aModelo() = Rutina(
    id = id,
    nombre = nombre,
    activa = activa,
    disparador = CodecDisparadorRutina.deJson(disparador),
    pasos = CodecPasos.deJson(pasos),
    preguntar = preguntar,
    notificar = notificar,
    creado = creado,
)

private fun Rutina.aEntidad() = RutinaEntidad(
    id = id,
    nombre = nombre,
    activa = activa,
    disparador = CodecDisparadorRutina.aJson(disparador),
    pasos = CodecPasos.aJson(pasos),
    preguntar = preguntar,
    notificar = notificar,
    creado = creado,
)
