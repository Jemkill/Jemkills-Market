package com.catapult.cucharon.datos

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Categoria(val nombre: String, val emoji: String) {
    val etiqueta: String get() = "$emoji $nombre"
}

/**
 * Las categorías del recetario, en el orden en que se enseñan (`files/categorias.json`).
 * Vienen unas de serie y el usuario puede añadir, renombrar, borrar y ordenar.
 */
object Categorias {

    val DE_SERIE = listOf(
        Categoria("Desayunos", "🍳"),
        Categoria("Entrantes y tapas", "🥟"),
        Categoria("Ensaladas", "🥗"),
        Categoria("Sopas y cremas", "🍲"),
        Categoria("Pasta y arroz", "🍝"),
        Categoria("Carnes", "🍗"),
        Categoria("Pescados y marisco", "🐟"),
        Categoria("Verduras y legumbres", "🥦"),
        Categoria("Huevos", "🥚"),
        Categoria("Masas y panes", "🍕"),
        Categoria("Postres", "🍰"),
        Categoria("Bebidas", "🥤"),
        Categoria("Salsas", "🫙"),
    )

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
                    Categoria(o.getString("nombre"), o.optString("emoji", EMOJI_POR_DEFECTO))
                }
            }
        }
    }

    fun buscar(nombre: String): Categoria? = _lista.value.firstOrNull { it.nombre == nombre }

    /** Etiqueta con emoji; si la categoría ya no existe, el nombre tal cual. */
    fun etiqueta(nombre: String): String = buscar(nombre)?.etiqueta ?: nombre

    /** Añade una categoría y devuelve su nombre (el de la que ya existía si se repite). */
    fun anadir(nombre: String, emoji: String = EMOJI_POR_DEFECTO): String? {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return null
        _lista.value.firstOrNull { it.nombre.equals(limpio, ignoreCase = true) }?.let { return it.nombre }
        guardar(_lista.value + Categoria(limpio, emoji.ifBlank { EMOJI_POR_DEFECTO }))
        return limpio
    }

    fun cambiar(vieja: Categoria, nombre: String, emoji: String) {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return
        if (limpio != vieja.nombre && _lista.value.any { it.nombre.equals(limpio, ignoreCase = true) }) return
        guardar(_lista.value.map { if (it == vieja) Categoria(limpio, emoji.ifBlank { EMOJI_POR_DEFECTO }) else it })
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
        nueva.forEach { a.put(JSONObject().put("nombre", it.nombre).put("emoji", it.emoji)) }
        val tmp = File(archivo.path + ".tmp")
        tmp.writeText(a.toString(2))
        tmp.renameTo(archivo)
    }
}
