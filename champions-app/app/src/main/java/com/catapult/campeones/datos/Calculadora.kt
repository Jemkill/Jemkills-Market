package com.catapult.campeones.datos

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * Calculadora de daño de la 9.ª generación (la misma fórmula que el calculador de Showdown y vgcmulticalc),
 * a nivel 50. No depende de Android: entra lo que hay en el combate y sale el daño de las 16 tiradas.
 */

enum class Clima(val nombre: String) { NINGUNO("Ninguno"), SOL("Sol"), LLUVIA("Lluvia"), ARENA("Arena"), NIEVE("Nieve") }

enum class Terreno(val nombre: String) {
    NINGUNO("Ninguno"), ELECTRICO("Eléctrico"), HIERBA("Hierba"), PSIQUICO("Psíquico"), NIEBLA("Niebla")
}

enum class Estado(val nombre: String) {
    SANO("Sano"), QUEMADO("Quemado"), ENVENENADO("Envenenado"), PARALIZADO("Paralizado"), DORMIDO("Dormido"), CONGELADO("Congelado")
}

/** Un Pokémon tal y como está en el combate. Las subidas van de −6 a +6 (la de PS no se usa). */
data class Luchador(
    val nombre: String,
    val tipos: List<String>,
    val stats: Seis,
    val habilidad: String?,
    val objeto: String?,
    val subidas: Seis = Seis.CERO,
    val estado: Estado = Estado.SANO,
    val psPorcentaje: Int = 100,
    /** El objeto es una megapiedra (Desarme no la quita ni gana potencia). */
    val megaPiedra: Boolean = false,
    /** Peso en kg; null si no se sabe. */
    val peso: Double? = null,
) {
    val psMax get() = stats[Stat.PS]
    val psActual get() = max(1, (psMax * psPorcentaje / 100.0).toInt())
    fun tiene(h: String) = habilidad == h
    fun lleva(o: String) = objeto == o
    fun esTipo(t: String) = t in tipos
}

/** Lo que afecta a un lado del campo (el del atacante o el del defensor). */
data class Lado(
    val reflejo: Boolean = false,
    val pantallaLuz: Boolean = false,
    val veloAurora: Boolean = false,
    val manoAmiga: Boolean = false,
    val amigaGuardia: Boolean = false,
    val critico: Boolean = false,
)

data class Campo(val dobles: Boolean = true, val clima: Clima = Clima.NINGUNO, val terreno: Terreno = Terreno.NINGUNO)

data class Resultado(
    /** Daño de cada una de las 16 tiradas (de la más baja a la más alta). En los de varios golpes, de UN golpe. */
    val tiradas: List<Int>,
    val golpes: Int,
    val tipo: String,
    val eficacia: Double,
    val psMax: Int,
    val psActual: Int,
    /** Probabilidad de debilitar en 1, 2, 3 y 4 golpes (0..1). */
    val ko: List<Double>,
    val notas: List<String>,
) {
    val minimo get() = tiradas.first()
    val maximo get() = tiradas.last()
    fun porcentaje(d: Int) = d * 100.0 / psMax
}

object Calculadora {

    private const val NIVEL = 50

    private val objetosTipo = mapOf(
        "Charcoal" to "fire", "Mystic Water" to "water", "Magnet" to "electric", "Miracle Seed" to "grass",
        "Never-Melt Ice" to "ice", "Black Belt" to "fighting", "Poison Barb" to "poison", "Soft Sand" to "ground",
        "Sharp Beak" to "flying", "Twisted Spoon" to "psychic", "Silver Powder" to "bug", "Hard Stone" to "rock",
        "Spell Tag" to "ghost", "Dragon Fang" to "dragon", "Black Glasses" to "dark", "Metal Coat" to "steel",
        "Silk Scarf" to "normal", "Fairy Feather" to "fairy",
    )

    /** Bayas que reducen a la mitad un ataque supereficaz de su tipo (Chilan: cualquier ataque normal). */
    private val bayas = mapOf(
        "Occa Berry" to "fire", "Passho Berry" to "water", "Wacan Berry" to "electric", "Rindo Berry" to "grass",
        "Yache Berry" to "ice", "Chople Berry" to "fighting", "Kebia Berry" to "poison", "Shuca Berry" to "ground",
        "Coba Berry" to "flying", "Payapa Berry" to "psychic", "Tanga Berry" to "bug", "Charti Berry" to "rock",
        "Kasib Berry" to "ghost", "Haban Berry" to "dragon", "Colbur Berry" to "dark", "Babiri Berry" to "steel",
        "Roseli Berry" to "fairy", "Chilan Berry" to "normal",
    )

