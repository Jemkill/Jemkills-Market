package com.catapult.cucharon.datos

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File

/**
 * Las recetas, una por archivo JSON en `files/recetas/` y sus fotos en `files/fotos/`.
 * Son pocas y pequeñas: se cargan todas al abrir la app.
 */
object Almacen {

    private lateinit var carpeta: File
    lateinit var carpetaFotos: File
        private set

    private val _recetas = MutableStateFlow<List<Receta>>(emptyList())
    val recetas: StateFlow<List<Receta>> = _recetas.asStateFlow()

    fun iniciar(contexto: Context) {
        carpeta = File(contexto.filesDir, "recetas").apply { mkdirs() }
        carpetaFotos = File(contexto.filesDir, "fotos").apply { mkdirs() }
        val leidas = carpeta.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            try {
                Receta.deJson(JSONObject(f.readText()))
            } catch (e: Exception) {
                Log.w("Almacen", "No se pudo leer ${f.name}", e)
                null
            }
        }
        _recetas.value = ordenar(leidas)
    }

    fun receta(id: String): Receta? = _recetas.value.firstOrNull { it.id == id }

    @Synchronized
    fun guardar(receta: Receta) {
        val tmp = File(carpeta, "${receta.id}.json.tmp")
        tmp.writeText(receta.aJson().toString(2))
        tmp.renameTo(File(carpeta, "${receta.id}.json"))
        _recetas.update { lista -> ordenar(lista.filterNot { it.id == receta.id } + receta) }
    }

    @Synchronized
    fun borrar(id: String) {
        val receta = receta(id)
        File(carpeta, "$id.json").delete()
        receta?.foto?.takeIf { it.isNotBlank() }?.let { File(it).delete() }
        _recetas.update { lista -> lista.filterNot { it.id == id } }
    }

    /** Al renombrar (nuevo ≠ null) o borrar (nuevo = null) una categoría, se cambia en todas las recetas. */
    @Synchronized
    fun cambiarCategoria(vieja: String, nueva: String?) {
        _recetas.value.filter { vieja in it.categorias }.forEach { r ->
            val cats = r.categorias.map { if (it == vieja) nueva else it }.filterNotNull().distinct()
            guardar(r.copy(categorias = cats))
        }
    }

    private fun ordenar(lista: List<Receta>) = lista.sortedByDescending { it.fecha }
}
