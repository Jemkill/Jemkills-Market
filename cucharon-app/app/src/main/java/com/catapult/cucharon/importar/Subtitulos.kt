package com.catapult.cucharon.importar

import org.json.JSONObject

/** Convierte un archivo de subtítulos (VTT, SRT, json3, TTML/srv) en líneas de texto sin repetir. */
object Subtitulos {

    private val etiquetas = Regex("<[^>]+>")
    private val tiempo = Regex("-->|^\\d{1,2}:\\d{2}")

    fun aLineas(contenido: String, extension: String): List<String> {
        val brutas = when (extension.lowercase()) {
            "json3" -> deJson3(contenido)
            "ttml", "srv1", "srv2", "srv3", "xml" -> deXml(contenido)
            else -> deVttOSrt(contenido)
        }
        return sinRepeticiones(brutas.map { limpiar(it) }.filter { it.isNotBlank() })
    }

    private fun deVttOSrt(s: String): List<String> = s.lines().filterNot { l ->
        val t = l.trim()
        t.isEmpty() || t == "WEBVTT" || t.startsWith("Kind:") || t.startsWith("Language:") ||
            t.startsWith("NOTE") || t.startsWith("STYLE") || t.all { it.isDigit() } || tiempo.containsMatchIn(t)
    }

    private fun deJson3(s: String): List<String> {
        val eventos = JSONObject(s).optJSONArray("events") ?: return emptyList()
        return (0 until eventos.length()).mapNotNull { i ->
            val segs = eventos.optJSONObject(i)?.optJSONArray("segs") ?: return@mapNotNull null
            (0 until segs.length()).joinToString("") { segs.optJSONObject(it)?.optString("utf8").orEmpty() }
        }.flatMap { it.lines() }
    }

    private fun deXml(s: String): List<String> =
        Regex("<(p|text)[^>]*>(.*?)</(p|text)>", RegexOption.DOT_MATCHES_ALL).findAll(s)
            .map { it.groupValues[2].replace(Regex("<br\\s*/?>"), "\n") }
            .flatMap { it.lines() }
            .toList()

    private fun limpiar(s: String): String =
        etiquetas.replace(s, "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'").replace("&quot;", "\"")
            .replace("&nbsp;", " ").replace(Regex("\\[(música|music|aplausos|risas)]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ").trim()

    /**
     * Los subtítulos automáticos de YouTube repiten cada línea dos o tres veces (van «rodando»):
     * se quitan las repetidas y las que ya estaban contenidas en la anterior.
     */
    private fun sinRepeticiones(lineas: List<String>): List<String> {
        val salida = mutableListOf<String>()
        for (l in lineas) {
            val ultima = salida.lastOrNull()
            when {
                ultima == null -> salida += l
                l == ultima || ultima.endsWith(l) -> Unit
                l.startsWith(ultima) -> salida[salida.lastIndex] = l
                else -> salida += l
            }
        }
        return salida
    }

    /** Si casi no tiene puntos, es habla transcrita (subtítulos automáticos) y no texto escrito. */
    fun pareceHabla(lineas: List<String>): Boolean {
        val texto = lineas.joinToString(" ")
        val palabras = texto.split(' ').count { it.isNotBlank() }
        val puntos = texto.count { it == '.' || it == '!' || it == '?' }
        return palabras > 0 && puntos * 25 < palabras
    }
}