    private val habilidadesTipo = mapOf(
        "Pixilate" to "fairy", "Refrigerate" to "ice", "Aerilate" to "flying", "Galvanize" to "electric", "Dragonize" to "dragon",
    )

    private val siempreCritico = setOf("Surging Strikes", "Wicked Blow", "Flower Trick", "Frost Breath", "Storm Throw")

    fun pokeRound(n: Double): Int = if (n - floor(n) > 0.5) ceil(n).toInt() else floor(n).toInt()

    private fun encadenar(mods: List<Int>): Int = mods.fold(4096) { acc, m -> ((acc.toLong() * m + 2048) shr 12).toInt() }

    private fun conSubida(valor: Int, s: Int): Int =
        if (s >= 0) floor(valor * (2 + s) / 2.0).toInt() else floor(valor * 2 / (2.0 - s)).toInt()

    /** Velocidad efectiva (con cambios y parálisis), para Bola Voltio y Giro Bola. */
    private fun velocidad(p: Luchador): Int {
        var v = conSubida(p.stats[Stat.VEL], p.subidas[Stat.VEL])
        if (p.lleva("Choice Scarf")) v = floor(v * 1.5).toInt()
        if (p.estado == Estado.PARALIZADO && !p.tiene("Quick Feet")) v /= 2
        return max(1, v)
    }

    private fun pesoDe(p: Luchador): Double? = p.peso?.let {
        when {
            p.tiene("Heavy Metal") -> it * 2
            p.tiene("Light Metal") -> it / 2
            p.lleva("Float Stone") -> it / 2
            else -> it
        }
    }

    /** Potencia de los movimientos que no la tienen fija; null si depende de algo que no se sabe. */
    private fun potenciaVariable(nombreMov: String, a: Luchador, d: Luchador): Int? = when (nombreMov) {
        "Low Kick", "Grass Knot" -> pesoDe(d)?.let { w ->
            when { w < 10 -> 20; w < 25 -> 40; w < 50 -> 60; w < 100 -> 80; w < 200 -> 100; else -> 120 }
        }
        "Heavy Slam", "Heat Crash" -> {
            val wa = pesoDe(a); val wd = pesoDe(d)
            if (wa == null || wd == null) null else {
                val r = wa / wd
                when { r >= 5 -> 120; r >= 4 -> 100; r >= 3 -> 80; r >= 2 -> 60; else -> 40 }
            }
        }
        "Gyro Ball" -> minOf(150, 25 * velocidad(d) / velocidad(a) + 1)
        "Electro Ball" -> when (velocidad(a) / velocidad(d)) { 0 -> 40; 1 -> 60; 2 -> 80; 3 -> 120; else -> 150 }
        "Flail", "Reversal" -> {
            val x = 48 * a.psActual / a.psMax
            when { x <= 1 -> 200; x <= 4 -> 150; x <= 9 -> 100; x <= 16 -> 80; x <= 32 -> 40; else -> 20 }
        }
        "Hard Press" -> max(1, 100 * d.psActual / d.psMax)
        "Return" -> 102
        "Frustration" -> 102
        else -> null
    }

    /** Movimientos de daño fijo: Movimiento Sísmico y Tinieblas (el nivel), Superdiente (la mitad de los PS). */
    private fun danoFijo(nombreMov: String, d: Luchador): Int? = when (nombreMov) {
        "Seismic Toss", "Night Shade" -> NIVEL
        "Super Fang", "Ruination" -> max(1, d.psActual / 2)
        else -> null
    }

    fun enTierra(p: Luchador) = !p.esTipo("flying") && !p.tiene("Levitate") && !p.lleva("Air Balloon")

