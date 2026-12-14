package com.catapult.cucharon.extraer

/**
 * Adivina la categoría de una receta nueva por su título (y, si no basta, por los ingredientes).
 * Devuelve nombres de las categorías de serie; el importador solo usa las que sigan existiendo.
 */
object Categorizador {

    // Palabras del título (normalizadas, sin tildes) → categoría. Se mira la frase entera con espacios.
    private val porTitulo: List<Pair<String, List<String>>> = listOf(
        "Postres" to listOf(
            "postre", "tarta", "bizcocho", "galleta", "brownie", "flan", "helado", "mousse", "cheesecake", "magdalena",
            "muffin", "cupcake", "natillas", "arroz con leche", "crepe", "creps", "donut", "churro", "rosquilla",
            "torrija", "trufa", "bombon", "coulant", "tiramisu", "panna cotta", "pudin", "compota", "mermelada",
            "dulce", "cookie", "gofre", "waffle", "bundt", "roscon", "palmera", "chocolate", "caramelo",
        ),
        "Bebidas" to listOf(
            "batido", "smoothie", "zumo", "coctel", "limonada", "cafe", "frappe", "horchata", "sangria", "mojito",
            "infusion", "chocolate caliente", "bebida", "granizado", "kombucha",
        ),
        "Desayunos" to listOf(
            "desayuno", "tostada", "tortitas", "pancake", "porridge", "gachas", "granola", "overnight", "bowl de avena",
            "huevos revueltos", "huevos benedictinos", "brunch",
        ),
        "Salsas" to listOf("salsa", "alioli", "mayonesa", "pesto", "vinagreta", "chimichurri", "guacamole", "hummus", "bechamel"),
        "Ensaladas" to listOf("ensalada", "poke", "tabule", "coleslaw"),
        "Sopas y cremas" to listOf("sopa", "crema de", "caldo", "gazpacho", "salmorejo", "pure", "consome", "ramen", "cocido", "potaje", "guiso"),
        "Pasta y arroz" to listOf(
            "pasta", "espagueti", "spaghetti", "macarron", "lasana", "risotto", "arroz", "paella", "fideua", "noodles",
            "gnocchi", "nyoquis", "tallarines", "canelones", "carbonara", "bolonesa", "ravioli", "tortellini", "penne", "fideos",
        ),
        "Masas y panes" to listOf("pan ", "pizza", "empanada", "focaccia", "bollo", "brioche", "baguette", "masa", "chapata", "naan", "pita", "bagel", "tortilla de trigo", "wrap"),
        "Pescados y marisco" to listOf(
            "pescado", "salmon", "merluza", "bacalao", "atun", "gamba", "langostino", "calamar", "pulpo", "mejillon",
            "sepia", "dorada", "lubina", "almeja", "marisco", "boqueron", "sardina", "rape", "trucha", "ceviche", "sushi",
        ),
        "Carnes" to listOf(
            "pollo", "ternera", "cerdo", "cordero", "carne", "hamburguesa", "albondiga", "solomillo", "costilla", "pavo",
            "chuleta", "secreto", "presa", "lomo", "entrecot", "pechuga", "muslo", "alitas", "cachopo", "filete", "redondo",
            "carrillada", "rabo de toro", "kebab", "tacos", "pulled pork", "chorizo", "salchicha",
        ),
        "Huevos" to listOf("tortilla", "huevo", "revuelto", "frittata", "quiche", "shakshuka"),
        "Verduras y legumbres" to listOf(
            "verdura", "lenteja", "garbanzo", "alubia", "judia", "calabacin", "berenjena", "brocoli", "coliflor",
            "espinaca", "vegano", "vegetariano", "pisto", "menestra", "champinon", "seta", "patata", "boniato",
            "alcachofa", "calabaza", "pimientos rellenos", "falafel", "tofu",
        ),
        "Entrantes y tapas" to listOf(
            "tapa", "aperitivo", "entrante", "croqueta", "dip", "nachos", "empanadilla", "bruschetta", "pintxo", "pincho",
            "canape", "tosta", "bravas", "rollitos", "gyozas", "samosa", "montadito", "patatas fritas",
        ),
    )

    // Ingredientes que delatan la categoría cuando el título no dice nada.
    private val porIngredientes: List<Pair<String, List<String>>> = listOf(
        "Pescados y marisco" to listOf("salmon", "merluza", "bacalao", "atun", "gamba", "langostino", "calamar", "pulpo", "mejillon", "sepia", "dorada", "lubina"),
        "Carnes" to listOf("pollo", "ternera", "cerdo", "cordero", "carne picada", "pechuga", "solomillo", "pavo", "costilla"),
        "Pasta y arroz" to listOf("pasta", "espagueti", "macarron", "arroz", "fideo", "tallarin", "lasana"),
        "Verduras y legumbres" to listOf("lenteja", "garbanzo", "alubia", "tofu"),
    )

    fun adivinar(titulo: String, ingredientes: List<String>): String? {
        val t = " " + Texto.palabras(titulo).joinToString(" ") + " "
        // Gana la palabra que aparece antes en la lista (Postres antes que Huevos: «tarta de huevo» es un postre).
        for ((categoria, claves) in porTitulo) {
            if (claves.any { clave -> t.contains(" $clave") }) return categoria
        }
        val ing = ingredientes.map { " " + Texto.palabras(it).joinToString(" ") + " " }
        val dulces = listOf("azucar", "chocolate", "cacao", "vainilla", "nata", "levadura quimica", "glaseado", "edulcorante")
        val salados = listOf("ajo", "cebolla", "pimienta", "sal", "pimenton", "comino")
        val nDulces = ing.count { i -> dulces.any { i.contains(" $it") } }
        val nSalados = ing.count { i -> salados.any { i.contains(" $it ") } }
        if (nDulces >= 2 && nDulces > nSalados) return "Postres"
        for ((categoria, claves) in porIngredientes) {
            if (ing.any { i -> claves.any { i.contains(" $it") } }) return categoria
        }
        return null
    }
}
