package com.catapult.campeones.datos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Las seis estadísticas, en el orden de siempre. Las claves son las del JSON. */
enum class Stat(val clave: String, val corto: String, val largo: String) {
    PS("hp", "PS", "PS"),
    ATQ("attack", "Atq", "Ataque"),
    DEF("defense", "Def", "Defensa"),
    ATE("spAtk", "AtE", "Ataque Esp."),
    DFE("spDef", "DfE", "Defensa Esp."),
    VEL("speed", "Vel", "Velocidad");

    /** Abreviatura del formato de texto de Showdown. */
    val showdown: String get() = when (this) {
        PS -> "HP"; ATQ -> "Atk"; DEF -> "Def"; ATE -> "SpA"; DFE -> "SpD"; VEL -> "Spe"
    }
}

/** Seis números, uno por estadística. */
data class Seis(val v: List<Int>) {
    operator fun get(s: Stat) = v[s.ordinal]
    val total get() = v.sum()
    fun con(s: Stat, valor: Int) = Seis(v.toMutableList().also { it[s.ordinal] = valor })

    companion object {
        val CERO = Seis(List(6) { 0 })
        fun de(o: JSONObject?) = if (o == null) CERO else Seis(Stat.entries.map { o.optInt(it.clave, 0) })
    }
}

data class Habilidad(val nombre: String, val descripcion: String, val oculta: Boolean)

data class Forma(
    val nombre: String,
    val sprite: String?,
    val tipos: List<String>,
    val stats: Seis,
    val habilidades: List<Habilidad>,
    val mega: Boolean,
    /** Peso en kg (para Patada Baja, Hierba Lazo, Cuerpo Pesado…); null si no se sabe. */
    val peso: Double? = null,
)

data class Pokemon(
    val id: Int,
    val nombre: String,
    val dex: Int,
    val sprite: String?,
    val tipos: List<String>,
    val stats: Seis,
    val habilidades: List<Habilidad>,
    val movimientos: List<String>,
    val generacion: Int,
    val formas: List<Forma>,
    /** Nombre en Showdown si no coincide con el de la web (Raichu-Alola, Rotom-Wash…). */
    val nombreShowdown: String?,
    /** Peso en kg; null si no se sabe. */
    val peso: Double? = null,
) {
    val megas get() = formas.filter { it.mega }
    val tieneMega get() = megas.isNotEmpty()
}

data class Movimiento(
    val nombre: String,
    val tipo: String,
    /** physical, special o status. */
    val categoria: String,
    val potencia: Int?,
    val precision: Int?,
    val pp: Int?,
    val prioridad: Int,
    val objetivo: String?,
    val descripcion: String,
    /** contact, punch, bite, pulse, slicing, sound, bullet, wind (de Showdown). */
    val banderas: Set<String> = emptySet(),
    /** Golpes mínimo y máximo si golpea varias veces. */
    val golpes: IntRange? = null,
    val retroceso: Boolean = false,
    /** Tiene efecto secundario (lo que potencia Potencia Bruta). */
    val secundario: Boolean = false,
) {
    val contacto get() = "contact" in banderas
}

data class Objeto(val nombre: String, val descripcion: String, val megaPiedra: Boolean, val megaDe: String?)

/** La temporada y regulación de los datos (sale de la web al actualizar). */
data class Regulacion(
    val temporada: String?,
    val codigo: String?,
    val inicio: String?,
    val finTemporada: String?,
    val finRegulacion: String?,
    val actualizado: String?,
    val reglas: List<String>,
)

data class SetSugerido(
    val nombre: String,
    val naturaleza: String,
    val habilidad: String?,
    val objeto: String?,
    val movimientos: List<String>,
    val puntos: Seis,
)

/**
 * Todo lo que sale de assets/datos.json (generado con scripts/extraer_datos.py). Los nombres internos van en
 * inglés, que es como los usan los textos de Showdown; para enseñarlos se pasan por [es].
 */