    /**
     * Daño de [nombreMov] de [a] contra [d]. Devuelve null si el movimiento no hace daño directo
     * (de estado) o si su potencia depende de algo que la app no sabe (el peso, por ejemplo).
     */
    fun calcular(
        a: Luchador, d: Luchador, nombreMov: String, mov: Movimiento, campo: Campo, ladoA: Lado, ladoD: Lado,
    ): Resultado? {
        if (mov.categoria == "status") return null
        val notas = mutableListOf<String>()
        val nublado = a.tiene("Cloud Nine") || d.tiene("Cloud Nine") || a.tiene("Air Lock") || d.tiene("Air Lock")
        val clima = if (nublado) Clima.NINGUNO else campo.clima
        // Mega Sol: los movimientos del que la tiene se usan como si hiciera sol.
        val climaAtaque = if (a.tiene("Mega Sol")) Clima.SOL else clima
        val terreno = campo.terreno

        // ---- Tipo del movimiento ----
        var tipo = mov.tipo
        danoFijo(nombreMov, d)?.let { fijo ->
            // Solo cuentan las inmunidades (un Fantasma no recibe Movimiento Sísmico…).
            val e = eficacia(a, d, mov.tipo, nombreMov, notas)
            val dano = if (e == 0.0) 0 else fijo
            notas += if (e == 0.0) "No le afecta" else "Daño fijo"
            val ko = (1..4).map { n -> if (dano > 0 && dano * n >= d.psActual) 1.0 else 0.0 }
            return Resultado(List(16) { dano }, 1, mov.tipo, e, d.psMax, d.psActual, ko, notas)
        }
        var potencia = mov.potencia ?: potenciaVariable(nombreMov, a, d) ?: return null
        if (mov.potencia == null) notas += "Potencia $potencia"
        val chainPotencia = mutableListOf<Int>()
        var cambioTipoHabilidad = false
        when (nombreMov) {
            "Weather Ball" -> when (climaAtaque) {
                Clima.SOL -> { tipo = "fire"; potencia = 100 }
                Clima.LLUVIA -> { tipo = "water"; potencia = 100 }
                Clima.ARENA -> { tipo = "rock"; potencia = 100 }
                Clima.NIEVE -> { tipo = "ice"; potencia = 100 }
                Clima.NINGUNO -> {}
            }
            "Terrain Pulse" -> if (enTierra(a) && terreno != Terreno.NINGUNO) {
                tipo = when (terreno) {
                    Terreno.ELECTRICO -> "electric"; Terreno.HIERBA -> "grass"; Terreno.PSIQUICO -> "psychic"
                    else -> "fairy"
                }
                potencia = 100
            }
        }
        if (tipo == "normal" && a.habilidad in habilidadesTipo && nombreMov !in setOf("Weather Ball", "Terrain Pulse")) {
            tipo = habilidadesTipo.getValue(a.habilidad!!)
            cambioTipoHabilidad = true
        }

        // ---- Potencia según el movimiento ----
        when (nombreMov) {
            "Facade" -> if (a.estado != Estado.SANO && a.estado != Estado.DORMIDO && a.estado != Estado.CONGELADO) potencia *= 2
            "Hex" -> if (d.estado != Estado.SANO) potencia *= 2
            "Venoshock" -> if (d.estado == Estado.ENVENENADO) potencia *= 2
            "Brine" -> if (d.psPorcentaje <= 50) potencia *= 2
            "Acrobatics" -> if (a.objeto == null) potencia *= 2
            "Eruption", "Water Spout", "Dragon Energy" -> potencia = max(1, floor(150.0 * a.psPorcentaje / 100).toInt())
            "Solar Beam", "Solar Blade" -> if (climaAtaque in setOf(Clima.LLUVIA, Clima.ARENA, Clima.NIEVE)) potencia /= 2
            "Rising Voltage" -> if (terreno == Terreno.ELECTRICO && enTierra(d)) potencia *= 2
            "Expanding Force" -> if (terreno == Terreno.PSIQUICO && enTierra(a)) potencia = potencia * 3 / 2
            "Knock Off" -> if (d.objeto != null && !d.megaPiedra) chainPotencia += 6144
            "Psyblade" -> if (terreno == Terreno.ELECTRICO) chainPotencia += 6144
        }

        // ---- Modificadores de potencia ----
        if (a.tiene("Technician") && potencia <= 60) chainPotencia += 6144
        if (cambioTipoHabilidad) chainPotencia += 4915
        val b = mov.banderas
        // Guante Puño quita el contacto a los puñetazos.
        val contacto = mov.contacto && !(a.lleva("Punching Glove") && "punch" in b) && !a.lleva("Protective Pads")
        if (a.tiene("Iron Fist") && "punch" in b) chainPotencia += 4915
        if (a.lleva("Punching Glove") && "punch" in b) chainPotencia += 4506
        if (a.tiene("Strong Jaw") && "bite" in b) chainPotencia += 6144
        if (a.tiene("Mega Launcher") && "pulse" in b) chainPotencia += 6144
        if (a.tiene("Sharpness") && "slicing" in b) chainPotencia += 6144
        if (a.tiene("Reckless") && mov.retroceso) chainPotencia += 4915
        if (a.tiene("Punk Rock") && "sound" in b) chainPotencia += 5325
        if (a.tiene("Tough Claws") && contacto) chainPotencia += 5325
        if (a.tiene("Sheer Force") && mov.secundario) chainPotencia += 5325
        if (a.tiene("Sand Force") && clima == Clima.ARENA && tipo in setOf("rock", "ground", "steel")) chainPotencia += 5325
        if (a.tiene("Steely Spirit") && tipo == "steel") chainPotencia += 6144
        if (a.tiene("Toxic Boost") && a.estado == Estado.ENVENENADO && mov.categoria == "physical") chainPotencia += 6144
        if (ladoA.manoAmiga) chainPotencia += 6144
        objetosTipo[a.objeto]?.let { if (it == tipo) chainPotencia += 4915 }
        if (a.lleva("Muscle Band") && mov.categoria == "physical") chainPotencia += 4505
        if (a.lleva("Wise Glasses") && mov.categoria == "special") chainPotencia += 4505
        if (a.lleva("Normal Gem") && tipo == "normal") chainPotencia += 5325
        if (enTierra(a)) when {
            terreno == Terreno.ELECTRICO && tipo == "electric" -> chainPotencia += 5325
            terreno == Terreno.HIERBA && tipo == "grass" -> chainPotencia += 5325
            terreno == Terreno.PSIQUICO && tipo == "psychic" -> chainPotencia += 5325
        }
        if (terreno == Terreno.NIEBLA && tipo == "dragon" && enTierra(d)) chainPotencia += 2048
        if (terreno == Terreno.HIERBA && nombreMov in setOf("Earthquake", "Bulldoze") && enTierra(d)) chainPotencia += 2048
        if (d.tiene("Dry Skin") && tipo == "fire") chainPotencia += 5120
        if (d.tiene("Heatproof") && tipo == "fire") chainPotencia += 2048
        val potenciaFinal = max(1, pokeRound(potencia * encadenar(chainPotencia) / 4096.0))

        // ---- Golpe crítico ----
        val critico = ladoA.critico || nombreMov in siempreCritico
        if (critico && (d.tiene("Battle Armor") || d.tiene("Shell Armor"))) notas += "Su habilidad impide los críticos"
        val esCritico = critico && !d.tiene("Battle Armor") && !d.tiene("Shell Armor")

        // ---- Ataque ----
        val fisico = mov.categoria == "physical"
        val (fuente, statAtaque) = when (nombreMov) {
            "Body Press" -> a to Stat.DEF
            "Foul Play" -> d to Stat.ATQ
            else -> a to if (fisico) Stat.ATQ else Stat.ATE
        }
        var subidaAtaque = fuente.subidas[statAtaque]
        if (d.tiene("Unaware")) subidaAtaque = 0
        if (esCritico && subidaAtaque < 0) subidaAtaque = 0
        var ataque = conSubida(fuente.stats[statAtaque], subidaAtaque)
        val chainAtaque = mutableListOf<Int>()
        if (fisico && (a.tiene("Huge Power") || a.tiene("Pure Power"))) chainAtaque += 8192
        if (fisico && a.tiene("Guts") && a.estado != Estado.SANO) chainAtaque += 6144
        if (fisico && a.tiene("Hustle")) chainAtaque += 6144
        if (!fisico && a.tiene("Solar Power") && climaAtaque == Clima.SOL) chainAtaque += 6144
        val pellizco = a.psPorcentaje <= 33
        if (pellizco && (
                (a.tiene("Blaze") && tipo == "fire") || (a.tiene("Torrent") && tipo == "water") ||
                    (a.tiene("Overgrow") && tipo == "grass") || (a.tiene("Swarm") && tipo == "bug")
                )
        ) chainAtaque += 6144
        if (a.tiene("Transistor") && tipo == "electric") chainAtaque += 5325
        if (a.tiene("Dragon's Maw") && tipo == "dragon") chainAtaque += 6144
        if (a.tiene("Water Bubble") && tipo == "water") chainAtaque += 8192
        if (fisico && a.lleva("Choice Band")) chainAtaque += 6144
        if (!fisico && a.lleva("Choice Specs")) chainAtaque += 6144
        if (a.lleva("Light Ball") && a.nombre.startsWith("Pikachu")) chainAtaque += 8192
        if (d.tiene("Thick Fat") && (tipo == "fire" || tipo == "ice")) chainAtaque += 2048
        if (d.tiene("Water Bubble") && tipo == "fire") chainAtaque += 2048
        if (d.tiene("Purifying Salt") && tipo == "ghost") chainAtaque += 2048
        ataque = max(1, pokeRound(ataque * encadenar(chainAtaque) / 4096.0))

        // ---- Defensa ----
        val usaDefensa = fisico || nombreMov in setOf("Psyshock", "Psystrike", "Secret Sword")
        val statDefensa = if (usaDefensa) Stat.DEF else Stat.DFE
        var subidaDefensa = d.subidas[statDefensa]
        if (a.tiene("Unaware")) subidaDefensa = 0
        if (esCritico && subidaDefensa > 0) subidaDefensa = 0
        var defensa = conSubida(d.stats[statDefensa], subidaDefensa)
        val chainDefensa = mutableListOf<Int>()
        if (clima == Clima.ARENA && d.esTipo("rock") && !usaDefensa) chainDefensa += 6144
        if (clima == Clima.NIEVE && d.esTipo("ice") && usaDefensa) chainDefensa += 6144
        if (!usaDefensa && d.lleva("Assault Vest")) chainDefensa += 6144
        if (usaDefensa && d.tiene("Fur Coat")) chainDefensa += 8192
        if (usaDefensa && d.tiene("Marvel Scale") && d.estado != Estado.SANO) chainDefensa += 6144
        if (usaDefensa && d.tiene("Grass Pelt") && terreno == Terreno.HIERBA) chainDefensa += 6144
        defensa = max(1, pokeRound(defensa * encadenar(chainDefensa) / 4096.0))

        // ---- Eficacia ----
        val eficacia = eficacia(a, d, tipo, nombreMov, notas)
        if (eficacia == 0.0) {
            return Resultado(List(16) { 0 }, 1, tipo, 0.0, d.psMax, d.psActual, listOf(0.0, 0.0, 0.0, 0.0), notas + "No le afecta")
        }

        // ---- Daño base ----
        var base = floor(floor(floor(2.0 * NIVEL / 5 + 2) * potenciaFinal * ataque / defensa) / 50).toInt() + 2
        if (campo.dobles && mov.objetivo in setOf("allAdjacentFoes", "allAdjacent")) {
            base = pokeRound(base * 3072 / 4096.0)
            notas += "Ataque a varios objetivos (×0,75)"
        }
        val modClima = when {
            climaAtaque == Clima.SOL && tipo == "fire" -> 6144
            climaAtaque == Clima.SOL && tipo == "water" -> if (nombreMov == "Hydro Steam") 6144 else 2048
            climaAtaque == Clima.LLUVIA && tipo == "water" -> 6144
            climaAtaque == Clima.LLUVIA && tipo == "fire" -> 2048
            else -> 4096
        }
        if (modClima != 4096) base = pokeRound(base * modClima / 4096.0)
        if (esCritico) base = floor(base * 1.5).toInt()

        // ---- STAB, quemadura y modificadores finales ----
        val stab = a.esTipo(tipo) || a.tiene("Protean") || a.tiene("Libero")
        val modStab = when {
            stab && a.tiene("Adaptability") -> 8192
            stab -> 6144
            else -> 4096
        }
        val quemado = fisico && a.estado == Estado.QUEMADO && !a.tiene("Guts") && nombreMov != "Facade"

        val chainFinal = mutableListOf<Int>()
        if (!esCritico && !a.tiene("Infiltrator")) {
            val pantalla = ladoD.veloAurora || (usaDefensa && ladoD.reflejo) || (!usaDefensa && ladoD.pantallaLuz)
            if (pantalla) chainFinal += if (campo.dobles) 2732 else 2048
        }
        if (d.tiene("Multiscale") && d.psPorcentaje >= 100) chainFinal += 2048
        if (d.tiene("Fluffy") && tipo == "fire") chainFinal += 8192
        if (d.tiene("Fluffy") && contacto) chainFinal += 2048
        if (d.tiene("Punk Rock") && "sound" in b) chainFinal += 2048
        if (d.tiene("Ice Scales") && !fisico) chainFinal += 2048
        if ((d.tiene("Filter") || d.tiene("Solid Rock")) && eficacia > 1) chainFinal += 3072
        if (ladoD.amigaGuardia) chainFinal += 3072
        if (a.tiene("Sniper") && esCritico) chainFinal += 6144
        if (a.lleva("Expert Belt") && eficacia > 1) chainFinal += 4915
        if (a.lleva("Life Orb")) chainFinal += 5324
        bayas[d.objeto]?.let { b ->
            if (b == tipo && (eficacia > 1 || b == "normal")) {
                chainFinal += 2048
                notas += "La baya del defensor reduce el daño a la mitad"
            }
        }
        val modFinal = encadenar(chainFinal)

        val porGolpe = (0 until 16).map { i ->
            var dano = floor(base * (85 + i) / 100.0).toInt()
            if (modStab != 4096) dano = pokeRound(dano * modStab / 4096.0)
            dano = floor(dano * eficacia).toInt()
            if (quemado) dano = floor(dano / 2.0).toInt()
            max(1, pokeRound(max(1, dano) * modFinal / 4096.0))
        }

        // ---- Varios golpes: el daño es el de UN golpe; la suma la hace quien usa la calculadora ----
        mov.golpes?.let { g ->
            notas += when {
                g.first != g.last && a.tiene("Skill Link") -> "Golpea 5 veces (Encadenado): daño de un golpe"
                g.first != g.last -> "Golpea de ${g.first} a ${g.last} veces: daño de un golpe"
                nombreMov == "Triple Axel" -> "Golpea 3 veces con potencia 20, 40 y 60: daño del primero"
                else -> "Golpea ${g.first} veces: daño de un golpe"
            }
        }
        if (contacto) notas += "Contacto"
        val distribucion = porGolpe.groupingBy { it }.eachCount().mapValues { it.value / 16.0 }
        val ko = (1..4).map { n -> probabilidadKo(repetir(distribucion, n), d.psActual) }
        return Resultado(porGolpe, mov.golpes?.last ?: 1, tipo, eficacia, d.psMax, d.psActual, ko, notas)
    }

