package com.catapult.cucharon.datos

import org.json.JSONArray
import org.json.JSONObject

/**
 * Una receta guardada. Además de la receta ya ordenada se guarda el texto de donde salió
 * (descripción, subtítulos y transcripción del audio) para poder revisarla, volver a sacarla
 * o mandársela a Claude.
 */
data class Receta(
    val id: String,
    val titulo: String,
    val autor: String = "",
    val url: String = "",
    val plataforma: String = "",
    /** Ruta de la foto guardada en el móvil, o vacía. */
    val foto: String = "",
    val raciones: String = "",
    val tiempo: String = "",
    val ingredientes: List<String> = emptyList(),
    val pasos: List<String> = emptyList(),
    val notas: String = "",
    val textoDescripcion: String = "",
    val textoSubtitulos: String = "",
    val textoAudio: String = "",
    val textoComentarios: String = "",
    val textoPantalla: String = "",
    /** Página web de donde salió la receta exacta, si el vídeo la enlazaba. */
    val webReceta: String = "",
    /** Nombres de las categorías del recetario (ver [Categorias]). */
    val categorias: List<String> = emptyList(),
    val fecha: Long = System.currentTimeMillis(),
    val favorita: Boolean = false,
) {
    val tieneTextoOriginal: Boolean
        get() = listOf(textoDescripcion, textoSubtitulos, textoAudio, textoComentarios, textoPantalla).any { it.isNotBlank() }

    fun aJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("titulo", titulo)
        put("autor", autor)
        put("url", url)
        put("plataforma", plataforma)
        put("foto", foto)
        put("raciones", raciones)
        put("tiempo", tiempo)
        put("ingredientes", JSONArray(ingredientes))
        put("pasos", JSONArray(pasos))
        put("notas", notas)
        put("textoDescripcion", textoDescripcion)
        put("textoSubtitulos", textoSubtitulos)
        put("textoAudio", textoAudio)
        put("textoComentarios", textoComentarios)
        put("textoPantalla", textoPantalla)
        put("webReceta", webReceta)
        put("categorias", JSONArray(categorias))
        put("fecha", fecha)
        put("favorita", favorita)
    }

    /** La receta como texto, para compartirla por WhatsApp o donde sea. */
    fun comoTexto(): String = buildString {
        appendLine(titulo)
        val datos = listOfNotNull(
            raciones.takeIf { it.isNotBlank() }?.let { "Raciones: $it" },
            tiempo.takeIf { it.isNotBlank() }?.let { "Tiempo: $it" },
        )
        if (datos.isNotEmpty()) appendLine(datos.joinToString(" · "))
        if (ingredientes.isNotEmpty()) {
            appendLine()
            appendLine("INGREDIENTES")
            ingredientes.forEach { appendLine("• $it") }
        }
        if (pasos.isNotEmpty()) {
            appendLine()
            appendLine("PASOS")
            pasos.forEachIndexed { i, p -> appendLine("${i + 1}. $p") }
        }
        if (notas.isNotBlank()) {
            appendLine()
            appendLine("NOTAS")
            appendLine(notas)
        }
        if (url.isNotBlank()) {
            appendLine()
            append(url)
        }
    }.trim()

    companion object {
        fun deJson(o: JSONObject): Receta = Receta(
            id = o.getString("id"),
            titulo = o.optString("titulo"),
            autor = o.optString("autor"),
            url = o.optString("url"),
            plataforma = o.optString("plataforma"),
            foto = o.optString("foto"),
            raciones = o.optString("raciones"),
            tiempo = o.optString("tiempo"),
            ingredientes = o.optJSONArray("ingredientes").aLista(),
            pasos = o.optJSONArray("pasos").aLista(),
            notas = o.optString("notas"),
            textoDescripcion = o.optString("textoDescripcion"),
            textoSubtitulos = o.optString("textoSubtitulos"),
            textoAudio = o.optString("textoAudio"),
            textoComentarios = o.optString("textoComentarios"),
            textoPantalla = o.optString("textoPantalla"),
            webReceta = o.optString("webReceta"),
            categorias = o.optJSONArray("categorias").aLista(),
            fecha = o.optLong("fecha", System.currentTimeMillis()),
            favorita = o.optBoolean("favorita"),
        )

        private fun JSONArray?.aLista(): List<String> =
            if (this == null) emptyList() else List(length()) { optString(it) }.filter { it.isNotBlank() }
    }
}
