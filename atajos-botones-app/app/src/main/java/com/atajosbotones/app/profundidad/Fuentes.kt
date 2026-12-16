package com.atajosbotones.app.profundidad

import android.content.Context
import android.graphics.Typeface

/**
 * Fuentes del reloj del efecto profundidad. Las de iOS 26 (SF Pro, SF Pro Rounded, New York) son de Apple y su
 * licencia no deja usarlas fuera de sus aparatos, así que van las libres (OFL, de Google Fonts) que más se
 * parecen. Son fuentes variables: un archivo por familia con todos los grosores (eje `wght`), en
 * `assets/fuentes/` con sus licencias en `assets/fuentes/licencias/`.
 */
object Fuentes {
    class Fuente(val nombre: String, val archivo: String?)

    val lista = listOf(
        Fuente("Sistema (Roboto)", null),
        Fuente("Inter · como SF Pro", "inter.ttf"),
        Fuente("Nunito · como SF Pro Rounded", "nunito.ttf"),
        Fuente("Source Serif · como New York", "sourceserif4.ttf"),
        Fuente("Oswald · alta y estrecha", "oswald.ttf"),
        Fuente("Big Shoulders · estarcida", "bigshouldersstencil.ttf"),
    )

    val pesos = listOf("Fina" to 100, "Ligera" to 300, "Normal" to 400, "Gruesa" to 700, "Negra" to 900)

    private val cache = HashMap<String, Typeface>()

    /** La fuente [fuente] con el grosor de la posición [grosor] de [pesos]. */
    fun tipo(c: Context, fuente: Int, grosor: Int) = conPeso(c, fuente, pesos[grosor.coerceIn(0, pesos.size - 1)].second)

    @Synchronized
    fun conPeso(c: Context, fuente: Int, peso: Int): Typeface {
        val f = lista.getOrNull(fuente) ?: lista[0]
        return cache.getOrPut("$fuente/$peso") {
            val archivo = f.archivo
            if (archivo == null) {
                Typeface.create(Typeface.SANS_SERIF, peso, false)
            } else {
                try {
                    // «opsz» alto: el diseño para tamaños grandes (como SF Pro Display); si la fuente no tiene
                    // ese eje, se ignora, y los valores fuera de rango se ajustan a los de la fuente.
                    Typeface.Builder(c.assets, "fuentes/$archivo")
                        .setFontVariationSettings("'wght' $peso, 'opsz' 72")
                        .build()
                } catch (_: Exception) {
                    Typeface.create(Typeface.SANS_SERIF, peso, false)
                }
            }
        }
    }
}