    private fun eficacia(a: Luchador, d: Luchador, tipo: String, nombreMov: String, notas: MutableList<String>): Double {
        val t = Tipo.de(tipo) ?: return 1.0
        // Inmunidades por habilidad u objeto.
        val inmune = when {
            tipo == "ground" && !enTierra(d) && nombreMov != "Thousand Arrows" -> true
            tipo == "water" && (d.tiene("Water Absorb") || d.tiene("Storm Drain") || d.tiene("Dry Skin")) -> true
            tipo == "electric" && (d.tiene("Volt Absorb") || d.tiene("Lightning Rod") || d.tiene("Motor Drive")) -> true
            tipo == "fire" && d.tiene("Flash Fire") -> true
            tipo == "grass" && d.tiene("Sap Sipper") -> true
            tipo == "ground" && d.tiene("Earth Eater") -> true
            else -> false
        }
        if (inmune && !a.tiene("Mold Breaker")) return 0.0
        var e = 1.0
        for (dt in d.tipos) {
            val td = Tipo.de(dt) ?: continue
            var m = Tipo.eficacia(t, td)
            if (m == 0.0 && td == Tipo.FANTASMA && (tipo == "normal" || tipo == "fighting") && a.tiene("Scrappy")) m = 1.0
            if (nombreMov == "Freeze-Dry" && td == Tipo.AGUA) m = 2.0
            if (nombreMov == "Thousand Arrows" && td == Tipo.VOLADOR) m = 1.0
            e *= m
        }
        if (e == 0.0) notas += "Inmune por tipo"
        return e
    }

