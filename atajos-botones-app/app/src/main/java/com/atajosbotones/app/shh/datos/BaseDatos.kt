package com.atajosbotones.app.shh.datos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Un perfil de modo (p. ej. «Trabajo», «Dormir») con su propia lista de contactos. */
@Entity(tableName = "perfiles")
data class Perfil(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
)

/** Contacto de la agenda silenciado dentro de un perfil. */
@Entity(
    tableName = "contactos",
    foreignKeys = [
        ForeignKey(
            entity = Perfil::class,
            parentColumns = ["id"],
            childColumns = ["perfilId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["perfilId", "claveAgenda"], unique = true)],
)
data class ContactoSilenciado(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val perfilId: Long,
    /** LOOKUP_KEY de la agenda. */
    val claveAgenda: String,
    val nombre: String,
    /** Números normalizados (solo dígitos) separados por «;». */
    val numeros: String,
)

fun ContactoSilenciado.listaNumeros(): List<String> =
    numeros.split(';').map { it.trim() }.filter { it.isNotEmpty() }

/** Algo que se ha silenciado: un mensaje o una llamada. */
@Entity(tableName = "eventos", indices = [Index("hora")])
data class EventoSilenciado(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Nombre del enum [com.atajosbotones.app.shh.logica.Origen]. */
    val origen: String,
    /** Paquete de la app que envió la notificación (vacío en llamadas). */
    val paquete: String,
    /** Remitente tal y como aparecía en la notificación o número que llamó. */
    val remitente: String,
    /** Nombre del contacto silenciado con el que coincidió. */
    val contacto: String,
    val numero: String?,
    val texto: String,
    val hora: Long,
)

/** Programación horaria de un perfil. */
@Entity(
    tableName = "horarios",
    foreignKeys = [
        ForeignKey(
            entity = Perfil::class,
            parentColumns = ["id"],
            childColumns = ["perfilId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("perfilId")],
)
data class Horario(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val perfilId: Long,
    /** Máscara de días: bit 0 = lunes … bit 6 = domingo. */
    val dias: Int,
    /** Minutos desde medianoche. */
    val inicio: Int,
    val fin: Int,
    val habilitado: Boolean = true,
)

@Dao
interface PerfilDao {
    @Query("SELECT * FROM perfiles ORDER BY id")
    fun todos(): Flow<List<Perfil>>

    @Query("SELECT * FROM perfiles ORDER BY id")
    suspend fun lista(): List<Perfil>

    @Query("SELECT * FROM perfiles WHERE id = :id")
    suspend fun porId(id: Long): Perfil?

    @Insert
    suspend fun insertar(perfil: Perfil): Long

    @Update
    suspend fun actualizar(perfil: Perfil)

    @Delete
    suspend fun borrar(perfil: Perfil)
}

@Dao
interface ContactoDao {
    @Query("SELECT * FROM contactos WHERE perfilId = :perfilId ORDER BY nombre COLLATE NOCASE")
    fun dePerfil(perfilId: Long): Flow<List<ContactoSilenciado>>

    @Query("SELECT * FROM contactos WHERE perfilId = :perfilId ORDER BY nombre COLLATE NOCASE")
    suspend fun listaDePerfil(perfilId: Long): List<ContactoSilenciado>

    @Query("SELECT COUNT(*) FROM contactos WHERE perfilId = :perfilId")
    suspend fun contar(perfilId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertar(contactos: List<ContactoSilenciado>)

    @Delete
    suspend fun borrar(contacto: ContactoSilenciado)

    @Query("DELETE FROM contactos WHERE perfilId = :perfilId AND claveAgenda IN (:claves)")
    suspend fun borrarClaves(perfilId: Long, claves: List<String>)
}

@Dao
interface EventoDao {
    @Query("SELECT * FROM eventos ORDER BY hora DESC")
    fun todos(): Flow<List<EventoSilenciado>>

    @Query("SELECT * FROM eventos WHERE hora >= :desde ORDER BY hora")
    suspend fun desde(desde: Long): List<EventoSilenciado>

    @Insert
    suspend fun insertar(evento: EventoSilenciado): Long

    @Query("DELETE FROM eventos")
    suspend fun borrarTodo()

    @Query("DELETE FROM eventos WHERE contacto = :contacto")
    suspend fun borrarDeContacto(contacto: String)
}

@Dao
interface HorarioDao {
    @Query("SELECT * FROM horarios ORDER BY inicio")
    fun todos(): Flow<List<Horario>>

    @Query("SELECT * FROM horarios")
    suspend fun lista(): List<Horario>

    @Insert
    suspend fun insertar(horario: Horario): Long

    @Update
    suspend fun actualizar(horario: Horario)

    @Delete
    suspend fun borrar(horario: Horario)
}

@Database(
    entities = [Perfil::class, ContactoSilenciado::class, EventoSilenciado::class, Horario::class],
    version = 1,
    exportSchema = false,
)
abstract class BaseDatos : RoomDatabase() {
    abstract fun perfiles(): PerfilDao
    abstract fun contactos(): ContactoDao
    abstract fun eventos(): EventoDao
    abstract fun horarios(): HorarioDao

    companion object {
        fun crear(contexto: Context): BaseDatos =
            Room.databaseBuilder(contexto, BaseDatos::class.java, "modo_silencio.db").build()
    }
}
