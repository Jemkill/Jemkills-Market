package com.catapult.cucharon.datos

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * [icono] es la clave de un dibujo pixel art (`ui/Pixel.kt`, `ICONOS`); vacío = el [emoji] dibujado en
 * pixel art.
 */
data class Categoria(val nombre: String, val emoji: String, val icono: String = "") {
    val etiqueta: String get() = "$emoji $nombre"
}

/**
 * Las categorías del recetario, en el orden en que se enseñan (`files/categorias.json`).
 * Vienen unas de serie y el usuario puede añadir, renombrar, borrar y ordenar.
 */
object Categorias {

    val DE_SERIE = listOf(
        Categoria("Desayunos", "🍳", "cafe"),
        Categoria("Entrantes y tapas", "🥟", "tapa"),
        Categoria("Ensaladas", "🥗", "ensalada"),
        Categoria("Sopas y cremas", "🍲", "sopa"),
        Categoria("Pasta y arroz", "🍝", "pasta"),
        Categoria("Carnes", "🍗", "carne"),
        Categoria("Pescados y marisco", "🐟", "pescado"),
        Categoria("Verduras y legumbres", "🥦", "verdura"),
        Categoria("Huevos", "🥚", "huevo"),
        Categoria("Masas y panes", "🍕", "pan"),
        Categoria("Postres", "🍰", "tarta"),
        Categoria("Bebidas", "🥤", "bebida"),
        Categoria("Salsas", "🫙", "salsa"),
    )

    /**
     * Palabras que eligen el dibujo de una categoría nueva por su nombre, de la más concreta a la más general.
     * Las de 3 letras o menos tienen que ser la palabra entera; las demás valen como comienzo («ensalad…»).
     */
    private val PALABRAS_ICONO = listOf(
        "pizza" to listOf("pizza", "focaccia", "calzone"),
        "hamburguesa" to listOf("hamburgues", "burger", "rapida", "fast", "perrito", "hot"),
        "helado" to listOf("helado", "granizad", "polo", "sorbete", "frozen"),
        "galleta" to listOf("galleta", "cookie", "merienda", "snack", "brownie"),
        "cumple" to listOf("cumple", "fiesta", "celebra", "navidad", "navideñ", "pascua", "evento"),
        "taper" to listOf("taper", "tupper", "batch", "semana", "semanal", "trabajo", "oficina", "llevar", "congela"),
        "picante" to listOf("picante", "mexican", "curry", "spicy", "chile", "tex", "thai", "india"),
        "hoja" to listOf("vegan", "vegetarian", "sano", "sana", "saludable", "light", "fit", "dieta", "healthy", "sin", "keto"),
        "sarten" to listOf("frito", "frita", "fritura", "plancha", "saltead", "sarten", "wok", "airfryer", "freidora"),
        "olla" to listOf("guiso", "cuchara", "olla", "estofad", "puchero", "cocido", "potaje", "lenta", "invierno"),
        "cafe" to listOf("desayun", "cafe", "te", "infusion", "brunch", "tostada"),
        "tapa" to listOf("tapa", "entrante", "aperitiv", "pincho", "picoteo", "canape", "dip", "cena"),
        "ensalada" to listOf("ensalad", "bowl", "poke", "verano"),
        "sopa" to listOf("sopa", "crema", "caldo", "pure", "gazpacho", "salmorejo"),
        "pasta" to listOf("pasta", "arroz", "risotto", "paella", "fideo", "fideua", "espagueti", "macarron", "lasaña", "noodle", "ramen", "italian", "asiatic", "japones", "chin"),
        "carne" to listOf("carne", "pollo", "cerdo", "ternera", "cordero", "pavo", "barbacoa", "bbq", "asado", "embutido"),
        "pescado" to listOf("pescado", "marisco", "pez", "atun", "salmon", "bacalao", "gamba", "sushi", "mar"),
        "verdura" to listOf("verdura", "legumbre", "hortaliza", "vegetal", "garbanzo", "lenteja", "patata"),
        "huevo" to listOf("huevo", "tortilla", "revuelto"),
        "pan" to listOf("masa", "pan", "panes", "bolleria", "empanada", "hojaldre", "bocadillo", "sandwich", "pancake", "crep"),
        "tarta" to listOf("postre", "tarta", "dulce", "bizcocho", "pastel", "reposteria", "chocolate", "flan", "pasteleria"),
        "bebida" to listOf("bebida", "coctel", "coctail", "batido", "zumo", "smoothie", "licor", "vino", "refresco", "cafeteria"),
        "salsa" to listOf("salsa", "aliño", "aderezo", "conserva", "mermelada", "encurtid", "salsas"),
    )

