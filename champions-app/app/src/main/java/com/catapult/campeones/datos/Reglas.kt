package com.catapult.campeones.datos

import kotlin.math.floor

/** Los 18 tipos con su nombre en español y su color. Las claves son las del JSON (en inglés y minúsculas). */
enum class Tipo(val clave: String, val nombre: String, val color: Long) {
    NORMAL("normal", "Normal", 0xFF9FA19F),
    FUEGO("fire", "Fuego", 0xFFE62829),
    AGUA("water", "Agua", 0xFF2980EF),
    PLANTA("grass", "Planta", 0xFF3FA129),
    ELECTRICO("electric", "Eléctrico", 0xFFFAC000),
    HIELO("ice", "Hielo", 0xFF3DCEF3),
    LUCHA("fighting", "Lucha", 0xFFFF8000),
    VENENO("poison", "Veneno", 0xFF9141CB),
    TIERRA("ground", "Tierra", 0xFF915121),
    VOLADOR("flying", "Volador", 0xFF81B9EF),
    PSIQUICO("psychic", "Psíquico", 0xFFEF4179),
    BICHO("bug", "Bicho", 0xFF91A119),
    ROCA("rock", "Roca", 0xFFAFA981),
    FANTASMA("ghost", "Fantasma", 0xFF704170),
    DRAGON("dragon", "Dragón", 0xFF5060E1),
    SINIESTRO("dark", "Siniestro", 0xFF624D4E),
    ACERO("steel", "Acero", 0xFF60A1B8),
    HADA("fairy", "Hada", 0xFFEF70EF);

    companion object {
        private val porClave = entries.associateBy { it.clave }
        fun de(clave: String): Tipo? = porClave[clave.lowercase()]

        // Tabla de eficacias: ataque -> (defensa -> multiplicador). Lo que no aparece vale 1.
        private val tabla: Map<Tipo, Map<Tipo, Double>> = mapOf(
            NORMAL to mapOf(ROCA to .5, FANTASMA to 0.0, ACERO to .5),
            FUEGO to mapOf(FUEGO to .5, AGUA to .5, PLANTA to 2.0, HIELO to 2.0, BICHO to 2.0, ROCA to .5, DRAGON to .5, ACERO to 2.0),
            AGUA to mapOf(FUEGO to 2.0, AGUA to .5, PLANTA to .5, TIERRA to 2.0, ROCA to 2.0, DRAGON to .5),
            PLANTA to mapOf(FUEGO to .5, AGUA to 2.0, PLANTA to .5, VENENO to .5, TIERRA to 2.0, VOLADOR to .5, BICHO to .5, ROCA to 2.0, DRAGON to .5, ACERO to .5),
            ELECTRICO to mapOf(AGUA to 2.0, PLANTA to .5, ELECTRICO to .5, TIERRA to 0.0, VOLADOR to 2.0, DRAGON to .5),
            HIELO to mapOf(FUEGO to .5, AGUA to .5, PLANTA to 2.0, HIELO to .5, TIERRA to 2.0, VOLADOR to 2.0, DRAGON to 2.0, ACERO to .5),
            LUCHA to mapOf(NORMAL to 2.0, HIELO to 2.0, VENENO to .5, VOLADOR to .5, PSIQUICO to .5, BICHO to .5, ROCA to 2.0, FANTASMA to 0.0, SINIESTRO to 2.0, ACERO to 2.0, HADA to .5),
            VENENO to mapOf(PLANTA to 2.0, VENENO to .5, TIERRA to .5, ROCA to .5, FANTASMA to .5, ACERO to 0.0, HADA to 2.0),
            TIERRA to mapOf(FUEGO to 2.0, PLANTA to .5, ELECTRICO to 2.0, VENENO to 2.0, VOLADOR to 0.0, BICHO to .5, ROCA to 2.0, ACERO to 2.0),
            VOLADOR to mapOf(PLANTA to 2.0, ELECTRICO to .5, LUCHA to 2.0, BICHO to 2.0, ROCA to .5, ACERO to .5),
            PSIQUICO to mapOf(LUCHA to 2.0, VENENO to 2.0, PSIQUICO to .5, SINIESTRO to 0.0, ACERO to .5),
            BICHO to mapOf(FUEGO to .5, PLANTA to 2.0, LUCHA to .5, VENENO to .5, VOLADOR to .5, PSIQUICO to 2.0, FANTASMA to .5, SINIESTRO to 2.0, ACERO to .5, HADA to .5),
            ROCA to mapOf(FUEGO to 2.0, HIELO to 2.0, LUCHA to .5, TIERRA to .5, VOLADOR to 2.0, BICHO to 2.0, ACERO to .5),
            FANTASMA to mapOf(NORMAL to 0.0, PSIQUICO to 2.0, FANTASMA to 2.0, SINIESTRO to .5),
            DRAGON to mapOf(DRAGON to 2.0, ACERO to .5, HADA to 0.0),
            SINIESTRO to mapOf(LUCHA to .5, PSIQUICO to 2.0, FANTASMA to 2.0, SINIESTRO to .5, HADA to .5),
            ACERO to mapOf(FUEGO to .5, AGUA to .5, ELECTRICO to .5, HIELO to 2.0, ROCA to 2.0, ACERO to .5, HADA to 2.0),
            HADA to mapOf(FUEGO to .5, LUCHA to 2.0, VENENO to .5, DRAGON to 2.0, SINIESTRO to 2.0, ACERO to .5),
        )

        fun eficacia(ataque: Tipo, defensa: Tipo): Double = tabla[ataque]?.get(defensa) ?: 1.0

        /** Multiplicador de un ataque de tipo [ataque] contra un Pokémon de tipos [defensa]. */
        fun eficacia(ataque: Tipo, defensa: List<String>): Double =
            defensa.mapNotNull { de(it) }.fold(1.0) { acc, t -> acc * eficacia(ataque, t) }
    }
}

