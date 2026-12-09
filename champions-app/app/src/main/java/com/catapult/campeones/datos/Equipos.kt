package com.catapult.campeones.datos

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Miembro(
    val pokemonId: Int,
    /** Nombre del Pokémon al guardarlo, para encontrarlo aunque la web cambie los números. */
    val nombre: String? = null,
    val objeto: String? = null,
    val habilidad: String? = null,
    val naturaleza: String = "Hardy",
    val movimientos: List<String> = emptyList(),
    val puntos: Seis = Seis.CERO,
    val mote: String? = null,
)

data class Equipo(
    val id: String = UUID.randomUUID().toString(),
    val nombre: String = "Equipo nuevo",
    val dobles: Boolean = true,
    /** Seis huecos; null = vacío. */
    val miembros: List<Miembro?> = List(6) { null },
    val modificado: Long = System.currentTimeMillis(),
) {
    val llenos get() = miembros.filterNotNull()
}

/** Equipos guardados en un archivo JSON dentro de la app. Todo en local. */
class Equipos private constructor(private val archivo: File) {

    private val _lista = MutableStateFlow(leer())
    val lista: StateFlow<List<Equipo>> = _lista

    fun guardar(e: Equipo) {
        val nuevo = e.copy(modificado = System.currentTimeMillis())
        val actual = _lista.value
        _lista.value = if (actual.any { it.id == e.id }) actual.map { if (it.id == e.id) nuevo else it } else actual + nuevo
        escribir()
    }

    fun borrar(id: String) {
        _lista.value = _lista.value.filterNot { it.id == id }
        escribir()
    }

    fun equipo(id: String) = _lista.value.firstOrNull { it.id == id }

