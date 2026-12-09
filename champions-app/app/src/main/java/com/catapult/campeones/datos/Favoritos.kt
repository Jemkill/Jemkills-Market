package com.catapult.campeones.datos

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Pokémon marcado con la estrella. Se guarda también el nombre para encontrarlo aunque la web cambie los números. */
data class PokemonFavorito(val id: Int, val nombre: String?)

/** Un set guardado por el usuario (objeto, habilidad, naturaleza, movimientos y puntos) listo para meter en un equipo. */
data class SetGuardado(
    val id: String = UUID.randomUUID().toString(),
    val nombre: String,
    val miembro: Miembro,
    val modificado: Long = System.currentTimeMillis(),
)

/** Favoritos y sets guardados, en un archivo JSON dentro de la app (todo en local). */
class Favoritos private constructor(private val archivo: File) {

    private val _pokemon = MutableStateFlow<List<PokemonFavorito>>(emptyList())
    val pokemon: StateFlow<List<PokemonFavorito>> = _pokemon
    private val _sets = MutableStateFlow<List<SetGuardado>>(emptyList())
    val sets: StateFlow<List<SetGuardado>> = _sets

    init { leer() }

    fun esFavorito(p: Pokemon) = _pokemon.value.any { it.id == p.id || it.nombre == p.nombre }

    fun marcar(p: Pokemon, si: Boolean) {
        val sin = _pokemon.value.filterNot { it.id == p.id || it.nombre == p.nombre }
        _pokemon.value = if (si) sin + PokemonFavorito(p.id, p.nombre) else sin
        escribir()
    }

    /** Guarda (o actualiza) un set; su Pokémon pasa a favoritos si no lo estaba. */
    fun guardarSet(s: SetGuardado, p: Pokemon?) {
        val nuevo = s.copy(modificado = System.currentTimeMillis())
        val actual = _sets.value
        _sets.value = if (actual.any { it.id == s.id }) actual.map { if (it.id == s.id) nuevo else it } else actual + nuevo
        if (p != null && !esFavorito(p)) _pokemon.value = _pokemon.value + PokemonFavorito(p.id, p.nombre)
        escribir()
    }

    fun borrarSet(id: String) {
        _sets.value = _sets.value.filterNot { it.id == id }
        escribir()
    }

    fun set(id: String) = _sets.value.firstOrNull { it.id == id }

    private fun leer() {
        try {
            if (!archivo.exists()) return
            val o = JSONObject(archivo.readText())
            val ps = o.optJSONArray("pokemon") ?: JSONArray()
            _pokemon.value = (0 until ps.length()).map {
                val j = ps.getJSONObject(it)
                PokemonFavorito(j.getInt("id"), if (j.isNull("nombre")) null else j.optString("nombre"))
            }
            val ss = o.optJSONArray("sets") ?: JSONArray()
            _sets.value = (0 until ss.length()).map {
                val j = ss.getJSONObject(it)
                SetGuardado(
                    id = j.optString("id", UUID.randomUUID().toString()),
                    nombre = j.optString("nombre", "Set"),
                    miembro = Equipos.miembroDe(j.getJSONObject("miembro")),
                    modificado = j.optLong("modificado", System.currentTimeMillis()),
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun escribir() {
        val o = JSONObject()
        o.put("pokemon", JSONArray().apply {
            _pokemon.value.forEach { put(JSONObject().put("id", it.id).put("nombre", it.nombre ?: JSONObject.NULL)) }
        })
        o.put("sets", JSONArray().apply {
            _sets.value.forEach {
                put(JSONObject().put("id", it.id).put("nombre", it.nombre).put("modificado", it.modificado)
                    .put("miembro", Equipos.miembroAJson(it.miembro)))
            }
        })
        val tmp = File(archivo.parentFile, archivo.name + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(archivo)
    }

    companion object {
        @Volatile private var instancia: Favoritos? = null
        fun de(ctx: Context): Favoritos = instancia ?: synchronized(this) {
            instancia ?: Favoritos(File(ctx.filesDir, "favoritos.json")).also { instancia = it }
        }
    }
}

/**
 * Roles para filtrar, calculados igual que en el creador de equipos de championslab: por las estadísticas
 * base y por los movimientos de sus sets más usados.
 */
enum class Rol(val nombre: String) {
    ATACANTE_FISICO("Atacante físico"),
    ATACANTE_ESPECIAL("Atacante especial"),
    TANQUE_FISICO("Tanque físico"),
    TANQUE_ESPECIAL("Tanque especial"),
    APOYO("Apoyo"),
    CONTROL_VELOCIDAD("Control de velocidad"),
    REDIRECCION("Redirección"),
    ESPACIO_RARO("Espacio Raro"),
    POTENCIADOR("Se potencia"),
    ;

    companion object {
        private val redireccion = setOf("Follow Me", "Rage Powder")
        private val espacioRaro = setOf("Trick Room")
        private val velocidad = setOf("Tailwind", "Icy Wind", "Electroweb", "Thunder Wave", "Sticky Web", "Bulldoze")
        private val potenciar = setOf(
            "Swords Dance", "Dragon Dance", "Nasty Plot", "Calm Mind", "Shell Smash", "Belly Drum", "Quiver Dance",
            "Bulk Up", "Iron Defense", "Coil", "Victory Dance", "Tidy Up",
        )

        fun de(p: Pokemon, sets: List<SetSugerido>): Set<Rol> {
            val r = mutableSetOf<Rol>()
            val s = p.stats
            val rapido = s[Stat.VEL] >= 60
            if (s[Stat.ATQ] >= 100 && rapido) r += ATACANTE_FISICO
            if (s[Stat.ATE] >= 100 && rapido) r += ATACANTE_ESPECIAL
            if (s[Stat.PS] * s[Stat.DEF] >= 8000) r += TANQUE_FISICO
            if (s[Stat.PS] * s[Stat.DFE] >= 8000) r += TANQUE_ESPECIAL
            for (set in sets) {
                val m = set.movimientos
                if (m.any { it in redireccion }) r += REDIRECCION
                if (m.any { it in espacioRaro }) r += ESPACIO_RARO
                if (m.any { it in velocidad }) r += CONTROL_VELOCIDAD
                if (m.any { it in potenciar }) r += POTENCIADOR
                if ("Fake Out" in m || "Helping Hand" in m) r += APOYO
            }
            if (s[Stat.VEL] <= 55 && maxOf(s[Stat.ATQ], s[Stat.ATE]) >= 100) r += ESPACIO_RARO
            return r
        }
    }
}