/** Naturalezas: qué estadística sube y cuál baja (un 10 %). */
object Naturalezas {
    private val tabla: Map<String, Pair<Stat, Stat>?> = linkedMapOf(
        "Hardy" to null, "Lonely" to (Stat.ATQ to Stat.DEF), "Brave" to (Stat.ATQ to Stat.VEL),
        "Adamant" to (Stat.ATQ to Stat.ATE), "Naughty" to (Stat.ATQ to Stat.DFE),
        "Bold" to (Stat.DEF to Stat.ATQ), "Docile" to null, "Relaxed" to (Stat.DEF to Stat.VEL),
        "Impish" to (Stat.DEF to Stat.ATE), "Lax" to (Stat.DEF to Stat.DFE),
        "Timid" to (Stat.VEL to Stat.ATQ), "Hasty" to (Stat.VEL to Stat.DEF), "Serious" to null,
        "Jolly" to (Stat.VEL to Stat.ATE), "Naive" to (Stat.VEL to Stat.DFE),
        "Modest" to (Stat.ATE to Stat.ATQ), "Mild" to (Stat.ATE to Stat.DEF), "Quiet" to (Stat.ATE to Stat.VEL),
        "Bashful" to null, "Rash" to (Stat.ATE to Stat.DFE),
        "Calm" to (Stat.DFE to Stat.ATQ), "Gentle" to (Stat.DFE to Stat.DEF), "Sassy" to (Stat.DFE to Stat.VEL),
        "Careful" to (Stat.DFE to Stat.ATE), "Quirky" to null,
    )

    val todas: List<String> = tabla.keys.toList()

    fun efecto(n: String): Pair<Stat, Stat>? = tabla[n]

    fun multiplicador(n: String, s: Stat): Double {
        val e = tabla[n] ?: return 1.0
        return when (s) {
            e.first -> 1.1
            e.second -> 0.9
            else -> 1.0
        }
    }

    /** Busca una naturaleza escrita en inglés o en español. */
    fun buscar(texto: String, datos: Datos): String? {
        val t = Datos.normalizar(texto)
        return todas.firstOrNull { Datos.normalizar(it) == t }
            ?: todas.firstOrNull { Datos.normalizar(datos.nombreNaturaleza(it)) == t }
    }
}

/** Reglas de Pokémon Champions: nivel 50, IV al máximo y 66 puntos de estadística (32 como mucho en cada una). */
object Champions {
    const val NIVEL = 50
    const val PUNTOS_TOTALES = 66
    const val PUNTOS_MAXIMOS = 32

    /** Estadísticas finales a nivel 50 (misma fórmula que la web: IV 31 y un punto suma 1). */
    fun calcular(base: Seis, puntos: Seis, naturaleza: String): Seis = Seis(Stat.entries.map { s ->
        val b = base[s]
        val p = puntos[s]
        if (s == Stat.PS) floor((2.0 * b + 31) * NIVEL / 100).toInt() + NIVEL + 10 + p
        else floor((floor((2.0 * b + 31) * NIVEL / 100) + 5 + p) * Naturalezas.multiplicador(naturaleza, s)).toInt()
    })
}