    /** Dibujo que mejor encaja con el nombre de una categoría, o "" si ninguno (se usa su emoji). */
    fun adivinarIcono(nombre: String): String {
        val palabras = normalizar(nombre).split(Regex("[^a-zñ]+")).filter { it.isNotEmpty() }
        for ((icono, claves) in PALABRAS_ICONO) {
            val ok = claves.any { k ->
                val kk = normalizar(k)
                palabras.any { p -> if (kk.length <= 3) p == kk || p == kk + "s" || p == kk + "es" else p.startsWith(kk) }
            }
            if (ok) return icono
        }
        return ""
    }

    private fun normalizar(s: String): String =
        java.text.Normalizer.normalize(s.lowercase().replace("ñ", "\u0001"), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace("\u0001", "ñ")

    const val EMOJI_POR_DEFECTO = "🍽️"

    private lateinit var archivo: File
    private val _lista = MutableStateFlow(DE_SERIE)
    val lista: StateFlow<List<Categoria>> = _lista.asStateFlow()

    fun iniciar(contexto: Context) {
        archivo = File(contexto.filesDir, "categorias.json")
        if (archivo.exists()) {
            runCatching {
                val a = JSONArray(archivo.readText())
                _lista.value = (0 until a.length()).map { i ->
                    val o = a.getJSONObject(i)
                    val nombre = o.getString("nombre")
                    // Las guardadas antes de que hubiera dibujos: el de serie o el que encaje con el nombre.
                    val icono = if (o.has("icono")) o.getString("icono")
                    else DE_SERIE.firstOrNull { it.nombre == nombre }?.icono ?: adivinarIcono(nombre)
                    Categoria(nombre, o.optString("emoji", EMOJI_POR_DEFECTO), icono)
                }
            }
        }
    }

    fun buscar(nombre: String): Categoria? = _lista.value.firstOrNull { it.nombre == nombre }

    /** Etiqueta con emoji; si la categoría ya no existe, el nombre tal cual. */
    fun etiqueta(nombre: String): String = buscar(nombre)?.etiqueta ?: nombre

    /** Añade una categoría y devuelve su nombre (el de la que ya existía si se repite). */
    fun anadir(nombre: String, emoji: String = EMOJI_POR_DEFECTO, icono: String? = null): String? {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return null
        _lista.value.firstOrNull { it.nombre.equals(limpio, ignoreCase = true) }?.let { return it.nombre }
        guardar(_lista.value + Categoria(limpio, emoji.ifBlank { EMOJI_POR_DEFECTO }, icono ?: adivinarIcono(limpio)))
        return limpio
    }

    fun cambiar(vieja: Categoria, nombre: String, emoji: String, icono: String) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return
        if (limpio != vieja.nombre && _lista.value.any { it.nombre.equals(limpio, ignoreCase = true) }) return
        guardar(_lista.value.map { if (it == vieja) Categoria(limpio, emoji.ifBlank { EMOJI_POR_DEFECTO }, icono) else it })
        if (limpio != vieja.nombre) Almacen.cambiarCategoria(vieja.nombre, limpio)
    }

    fun borrar(c: Categoria) {
        guardar(_lista.value - c)
        Almacen.cambiarCategoria(c.nombre, null)
    }

    fun mover(c: Categoria, desplazamiento: Int) {
        val l = _lista.value.toMutableList()
        val i = l.indexOf(c)
        val j = i + desplazamiento
        if (i < 0 || j !in l.indices) return
        l.removeAt(i)
        l.add(j, c)
        guardar(l)
    }

    private fun guardar(nueva: List<Categoria>) {
        _lista.value = nueva
        val a = JSONArray()
        nueva.forEach { a.put(JSONObject().put("nombre", it.nombre).put("emoji", it.emoji).put("icono", it.icono)) }
        val tmp = File(archivo.path + ".tmp")
        tmp.writeText(a.toString(2))
        tmp.renameTo(archivo)
    }
}
