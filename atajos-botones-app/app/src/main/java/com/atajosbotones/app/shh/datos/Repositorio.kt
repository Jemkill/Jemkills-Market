package com.atajosbotones.app.shh.datos

import android.content.Context
import com.atajosbotones.app.shh.logica.ContactoAgenda
import com.atajosbotones.app.shh.logica.Notificaciones
import com.atajosbotones.app.shh.logica.Programador
import com.atajosbotones.app.shh.servicio.ModoTileService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Punto único de acceso a los datos locales (Room + DataStore). Nada sale del dispositivo. */
class Repositorio(contexto: Context) {
    private val app = contexto.applicationContext
    val db: BaseDatos = BaseDatos.crear(app)
    val prefs = Preferencias(app)
    private val cerrojoPerfil = Mutex()

    val estado: Flow<EstadoModo> = prefs.estado
    val perfiles: Flow<List<Perfil>> = db.perfiles().todos()
    val eventos: Flow<List<EventoSilenciado>> = db.eventos().todos()
    val horarios: Flow<List<Horario>> = db.horarios().todos()

    private val perfilIdActual: Flow<Long> = estado.map { it.perfilId }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val contactosActuales: Flow<List<ContactoSilenciado>> =
        perfilIdActual.flatMapLatest { db.contactos().dePerfil(it) }

    val perfilActual: Flow<Perfil?> =
        combine(perfilIdActual, perfiles) { id, lista -> lista.firstOrNull { it.id == id } ?: lista.firstOrNull() }

    /** Garantiza que hay al menos un perfil y que el perfil elegido existe. Devuelve el perfil actual. */
    suspend fun asegurarPerfil(): Perfil = cerrojoPerfil.withLock {
        var lista = db.perfiles().lista()
        if (lista.isEmpty()) {
            val id = db.perfiles().insertar(Perfil(nombre = "Concentración"))
            lista = listOf(Perfil(id = id, nombre = "Concentración"))
        }
        val elegido = prefs.estado.first().perfilId
        val perfil = lista.firstOrNull { it.id == elegido } ?: lista.first()
        if (perfil.id != elegido) prefs.elegirPerfil(perfil.id)
        perfil
    }

    suspend fun crearPerfil(nombre: String): Long {
        val id = db.perfiles().insertar(Perfil(nombre = nombre.trim()))
        elegirPerfil(id)
        return id
    }

    suspend fun renombrarPerfil(perfil: Perfil, nombre: String) {
        db.perfiles().actualizar(perfil.copy(nombre = nombre.trim()))
        refrescarEstadoVisible()
    }

    suspend fun borrarPerfil(perfil: Perfil) {
        db.perfiles().borrar(perfil)
        com.atajosbotones.app.logica.Modos.borrar(app, perfil.id)
        asegurarPerfil()
        Programador.reprogramar(app)
        refrescarEstadoVisible()
    }

    suspend fun elegirPerfil(id: Long) {
        prefs.elegirPerfil(id)
        refrescarEstadoVisible()
    }

    /** Sustituye la selección de contactos del perfil por [seleccion]. */
    suspend fun guardarContactos(perfilId: Long, seleccion: List<ContactoAgenda>) {
        val actuales = db.contactos().listaDePerfil(perfilId)
        val nuevasClaves = seleccion.map { it.clave }.toSet()
        val quitar = actuales.map { it.claveAgenda }.filter { it !in nuevasClaves }
        if (quitar.isNotEmpty()) db.contactos().borrarClaves(perfilId, quitar)
        val porClave = actuales.associateBy { it.claveAgenda }
        db.contactos().insertar(
            seleccion.map { c ->
                ContactoSilenciado(
                    id = porClave[c.clave]?.id ?: 0,
                    perfilId = perfilId,
                    claveAgenda = c.clave,
                    nombre = c.nombre,
                    numeros = c.numeros.joinToString(";"),
                )
            },
        )
        refrescarEstadoVisible()
    }

    suspend fun quitarContacto(contacto: ContactoSilenciado) {
        db.contactos().borrar(contacto)
        refrescarEstadoVisible()
    }

    suspend fun registrarEvento(evento: EventoSilenciado) {
        db.eventos().insertar(evento)
    }

    suspend fun vaciarBandeja() = db.eventos().borrarTodo()

    suspend fun borrarDeContacto(contacto: String) = db.eventos().borrarDeContacto(contacto)

    suspend fun guardarHorario(horario: Horario) {
        if (horario.id == 0L) db.horarios().insertar(horario) else db.horarios().actualizar(horario)
        Programador.reprogramar(app)
    }

    suspend fun borrarHorario(horario: Horario) {
        db.horarios().borrar(horario)
        Programador.reprogramar(app)
    }

    /** Actualiza la notificación persistente y el icono del Centro de control. */
    suspend fun refrescarEstadoVisible() {
        if (estado.first().activo) Notificaciones.mostrarPersistente(app)
        ModoTileService.refrescar(app)
    }
}