    /** Distribución de la suma de [n] repeticiones de una distribución de daño. */
    private fun repetir(base: Map<Int, Double>, n: Int): Map<Int, Double> {
        var r = mapOf(0 to 1.0)
        repeat(n) {
            val s = HashMap<Int, Double>()
            for ((x, px) in r) for ((y, py) in base) s.merge(x + y, px * py, Double::plus)
            r = s
        }
        return r
    }

    private fun probabilidadKo(dist: Map<Int, Double>, ps: Int): Double = dist.filterKeys { it >= ps }.values.sum()

    /** «62,5 % de KO en 2 golpes», «KO seguro en 1 golpe»… */
    fun textoKo(r: Resultado): String {
        if (r.maximo == 0) return "No le hace daño"
        val n = r.ko.indexOfFirst { it > 0 }
        if (n < 0) return "Más de 4 golpes para debilitarlo"
        val p = r.ko[n]
        val usos = when (n) { 0 -> "de un golpe (OHKO)"; 1 -> "en 2 golpes (2HKO)"; 2 -> "en 3 golpes (3HKO)"; else -> "en 4 golpes (4HKO)" }
        return if (p >= 0.9999) "KO seguro $usos" else "%.1f %% de KO %s".format(p * 100, usos).replace('.', ',')
    }
}