class Datos(
    val pokemon: List<Pokemon>,
    val movimientos: Map<String, Movimiento>,
    val objetos: List<Objeto>,
    val sets: Map<Int, List<SetSugerido>>,
    val regulacion: Regulacion?,
    private val traducciones: Map<String, Map<String, String>>,
) {
    private val porId = pokemon.associateBy { it.id }
    private val porNombre = pokemon.associateBy { normalizar(it.nombre) } +
        pokemon.filter { it.nombreShowdown != null }.associateBy { normalizar(it.nombreShowdown!!) }
    private val objetosPorNombre = objetos.associateBy { it.nombre }

    fun pokemon(id: Int) = porId[id]
    fun pokemonPorNombre(nombre: String): Pokemon? = porNombre[normalizar(nombre)]
        ?: pokemon.firstOrNull { p -> p.formas.any { normalizar(it.nombre) == normalizar(nombre) } }

    /**
     * El Pokémon de un miembro de equipo. Se busca por número y se comprueba el nombre, por si la web renumera
     * los Pokémon en una regulación nueva; null si ya no está en el formato.
     */
    fun pokemonDe(m: Miembro): Pokemon? {
        val porId = pokemon(m.pokemonId)
        val nombre = m.nombre ?: return porId
        return if (porId?.nombre == nombre) porId else pokemonPorNombre(nombre)
    }

    fun objeto(nombre: String?) = nombre?.let { objetosPorNombre[it] }

    /** Objetos que se pueden equipar (los billetes y cupones del juego no). */
    val objetosEquipables: List<Objeto> by lazy {
        objetos.filter { !it.nombre.contains("Ticket") && !it.nombre.contains("Coupon") }
            .distinctBy { it.nombre }
            .sortedBy { nombreObjeto(it.nombre) }
    }

    fun nombreMovimiento(n: String) = traducciones["moves"]?.get(n) ?: n
    fun descripcionMovimiento(n: String) = traducciones["movesDesc"]?.get(n) ?: movimientos[n]?.descripcion.orEmpty()
    fun nombreHabilidad(n: String) = traducciones["abilities"]?.get(n) ?: n
    fun descripcionHabilidad(h: Habilidad) = traducciones["abilitiesDesc"]?.get(h.nombre) ?: h.descripcion
    fun nombreObjeto(n: String) = traducciones["items"]?.get(n) ?: n
    fun descripcionObjeto(o: Objeto) = traducciones["itemsDesc"]?.get(o.nombre) ?: o.descripcion
    fun nombreNaturaleza(n: String) = traducciones["natures"]?.get(n) ?: n

    /** Busca un nombre inglés a partir de lo que se ha escrito en inglés o en español. */
    fun buscarMovimiento(texto: String): String? = buscarEn(movimientos.keys, texto, ::nombreMovimiento)
    fun buscarObjeto(texto: String): String? = buscarEn(objetos.map { it.nombre }, texto, ::nombreObjeto)
    fun buscarHabilidad(p: Pokemon, texto: String): String? =
        buscarEn((p.habilidades + p.formas.flatMap { it.habilidades }).map { it.nombre }, texto, ::nombreHabilidad)

    private fun buscarEn(claves: Collection<String>, texto: String, traducir: (String) -> String): String? {
        val t = normalizar(texto)
        return claves.firstOrNull { normalizar(it) == t } ?: claves.firstOrNull { normalizar(traducir(it)) == t }
    }

    /**
     * La forma mega que activa [objeto] en [p], o null si no es su megapiedra. Charizardite X → Mega Charizard X;
     * si la piedra no lleva letra, la mega sin letra.
     */
    fun megaPara(p: Pokemon, objeto: String?): Forma? {
        val o = objeto(objeto) ?: return null
        if (!o.megaPiedra || p.megas.isEmpty()) return null
        val de = o.megaDe ?: return null
        val vale = p.nombre == de || p.nombre.startsWith("$de-") || p.megas.any { it.nombre.contains(de) } ||
            p.nombre.endsWith(" $de")
        if (!vale) return null
        val letra = o.nombre.substringAfterLast(' ', "").takeIf { it.length == 1 }
        return if (letra != null) p.megas.firstOrNull { it.nombre.endsWith(" $letra") } ?: p.megas.first()
        else p.megas.firstOrNull { f -> listOf(" X", " Y", " Z").none { f.nombre.endsWith(it) } } ?: p.megas.first()
    }

    /** Megapiedras de un Pokémon (para proponerlas al elegir objeto). */
    fun megapiedrasDe(p: Pokemon): List<Objeto> = objetos.filter { it.megaPiedra && megaPara(p, it.nombre) != null }

    companion object {
        @Volatile private var cache: Datos? = null

        fun cargar(ctx: Context): Datos = cache ?: synchronized(this) {
            cache ?: leer(ctx).also { cache = it }
        }

        fun normalizar(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "").lowercase().replace(Regex("[^a-z0-9]"), "")

        private fun leer(ctx: Context): Datos {
            val json = ctx.assets.open("datos.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val raiz = JSONObject(json)

            fun habilidades(a: JSONArray?) = (0 until (a?.length() ?: 0)).map {
                val h = a!!.getJSONObject(it)
                Habilidad(h.getString("name"), h.optString("desc"), h.optBoolean("hidden"))
            }

            fun cadenas(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getString(it) }
            fun texto(o: JSONObject, k: String) = if (o.isNull(k)) null else o.optString(k)
            fun entero(o: JSONObject, k: String) = if (o.isNull(k) || !o.has(k)) null else o.optInt(k)

            val pk = raiz.getJSONArray("pokemon")
            val pokemon = (0 until pk.length()).map { i ->
                val p = pk.getJSONObject(i)
                val fs = p.optJSONArray("forms") ?: JSONArray()
                Pokemon(
                    id = p.getInt("id"),
                    nombre = p.getString("name"),
                    dex = p.optInt("dex"),
                    sprite = texto(p, "sprite"),
                    tipos = cadenas(p.getJSONArray("types")),
                    stats = Seis.de(p.getJSONObject("stats")),
                    habilidades = habilidades(p.optJSONArray("abilities")),
                    movimientos = cadenas(p.optJSONArray("moves")),
                    generacion = p.optInt("gen"),
                    nombreShowdown = texto(p, "showdown"),
                    peso = p.optDouble("weight").takeIf { !it.isNaN() },
                    formas = (0 until fs.length()).map { j ->
                        val f = fs.getJSONObject(j)
                        Forma(
                            nombre = f.getString("name"),
                            sprite = texto(f, "sprite"),
                            tipos = cadenas(f.getJSONArray("types")),
                            stats = Seis.de(f.getJSONObject("stats")),
                            habilidades = habilidades(f.optJSONArray("abilities")),
                            mega = f.optBoolean("mega"),
                            peso = f.optDouble("weight").takeIf { !it.isNaN() },
                        )
                    },
                )
            }.sortedWith(compareBy({ it.dex }, { it.id }))

            val mv = raiz.getJSONObject("moves")
            val movimientos = mv.keys().asSequence().associateWith { n ->
                val m = mv.getJSONObject(n)
                Movimiento(
                    nombre = n,
                    tipo = m.getString("type"),
                    categoria = m.getString("cat"),
                    potencia = entero(m, "pow")?.takeIf { it > 0 },
                    precision = entero(m, "acc")?.takeIf { it > 0 },
                    pp = entero(m, "pp"),
                    prioridad = m.optInt("prio"),
                    objetivo = texto(m, "target"),
                    descripcion = m.optString("desc"),
                    banderas = cadenas(m.optJSONArray("flags")).toSet(),
                    golpes = m.optJSONArray("hits")?.let { h -> h.getInt(0)..h.getInt(1) },
                    retroceso = m.optBoolean("recoil"),
                    secundario = m.optBoolean("secondary"),
                )
            }

            val ob = raiz.getJSONArray("items")
            val objetos = (0 until ob.length()).map {
                val o = ob.getJSONObject(it)
                Objeto(o.getString("name"), o.optString("desc"), o.optBoolean("mega"), texto(o, "megaFor"))
            }

            val st = raiz.getJSONObject("sets")
            val sets = st.keys().asSequence().mapNotNull { k ->
                val id = k.toIntOrNull() ?: return@mapNotNull null
                val a = st.getJSONArray(k)
                id to (0 until a.length()).map {
                    val s = a.getJSONObject(it)
                    SetSugerido(
                        nombre = s.optString("name"),
                        naturaleza = s.optString("nature", "Hardy"),
                        habilidad = texto(s, "ability"),
                        objeto = texto(s, "item"),
                        movimientos = cadenas(s.optJSONArray("moves")),
                        puntos = Seis.de(s.optJSONObject("sp")),
                    )
                }
            }.toMap()

            val es = raiz.getJSONObject("es")
            val traducciones = es.keys().asSequence().associateWith { k ->
                val o = es.getJSONObject(k)
                o.keys().asSequence().associateWith { o.getString(it) }
            }

            val meta = raiz.optJSONObject("meta")
            val regulacion = meta?.let { m ->
                Regulacion(
                    temporada = texto(m, "temporada"),
                    codigo = texto(m, "regulacion"),
                    inicio = texto(m, "inicio"),
                    finTemporada = texto(m, "finTemporada"),
                    finRegulacion = texto(m, "finRegulacion"),
                    actualizado = texto(m, "actualizado"),
                    reglas = cadenas(m.optJSONArray("reglas")),
                )
            }

            return Datos(pokemon, movimientos, objetos, sets, regulacion, traducciones)
        }
    }
}
