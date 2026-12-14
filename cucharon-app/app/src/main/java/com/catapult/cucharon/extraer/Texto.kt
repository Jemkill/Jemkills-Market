package com.catapult.cucharon.extraer

import java.text.Normalizer

/** Utilidades de texto en español: sin tildes, por palabras, números escritos con letras. */
object Texto {

    private val marcas = Regex("\\p{Mn}+")

    /** Minúsculas y sin tildes (la ñ se queda en «n»), para comparar. */
    fun normalizar(s: String): String =
        marcas.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")

    /** Palabras normalizadas, sin signos. */
    fun palabras(s: String): List<String> =
        normalizar(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    fun capitalizar(s: String): String = s.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

    /** Quita emojis y otros símbolos (dejando ½, ¼, ¾ y letras, números y signos normales). */
    fun sinEmojis(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val tipo = Character.getType(cp)
            val esSimbolo = tipo == Character.OTHER_SYMBOL.toInt() ||
                tipo == Character.SURROGATE.toInt() ||
                tipo == Character.PRIVATE_USE.toInt() ||
                cp == 0xFE0F || cp == 0x200D || cp == 0x20E3 ||
                (cp in 0x1F000..0x1FFFF)
            if (!esSimbolo) sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    // --- Números escritos con letras («doscientos gramos») ---

    private val valores: Map<String, Int> = buildMap {
        val basicos = listOf(
            "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez",
            "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve",
            "veinte", "veintiuno", "veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis",
            "veintisiete", "veintiocho", "veintinueve",
        )
        basicos.forEachIndexed { i, p -> put(p, i) }
        put("un", 1); put("una", 1); put("veintiun", 21); put("veintiuna", 21)
        listOf("treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
            .forEachIndexed { i, p -> put(p, (i + 3) * 10) }
        put("cien", 100); put("ciento", 100); put("quinientos", 500); put("quinientas", 500)
        listOf("dos", "tres", "cuatro", "quin", "seis", "sete", "ocho", "nove").forEachIndexed { i, p ->
            put("${p}cientos", (i + 2) * 100)
            put("${p}cientas", (i + 2) * 100)
        }
        put("mil", 1000)
    }

    fun esPalabraNumero(p: String) = p in valores || p == "medio" || p == "media"

    /**
     * Lee una cantidad que empiece en [desde]: cifras («200», «1,5»), fracciones («1/2», «½»)
     * o palabras («doscientos cincuenta», «medio», «un cuarto»).
     * Devuelve el valor, cuántas palabras ocupa y si era solo «un/una» (que muchas veces no es cantidad).
     */
    fun leerCantidad(p: List<String>, desde: Int): Cantidad? {
        if (desde >= p.size) return null
        val primera = p[desde]
        primera.replace(',', '.').toDoubleOrNull()?.let { return Cantidad(it, 1, false) }
        when (primera) {
            "½" -> return Cantidad(0.5, 1, false)
            "¼" -> return Cantidad(0.25, 1, false)
            "¾" -> return Cantidad(0.75, 1, false)
            "medio", "media" -> return Cantidad(0.5, 1, false)
        }
        if ((primera == "un" || primera == "una") && p.getOrNull(desde + 1) == "cuarto") return Cantidad(0.25, 2, false)
        if ((primera == "un" || primera == "una") && p.getOrNull(desde + 1) in setOf("medio", "media")) return Cantidad(0.5, 2, false)
        if (primera !in valores) return null

        var total = 0
        var actual = 0
        var i = desde
        while (i < p.size) {
            val w = p[i]
            val v = valores[w]
            if (v != null) {
                if (v == 1000) {
                    total += (if (actual == 0) 1 else actual) * 1000
                    actual = 0
                } else {
                    actual += v
                }
                i++
            } else if (w == "y" && actual % 100 in 30..90 && actual % 10 == 0 && p.getOrNull(i + 1)?.let { valores[it] in 1..9 } == true) {
                i++
            } else {
                break
            }
        }
        val soloUn = i - desde == 1 && (primera == "un" || primera == "una")
        return Cantidad((total + actual).toDouble(), i - desde, soloUn)
    }

    data class Cantidad(val valor: Double, val palabras: Int, val soloUn: Boolean) {
        fun texto(): String = when {
            valor == 0.5 -> "½"
            valor == 0.25 -> "¼"
            valor == 0.75 -> "¾"
            valor % 1.0 == 0.0 -> valor.toLong().toString()
            else -> valor.toString().replace('.', ',')
        }
    }
}
