package com.catapult.seeker.buscar

import com.catapult.seeker.datos.Categoria
import com.catapult.seeker.datos.Categoria.BELLEZA
import com.catapult.seeker.datos.Categoria.DEPORTE
import com.catapult.seeker.datos.Categoria.ELECTRONICA
import com.catapult.seeker.datos.Categoria.HOGAR
import com.catapult.seeker.datos.Categoria.JUGUETES
import com.catapult.seeker.datos.Categoria.LIBROS
import com.catapult.seeker.datos.Categoria.MODA
import com.catapult.seeker.datos.Categoria.SUPER
import com.catapult.seeker.datos.Categoria.VIDEOJUEGOS

/**
 * Tiendas españolas fiables y cómo buscar en cada una. Comprobado el 2026-12-21 desde el PC y el Redmi:
 * - [Modo.AMAZON], [Modo.LISTA_LD], [Modo.ECI]: su buscador tiene un formato conocido.
 * - [Modo.ENLACES]: buscador genérico; se cogen los enlaces del listado que son el producto y se lee la ficha.
 * - [Modo.BING]: la tienda bloquea a las apps (403) o no publica el precio de forma legible: se llega a sus
 *   fichas por Bing (y, si hay clave, Gemini).
 */
object Tiendas {

    enum class Modo { AMAZON, LISTA_LD, ECI, ENLACES, BING }

    /** [busqueda] lleva `{q}` donde va lo buscado. [categorias] vacía = sirve para todo. */
    data class Tienda(
        val dominio: String,
        val nombre: String,
        val modo: Modo,
        val categorias: Set<Categoria> = emptySet(),
        val busqueda: String = "",
    ) {
        fun sirvePara(c: Categoria) = categorias.isEmpty() || c in categorias || c == Categoria.OTROS
    }

    val TODAS = listOf(
        // Generalistas
        Tienda("amazon.es", "Amazon", Modo.AMAZON, busqueda = "https://www.amazon.es/s?k={q}"),
        Tienda("elcorteingles.es", "El Corte Inglés", Modo.ECI, busqueda = "https://www.elcorteingles.es/search-nwx/1/?s={q}"),
        Tienda("mediamarkt.es", "MediaMarkt", Modo.LISTA_LD, setOf(ELECTRONICA, VIDEOJUEGOS, HOGAR), "https://www.mediamarkt.es/es/search.html?query={q}"),
        Tienda("carrefour.es", "Carrefour", Modo.BING, setOf(ELECTRONICA, HOGAR, SUPER, JUGUETES, VIDEOJUEGOS)),
        Tienda("alcampo.es", "Alcampo", Modo.ENLACES, setOf(SUPER, HOGAR), "https://www.compraonline.alcampo.es/search?q={q}"),
        // Electrónica y videojuegos
        Tienda("pccomponentes.com", "PcComponentes", Modo.BING, setOf(ELECTRONICA, VIDEOJUEGOS)),
        Tienda("fnac.es", "Fnac", Modo.BING, setOf(ELECTRONICA, VIDEOJUEGOS, LIBROS)),
        Tienda("worten.es", "Worten", Modo.BING, setOf(ELECTRONICA, HOGAR, VIDEOJUEGOS)),
        Tienda("coolmod.com", "Coolmod", Modo.BING, setOf(ELECTRONICA)),
        Tienda("apple.com", "Apple", Modo.BING, setOf(ELECTRONICA)),
        Tienda("samsung.com", "Samsung", Modo.BING, setOf(ELECTRONICA)),
        Tienda("game.es", "GAME", Modo.LISTA_LD, setOf(VIDEOJUEGOS), "https://www.game.es/resultados?search={q}"),
        Tienda("xtralife.com", "Xtralife", Modo.BING, setOf(VIDEOJUEGOS)),
        Tienda("nintendo.com", "Nintendo", Modo.BING, setOf(VIDEOJUEGOS)),
        Tienda("playstation.com", "PlayStation", Modo.BING, setOf(VIDEOJUEGOS)),
        // Hogar
        Tienda("leroymerlin.es", "Leroy Merlin", Modo.ENLACES, setOf(HOGAR), "https://www.leroymerlin.es/search?q={q}"),
        Tienda("ikea.com", "IKEA", Modo.BING, setOf(HOGAR)),
        Tienda("bricodepot.es", "Brico Depôt", Modo.BING, setOf(HOGAR)),
        Tienda("bauhaus.es", "Bauhaus", Modo.BING, setOf(HOGAR)),
        // Moda y deporte
        Tienda("zalando.es", "Zalando", Modo.ENLACES, setOf(MODA, DEPORTE), "https://www.zalando.es/catalogo/?q={q}"),
        Tienda("footlocker.es", "Foot Locker", Modo.ENLACES, setOf(MODA, DEPORTE), "https://www.footlocker.es/es/search?query={q}"),
        Tienda("decathlon.es", "Decathlon", Modo.BING, setOf(DEPORTE, MODA)),
        // Belleza
        Tienda("notino.es", "Notino", Modo.BING, setOf(BELLEZA)),
        Tienda("primor.eu", "Primor", Modo.BING, setOf(BELLEZA)),
        Tienda("druni.es", "Druni", Modo.BING, setOf(BELLEZA)),
        Tienda("sephora.es", "Sephora", Modo.BING, setOf(BELLEZA)),
        // Libros
        Tienda("casadellibro.com", "Casa del Libro", Modo.BING, setOf(LIBROS)),
        // Juguetes
        Tienda("toysrus.es", "Toys R Us", Modo.BING, setOf(JUGUETES)),
        Tienda("juguettos.com", "Juguettos", Modo.BING, setOf(JUGUETES)),
        Tienda("lego.com", "LEGO", Modo.BING, setOf(JUGUETES)),
        // Supermercado
        Tienda("eroski.es", "Eroski", Modo.BING, setOf(SUPER)),
    )

    /** Nombre de la tienda por su dominio, si está en el catálogo. */
    fun nombre(dominio: String): String? =
        TODAS.firstOrNull { dominio == it.dominio || dominio.endsWith("." + it.dominio) }?.nombre

    /**
     * Tiendas donde buscar un producto de esa categoría: las del catálogo que no estén apagadas en Ajustes
     * más las que haya añadido el usuario (estas, por Bing).
     */
    fun para(c: Categoria, apagadas: Set<String>, extra: List<String>): List<Tienda> =
        TODAS.filter { it.sirvePara(c) && it.dominio !in apagadas } +
            extra.filter { e -> TODAS.none { it.dominio == e } }.map { Tienda(it, Http.tienda("https://$it"), Modo.BING) }
}