    private fun leer(): List<Equipo> = try {
        if (!archivo.exists()) emptyList() else {
            val a = JSONArray(archivo.readText())
            (0 until a.length()).map { aEquipo(a.getJSONObject(it)) }
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun escribir() {
        val a = JSONArray()
        _lista.value.forEach { a.put(aJson(it)) }
        val tmp = File(archivo.parentFile, archivo.name + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(archivo)
    }

    companion object {
        @Volatile private var instancia: Equipos? = null
        fun de(ctx: Context): Equipos = instancia ?: synchronized(this) {
            instancia ?: Equipos(File(ctx.filesDir, "equipos.json")).also { instancia = it }
        }

        fun aJson(e: Equipo): JSONObject = JSONObject().apply {
            put("id", e.id)
            put("nombre", e.nombre)
            put("dobles", e.dobles)
            put("modificado", e.modificado)
            put("miembros", JSONArray().apply {
                e.miembros.forEach { m ->
                    if (m == null) put(JSONObject.NULL) else put(JSONObject().apply {
                        put("id", m.pokemonId)
                        put("nombre", m.nombre ?: JSONObject.NULL)
                        put("objeto", m.objeto ?: JSONObject.NULL)
                        put("habilidad", m.habilidad ?: JSONObject.NULL)
                        put("naturaleza", m.naturaleza)
                        put("mote", m.mote ?: JSONObject.NULL)
                        put("movimientos", JSONArray(m.movimientos))
                        put("puntos", JSONArray(m.puntos.v))
                    })
                }
            })
        }

        fun aEquipo(o: JSONObject): Equipo {
            fun t(j: JSONObject, k: String) = if (j.isNull(k)) null else j.optString(k)
            val ms = o.optJSONArray("miembros") ?: JSONArray()
            val miembros = (0 until 6).map { i ->
                if (i >= ms.length() || ms.isNull(i)) null else {
                    val m = ms.getJSONObject(i)
                    val mv = m.optJSONArray("movimientos") ?: JSONArray()
                    val pt = m.optJSONArray("puntos") ?: JSONArray()
                    Miembro(
                        pokemonId = m.getInt("id"),
                        nombre = t(m, "nombre"),
                        objeto = t(m, "objeto"),
                        habilidad = t(m, "habilidad"),
                        naturaleza = m.optString("naturaleza", "Hardy"),
                        movimientos = (0 until mv.length()).map { mv.getString(it) },
                        puntos = Seis(List(6) { if (it < pt.length()) pt.getInt(it) else 0 }),
                        mote = t(m, "mote"),
                    )
                }
            }
            return Equipo(
                id = o.optString("id", UUID.randomUUID().toString()),
                nombre = o.optString("nombre", "Equipo"),
                dobles = o.optBoolean("dobles", true),
                miembros = miembros,
                modificado = o.optLong("modificado", System.currentTimeMillis()),
            )
        }
    }
}

/**
 * Texto de equipos en el formato de Pokémon Showdown (el que usan casi todas las webs para copiar y pegar).
 * Los puntos de estadística se escriben en una línea «SPs:». Al importar se aceptan también «EVs:»: si los
 * números son de EVs de siempre (más de 32 en alguna o más de 66 en total) se pasan a puntos (8 EVs ≈ 1 punto).
 */
object Showdown {

    fun exportar(e: Equipo, d: Datos): String =
        e.llenos.map { exportar(it, d) }.filter { it.isNotEmpty() }.joinToString("\n\n")

    fun exportar(m: Miembro, d: Datos): String {
        val p = d.pokemonDe(m) ?: return ""
        val especie = p.nombreShowdown ?: p.nombre
        return buildString {
            append(if (m.mote.isNullOrBlank()) especie else "${m.mote} ($especie)")
            m.objeto?.let { append(" @ ").append(it) }
            append('\n')
            m.habilidad?.let { append("Ability: ").append(it).append('\n') }
            append("Level: ").append(Champions.NIVEL).append('\n')
            val sp = Stat.entries.filter { m.puntos[it] > 0 }.joinToString(" / ") { "${m.puntos[it]} ${it.showdown}" }
            if (sp.isNotEmpty()) append("SPs: ").append(sp).append('\n')
            append(m.naturaleza).append(" Nature")
            m.movimientos.forEach { append("\n- ").append(it) }
        }
    }

    data class Resultado(val miembros: List<Miembro>, val avisos: List<String>)

    fun importar(texto: String, d: Datos): Resultado {
        val avisos = mutableListOf<String>()
        val bloques = texto.replace("\r", "").split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val miembros = bloques.mapNotNull { importarBloque(it, d, avisos) }
        return Resultado(miembros.take(6), avisos)
    }

    private fun importarBloque(bloque: String, d: Datos, avisos: MutableList<String>): Miembro? {
        val lineas = bloque.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("===") }
        if (lineas.isEmpty()) return null
        var cabecera = lineas.first()
        var objeto: String? = null
        if ("@" in cabecera) {
            objeto = cabecera.substringAfterLast("@").trim()
            cabecera = cabecera.substringBeforeLast("@").trim()
        }
        // Quitar el sexo «(M)» / «(F)» y separar el mote: «Mote (Especie)».
        cabecera = cabecera.replace(Regex("\\((M|F)\\)\\s*$"), "").trim()
        var mote: String? = null
        val conMote = Regex("^(.*)\\(([^()]+)\\)$").find(cabecera)
        var especie = cabecera
        if (conMote != null) {
            mote = conMote.groupValues[1].trim().ifEmpty { null }
            especie = conMote.groupValues[2].trim()
        }
        val p = buscarPokemon(especie, d)
        if (p == null) {
            avisos += "No está en Champions: $especie"
            return null
        }
        var m = Miembro(pokemonId = p.id, nombre = p.nombre, mote = mote)
        if (objeto != null) {
            val o = d.buscarObjeto(objeto)
            if (o == null) avisos += "${p.nombre}: objeto desconocido «$objeto»" else m = m.copy(objeto = o)
        }
        val movimientos = mutableListOf<String>()
        var puntos: Seis? = null
        var evs: Seis? = null
        for (l in lineas.drop(1)) {
            when {
                l.startsWith("Ability:", true) || l.startsWith("Habilidad:", true) -> {
                    val h = l.substringAfter(":").trim()
                    val n = d.buscarHabilidad(p, h)
                    if (n == null) avisos += "${p.nombre}: habilidad desconocida «$h»" else m = m.copy(habilidad = n)
                }
                l.startsWith("SPs:", true) || l.startsWith("SP:", true) -> puntos = leerStats(l.substringAfter(":"))
                l.startsWith("EVs:", true) -> evs = leerStats(l.substringAfter(":"))
                l.endsWith(" Nature", true) || l.startsWith("Naturaleza", true) -> {
                    val n = l.removeSuffix(" Nature").removeSuffix(" nature").removePrefix("Naturaleza").trim(' ', ':')
                    Naturalezas.buscar(n, d)?.let { m = m.copy(naturaleza = it) }
                }
                l.startsWith("-") || l.startsWith("~") -> {
                    val nombre = l.drop(1).trim().replace(Regex("\\s*\\[.*]$"), "")
                    val mv = d.buscarMovimiento(nombre)
                    when {
                        mv == null -> avisos += "${p.nombre}: movimiento desconocido «$nombre»"
                        mv !in p.movimientos -> {
                            avisos += "${p.nombre}: no aprende ${d.nombreMovimiento(mv)} en Champions"
                            movimientos += mv
                        }
                        else -> movimientos += mv
                    }
                }
            }
        }
        val sp = puntos ?: evs?.let { e ->
            if (e.v.any { it > Champions.PUNTOS_MAXIMOS } || e.total > Champions.PUNTOS_TOTALES)
                Seis(e.v.map { ((it + 4) / 8).coerceAtMost(Champions.PUNTOS_MAXIMOS) }) else e
        } ?: Seis.CERO
        return m.copy(
            movimientos = movimientos.distinct().take(4),
            puntos = ajustarPuntos(sp),
            habilidad = m.habilidad ?: p.habilidades.firstOrNull()?.nombre,
        )
    }

    /** Recorta los puntos para que cumplan las reglas (32 por stat, 66 en total). */
    fun ajustarPuntos(s: Seis): Seis {
        val v = s.v.map { it.coerceIn(0, Champions.PUNTOS_MAXIMOS) }.toMutableList()
        var sobra = v.sum() - Champions.PUNTOS_TOTALES
        for (i in 5 downTo 0) {
            if (sobra <= 0) break
            val quita = minOf(sobra, v[i])
            v[i] -= quita
            sobra -= quita
        }
        return Seis(v)
    }

    private fun leerStats(texto: String): Seis {
        var r = Seis.CERO
        texto.split("/").forEach { parte ->
            val trozos = parte.trim().split(Regex("\\s+"))
            if (trozos.size >= 2) {
                val n = trozos[0].toIntOrNull() ?: return@forEach
                val stat = Stat.entries.firstOrNull {
                    it.showdown.equals(trozos[1], true) || it.corto.equals(trozos[1], true)
                } ?: return@forEach
                r = r.con(stat, n)
            }
        }
        return r
    }

    private fun buscarPokemon(especie: String, d: Datos): Pokemon? {
        d.pokemonPorNombre(especie)?.let { return it }
        // «Charizard-Mega-Y», «Garchomp-Mega»: el Pokémon base (la mega sale de la piedra).
        val sinMega = especie.replace(Regex("-Mega(-[XYZ])?$", RegexOption.IGNORE_CASE), "")
        d.pokemonPorNombre(sinMega)?.let { return it }
        // «Ninetales-Alola» → «Alolan Ninetales», etc.
        val regiones = mapOf("Alola" to "Alolan", "Galar" to "Galarian", "Hisui" to "Hisuian", "Paldea" to "Paldean")
        for ((suf, pre) in regiones) {
            if (sinMega.endsWith("-$suf", true)) d.pokemonPorNombre("$pre ${sinMega.dropLast(suf.length + 1)}")?.let { return it }
        }
        // «Basculegion» → «Basculegion-M», «Meowstic» → «Meowstic-M».
        return d.pokemonPorNombre("$sinMega-M") ?: d.pokemon.firstOrNull { it.nombre.startsWith("$sinMega-") }
    }
}
