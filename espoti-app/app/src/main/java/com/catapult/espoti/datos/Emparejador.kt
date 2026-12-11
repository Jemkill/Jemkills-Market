package com.catapult.espoti.datos

import java.text.Normalizer
import kotlin.math.abs

/**
 * Busca en la música del móvil las canciones de una lista (por ejemplo, importada de Spotify).
 * Compara títulos y artistas «limpios»: sin tildes, sin mayúsculas, sin «(Remastered 2011)»,
 * «- Live», «feat. …» ni signos.
 */
class Emparejador(canciones: List<Cancion>) {

    private val porId = canciones.associateBy { it.id }
    private val porTitulo: Map<String, List<Cancion>> = canciones.groupBy { limpiarTitulo(it.titulo) }
    private val titulosEnteros: List<Pair<Cancion, String>> = canciones.map { it to limpiar(it.titulo) }

    /** La canción del móvil que corresponde a la entrada, o null si no la tienes. */
    fun buscar(e: Entrada): Cancion? {
        // Si el id guardado sigue existiendo y es la misma canción, vale.
        e.idLocal?.let { id ->
            porId[id]?.let { c -> if (limpiarTitulo(c.titulo) == limpiarTitulo(e.titulo)) return c }
        }
        val titulo = limpiarTitulo(e.titulo)
        if (titulo.isEmpty()) return null
        val artistas = separarArtistas(e.artista)
        val candidatas = porTitulo[titulo].orEmpty()

        candidatas.firstOrNull { c -> coincideArtista(c.artista, artistas) }?.let { return it }

        // Mismo título y duración casi igual (±4 s): muy probablemente la misma, aunque el artista esté mal etiquetado.
        if (e.duracionMs > 0) {
            candidatas.firstOrNull { abs(it.duracionMs - e.duracionMs) <= 4_000 }?.let { return it }
        }

        // Archivos sin etiquetas, con el título tipo «Artista - Canción».
        if (artistas.isNotEmpty()) {
            titulosEnteros.firstOrNull { (_, t) ->
                t.contains(titulo) && artistas.any { a -> t.contains(a) }
            }?.let { return it.first }
        }
        return null
    }

    private fun coincideArtista(local: String, buscados: List<String>): Boolean {
        if (buscados.isEmpty()) return true
        val propios = separarArtistas(local)
        return buscados.any { b -> propios.any { p -> p == b || p.contains(b) || b.contains(p) } }
    }

    companion object {
        private val entreParentesis = Regex("""[(\[][^)\]]*[)\]]""")
        private val coletillas = Regex("""\s+-\s+.*(remaster|live|directo|version|versión|edit|mix|mono|stereo|acoustic|acústic).*$""", RegexOption.IGNORE_CASE)
        private val feat = Regex("""\s+(feat\.?|ft\.?|featuring|con)\s+.*$""", RegexOption.IGNORE_CASE)
        private val separadores = Regex("""\s*(,|&|;|/|\sy\s|\sand\s|\sx\s|feat\.?|ft\.?)\s*""", RegexOption.IGNORE_CASE)
        private val noAlfanumerico = Regex("""[^\p{L}\p{N}]+""")
        private val diacriticos = Regex("""\p{Mn}+""")

        fun limpiar(texto: String): String =
            Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
                .replace(diacriticos, "")
                .replace(noAlfanumerico, " ")
                .trim()

        fun limpiarTitulo(titulo: String): String =
            limpiar(titulo.replace(entreParentesis, " ").replace(coletillas, "").replace(feat, ""))

        fun separarArtistas(artistas: String): List<String> =
            artistas.split(separadores).map { limpiar(it) }.filter { it.isNotEmpty() }
    }
}
