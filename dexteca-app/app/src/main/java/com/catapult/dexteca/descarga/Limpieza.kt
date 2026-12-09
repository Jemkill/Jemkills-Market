package com.catapult.dexteca.descarga

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.text.Normalizer

/**
 * Deja cada página de WikiDex tal cual (con todas sus imágenes) pero sin lo que no es de los videojuegos:
 * las secciones del anime, las películas, el manga, el JCC, los juegos de mesa y los productos.
 */
object Limpieza {

    class Resultado(
        val html: String,
        val imagenes: Set<String>,
        val tipos: List<String>,
        val generacion: Int,
        val clase: String?,
        val miniatura: String?,
    )

    /** Palabras que delatan una sección que no es de los videojuegos (en el título, sin tildes). */
    private val fuera = listOf(
        "anime", "manga", "jcc", "juego de cartas", "tcg", "pelicula", "animacion", "juegos de mesa",
        "en productos", "merchandising", "serie de television", "cartas coleccionables",
    )

    private val ordinales = listOf(
        "primera", "segunda", "tercera", "cuarta", "quinta", "sexta", "septima", "octava", "novena", "decima",
    )

    fun limpiar(html: String, categorias: List<String>): Resultado {
        val doc = Jsoup.parseBodyFragment(html)
        val raiz = doc.selectFirst("div.mw-parser-output") ?: doc.body()

        // Lo que no sirve sin conexión o es de editar.
        raiz.select(".mw-editsection, #toc, .toc, audio, video, .mw-tmh-player, noscript").remove()

        quitarSecciones(raiz)
        quitarTitulosVacios(raiz)

        // Imágenes: dirección completa, sin «srcset» (se baja solo una versión de cada una).
        val imagenes = linkedSetOf<String>()
        for (img in raiz.select("img")) {
            val src = img.attr("src").ifEmpty { img.attr("data-src") }
            if (src.isEmpty()) continue
            val completa = when {
                src.startsWith("//") -> "https:$src"
                src.startsWith("/") -> "https://www.wikidex.net$src"
                else -> src
            }
            img.attr("src", completa)
            img.removeAttr("srcset")
            img.removeAttr("data-src")
            if (completa.startsWith("http")) imagenes += completa
        }

        // Enlaces: los de editar o a páginas que no existen se quedan en texto; los de las imágenes no llevan a nada.
        for (a in raiz.select("a[href]")) {
            val href = a.attr("href")
            when {
                a.hasClass("new") || href.startsWith("/index.php") -> a.unwrap()
                href.startsWith("/wiki/Archivo:") || href.startsWith("/wiki/Categor") -> a.removeAttr("href")
            }
        }

        // Datos para las listas: tipos, generación, clase (movimientos) e imagen principal.
        val cats = categorias.map { normalizar(it) }
        val tipos = cats.mapNotNull { c ->
            Regex("^(?:pokemon|movimientos) de tipo (.+)$").find(c)?.groupValues?.get(1)?.takeIf { it in TIPOS }
        }.distinct()
        val generacion = cats.firstNotNullOfOrNull { c ->
            if (!c.contains("generacion")) null
            else ordinales.indexOfFirst { c.contains("$it generacion") }.takeIf { it >= 0 }?.plus(1)
        } ?: 0
        val clase = cats.firstNotNullOfOrNull { c ->
            when {
                !c.startsWith("movimientos de la clase") -> null
                c.contains("fisic") -> "Físico"
                c.contains("especial") -> "Especial"
                c.contains("estado") -> "Estado"
                else -> null
            }
        }
        val miniatura = (raiz.selectFirst("[class*=cuadro] img") ?: raiz.selectFirst("table.datos img"))
            ?.attr("src")?.takeIf { it.startsWith("http") }

        return Resultado(raiz.outerHtml(), imagenes, tipos, generacion, clase, miniatura)
    }

    private fun nivel(e: Element): Int {
        val t = e.tagName()
        if (t.length == 2 && t[0] == 'h' && t[1] in '1'..'6') return t[1].digitToInt()
        if (e.hasClass("mw-heading")) {
            val h = e.selectFirst("h1, h2, h3, h4, h5, h6") ?: return 0
            return h.tagName()[1].digitToInt()
        }
        return 0
    }

    private fun prohibida(titulo: String): Boolean {
        val t = normalizar(titulo)
        return fuera.any { t.contains(it) }
    }

    /** Quita cada sección prohibida con todo lo que hay debajo hasta el siguiente título de su nivel o superior. */
    private fun quitarSecciones(raiz: Element) {
        var cortando = 0
        for (e in raiz.children().toList()) {
            val n = nivel(e)
            if (n > 0) {
                if (cortando > 0 && n > cortando) { e.remove(); continue }
                cortando = 0
                if (prohibida(e.text())) { cortando = n; e.remove() }
            } else if (cortando > 0) {
                e.remove()
            }
        }
    }

    /** Quita los títulos que se han quedado sin nada debajo (p. ej. «Otras apariciones» sin el anime). */
    private fun quitarTitulosVacios(raiz: Element) {
        val hijos = raiz.children().toList()
        val quitar = mutableSetOf<Element>()
        // De abajo arriba: un título está vacío si lo siguiente que queda es otro título de su nivel o superior.
        var siguienteNivel = 99 // nivel de lo siguiente que queda: 0 = contenido, 99 = final de la página
        for (e in hijos.asReversed()) {
            val n = nivel(e)
            if (n == 0) {
                if (e.tagName() == "div" && e.childrenSize() == 0 && e.text().isBlank() && e.attr("style").contains("clear")) continue
                siguienteNivel = 0
                continue
            }
            if (siguienteNivel != 0 && siguienteNivel <= n) quitar.add(e) else siguienteNivel = n
        }
        quitar.forEach { it.remove() }
    }

    fun normalizar(s: String): String {
        val t = s.replace('_', ' ').trim().lowercase()
        return Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }

    /** Claves de los tipos (sin tildes), en el orden de la tabla de tipos. */
    val TIPOS = listOf(
        "normal", "fuego", "agua", "planta", "electrico", "hielo", "lucha", "veneno", "tierra",
        "volador", "psiquico", "bicho", "roca", "fantasma", "dragon", "siniestro", "acero", "hada",
    )
}
