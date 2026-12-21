package com.catapult.seeker.datos

import com.catapult.seeker.buscar.Texto

/**
 * Tipo de producto: sirve para elegir en qué tiendas buscar y para agrupar y filtrar la lista. Si el
 * usuario no elige ninguno, se adivina por las palabras del nombre ([detectar]).
 */
enum class Categoria(val nombre: String, val emoji: String, private val palabras: List<String>) {
    ELECTRONICA(
        "Electrónica", "📱",
        listOf(
            "movil", "smartphone", "iphone", "galaxy", "pixel", "xiaomi", "redmi", "poco", "portatil", "laptop", "macbook",
            "tablet", "ipad", "auriculares", "airpods", "cascos", "televisor", "tv", "oled", "qled", "monitor", "camara",
            "smartwatch", "watch", "altavoz", "ordenador", "pc", "raton", "teclado", "ssd", "disco", "router", "kindle",
            "impresora", "proyector", "barra de sonido", "gpu", "rtx", "procesador", "ryzen", "intel", "fitbit",
        ),
    ),
    VIDEOJUEGOS(
        "Videojuegos", "🎮",
        listOf("switch", "nintendo", "playstation", "ps5", "ps4", "xbox", "videojuego", "steam deck", "zelda", "mario", "pokemon", "fifa", "ea sports fc", "call of duty"),
    ),
    HOGAR(
        "Hogar y bricolaje", "🏠",
        listOf(
            "taladro", "atornillador", "sofa", "silla", "mesa", "lampara", "aspiradora", "roomba", "robot aspirador",
            "cafetera", "freidora", "airfryer", "lavadora", "secadora", "frigorifico", "nevera", "microondas", "horno",
            "colchon", "almohada", "sarten", "olla", "herramienta", "dyson", "thermomix", "lavavajillas", "estanteria",
            "armario", "cortacesped", "barbacoa", "ventilador", "aire acondicionado", "calefactor", "deshumidificador",
        ),
    ),
    MODA(
        "Moda y calzado", "👟",
        listOf(
            "zapatillas", "camiseta", "pantalon", "vaqueros", "chaqueta", "abrigo", "vestido", "bolso", "gafas de sol",
            "sudadera", "zapatos", "botas", "jersey", "camisa", "falda", "mochila", "cartera", "cinturon", "air force",
            "jordan", "converse", "vans", "new balance",
        ),
    ),
    DEPORTE(
        "Deporte", "⚽",
        listOf(
            "bicicleta", "bici", "patinete", "raqueta", "pala de padel", "padel", "balon", "pesas", "mancuernas",
            "esterilla", "running", "garmin", "casco", "tienda de campana", "saco de dormir", "esqui", "snowboard",
        ),
    ),
    BELLEZA(
        "Belleza y perfumes", "💄",
        listOf(
            "perfume", "colonia", "eau de", "crema", "serum", "maquillaje", "champu", "secador", "plancha de pelo",
            "rizador", "pintalabios", "mascara", "base de maquillaje", "afeitadora", "depiladora", "cepillo electrico",
        ),
    ),
    LIBROS("Libros", "📚", listOf("libro", "novela", "comic", "manga", "tapa dura", "tapa blanda")),
    JUGUETES("Juguetes", "🧸", listOf("lego", "juguete", "muneca", "playmobil", "peluche", "puzzle", "funko", "hot wheels", "nerf", "barbie")),
    SUPER(
        "Supermercado", "🛒",
        listOf("cafe", "capsulas", "leche", "aceite", "detergente", "panales", "agua", "cerveza", "vino", "suavizante", "papel higienico", "cereales"),
    ),
    OTROS("Otros", "📦", emptyList());

    companion object {
        /** Categoría por las palabras del nombre; [OTROS] si no se reconoce. */
        fun detectar(nombre: String): Categoria {
            val n = " " + Texto.normalizar(nombre) + " "
            // Gana la que tenga la palabra más larga (más concreta: «robot aspirador» antes que «robot»).
            return entries.filter { it != OTROS }
                .mapNotNull { c -> c.palabras.filter { " $it " in n }.maxOfOrNull { it.length }?.let { c to it } }
                .maxByOrNull { it.second }?.first ?: OTROS
        }
    }
}
