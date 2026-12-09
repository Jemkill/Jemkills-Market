package com.catapult.dexteca.descarga

import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Seccion

/**
 * De dónde sale cada sección: categorías de WikiDex (o páginas con un prefijo, en las guías).
 * Solo lee la lista de páginas y su última revisión; el contenido se baja después.
 */
object Indice {

    /** Títulos de juegos que en realidad son del JCC u otros productos. */
    private val juegosFuera = listOf("JCC", "Juego de Cartas", "Card Game", "Card GB", "CartaDex", "Mazo ", "Trading Card")

    /** Guías que no son de videojuegos. */
    private val guiasFuera = listOf("(TCG)", "cartas", "Colección Pokémon", "Guía de Aventuras", "Guía de Viaje")

    private val categoriasMecanica = listOf(
        "Mecánica", "Tipos", "Estados", "Tiempo atmosférico", "Crianza Pokémon", "Grupos de Huevo",
        "Teracristalización", "Concursos Pokémon", "Cualidades de concurso", "Comunicación",
    )

    suspend fun cargar(a: Almacen, s: Seccion) {
        when (s) {
            Seccion.POKEMON -> {
                // El número de la Pokédex es la clave de orden de la categoría («0025»).
                val numeros = mutableMapOf<Long, String>()
                Wiki.recorrer(
                    mapOf(
                        "action" to "query", "list" to "categorymembers", "cmtitle" to "Categoría:Lista de Pokémon por número",
                        "cmnamespace" to "0", "cmprop" to "ids|sortkeyprefix", "cmlimit" to "500",
                    ),
                ) { r ->
                    val l = r.getJSONObject("query").getJSONArray("categorymembers")
                    for (i in 0 until l.length()) l.getJSONObject(i).let { numeros[it.getLong("pageid")] = it.optString("sortkeyprefix") }
                }
                categoria(a, s, "Lista de Pokémon por número") { id, _ -> numeros[id]?.padStart(4, '0') ?: "" }
            }
            Seccion.MOVIMIENTOS -> categoria(a, s, "Lista de movimientos")
            Seccion.HABILIDADES -> categoria(a, s, "Lista de habilidades")
            Seccion.OBJETOS -> {
                val fuera = titulos("Objetos del anime") + titulos("Objetos del manga")
                categoria(a, s, "Lista de objetos", excluir = { it in fuera })
            }
            Seccion.MECANICA -> categoriasMecanica.forEach { categoria(a, s, it) }
            Seccion.JUEGOS -> categoria(a, s, "Videojuegos", excluir = { t -> juegosFuera.any { t.contains(it) } })
            Seccion.GUIAS -> paginas(
                a, s,
                mapOf("generator" to "allpages", "gapprefix" to "Guía de", "gapnamespace" to "0", "gaplimit" to "500", "gapfilterredir" to "nonredirects"),
                excluir = { t -> guiasFuera.any { t.contains(it) } },
            )
            Seccion.LUGARES -> {
                categoria(a, s, "Lista de rutas")
                for (madre in listOf("Ciudades", "Pueblos")) subcategorias(madre).forEach { categoria(a, s, it) }
            }
            Seccion.OTRAS -> {}
        }
    }

    private suspend fun categoria(
        a: Almacen, s: Seccion, nombre: String,
        excluir: (String) -> Boolean = { false },
        orden: (Long, String) -> String = { _, _ -> "" },
    ) = paginas(
        a, s,
        mapOf("generator" to "categorymembers", "gcmtitle" to "Categoría:$nombre", "gcmnamespace" to "0", "gcmtype" to "page", "gcmlimit" to "500"),
        excluir, orden,
    )

    private suspend fun paginas(
        a: Almacen, s: Seccion, generador: Map<String, String>,
        excluir: (String) -> Boolean = { false },
        orden: (Long, String) -> String = { _, _ -> "" },
    ) {
        Wiki.recorrer(mapOf("action" to "query", "prop" to "info") + generador) { r ->
            val l = r.optJSONObject("query")?.optJSONArray("pages") ?: return@recorrer
            for (i in 0 until l.length()) {
                val p = l.getJSONObject(i)
                if (p.has("missing")) continue
                val id = p.getLong("pageid")
                val titulo = p.getString("title")
                if (excluir(titulo)) continue
                a.registrar(id, titulo, s, p.optLong("lastrevid"), orden(id, titulo).ifEmpty { ordenNatural(titulo) })
            }
        }
    }

    private suspend fun titulos(categoria: String): Set<String> {
        val r = mutableSetOf<String>()
        Wiki.recorrer(
            mapOf("action" to "query", "list" to "categorymembers", "cmtitle" to "Categoría:$categoria", "cmlimit" to "500"),
        ) { j ->
            val l = j.getJSONObject("query").getJSONArray("categorymembers")
            for (i in 0 until l.length()) r += l.getJSONObject(i).getString("title")
        }
        return r
    }

    private suspend fun subcategorias(categoria: String): List<String> = buildList {
        Wiki.recorrer(
            mapOf("action" to "query", "list" to "categorymembers", "cmtitle" to "Categoría:$categoria", "cmtype" to "subcat", "cmlimit" to "500"),
        ) { j ->
            val l = j.getJSONObject("query").getJSONArray("categorymembers")
            for (i in 0 until l.length()) add(l.getJSONObject(i).getString("title").substringAfter(':'))
        }
    }

    /** «Guía de X/Página 10» va después de «Página 9»: los números se rellenan con ceros para ordenar. */
    fun ordenNatural(titulo: String) = titulo.replace(Regex("\\d+")) { it.value.padStart(5, '0') }
}
