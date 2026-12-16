package com.atajosbotones.app.profundidad

import android.content.Context
import android.graphics.Typeface
import java.io.File

/**
 * Fuentes del reloj del efecto profundidad. Las de iOS 26 (SF Pro, SF Pro Rounded, New York) son de Apple y su
 * licencia no deja usarlas fuera de sus aparatos, así que van las libres (OFL, de Google Fonts) que más se
 * parecen. Todas son fuentes variables (un archivo con todos los grosores, eje `wght`), en `assets/fuentes/`
 * con sus licencias en `assets/fuentes/licencias/`.
 *
 * Las que tienen eje de **ancho** (`wdth`, [Fuente.anchoMin]) se alargan como en iOS 26: la propia fuente
 * estrecha las cifras y se dibujan más altas, sin deformarlas (ver [VistaProfundidad]).
 */
object Fuentes {
    /** [anchoMin]: el `wdth` más estrecho de la fuente, o `null` si no tiene eje de ancho. */
    class Fuente(val nombre: String, val archivo: String?, val anchoMin: Float? = null)

    val lista = listOf(
        Fuente("Sistema (Roboto)", null),
        Fuente("Inter · como SF Pro", "inter.ttf"),
        Fuente("Nunito · como SF Pro Rounded", "nunito.ttf"),
        Fuente("Source Serif · como New York", "sourceserif4.ttf"),
        Fuente("Oswald · alta y estrecha", "oswald.ttf"),
        Fuente("Big Shoulders · estarcida", "bigshouldersstencil.ttf"),
        // Con eje de ancho: se alargan sin deformarse.
        Fuente("Roboto Flex · se alarga ↕", "robotoflex.ttf", 25f),
        Fuente("Mona Sans · se alarga ↕", "monasans.ttf", 75f),
        Fuente("Instrument Sans · se alarga ↕", "instrumentsans.ttf", 75f),
        Fuente("Archivo · se alarga ↕", "archivo.ttf", 62f),
        Fuente("Encode Sans · se alarga ↕", "encodesans.ttf", 75f),
        Fuente("Bricolage Grotesque · se alarga ↕", "bricolagegrotesque.ttf", 75f),
        Fuente("Anybody · se alarga ↕", "anybody.ttf", 50f),
        Fuente("Saira · se alarga ↕", "saira.ttf", 50f),
        Fuente("Roboto Serif · se alarga ↕", "robotoserif.ttf", 50f),
    )

    val pesos = listOf("Fina" to 100, "Ligera" to 300, "Normal" to 400, "Gruesa" to 700, "Negra" to 900)

    fun fuente(i: Int) = lista.getOrNull(i) ?: lista[0]

    private val cache = HashMap<String, Typeface>()

    /** La fuente [fuente] con el grosor de la posición [grosor] de [pesos], a su ancho normal. */
    fun tipo(c: Context, fuente: Int, grosor: Int) = conPeso(c, fuente, pesos[grosor.coerceIn(0, pesos.size - 1)].second)

    fun conPeso(c: Context, fuente: Int, peso: Int) = variable(c, fuente, peso, null)

    /**
     * La fuente con un grosor y (si tiene eje de ancho) un `wdth` concretos. Los valores fuera de rango los ajusta
     * la propia fuente. Se redondean para no crear una fuente nueva por cada píxel del deslizador.
     */
    @Synchronized
    fun variable(c: Context, fuente: Int, peso: Int, ancho: Float?): Typeface {
        val f = fuente(fuente)
        val p = (peso / 10) * 10
        val w = if (f.anchoMin != null) Math.round(ancho ?: 100f) else null
        return cache.getOrPut("$fuente/$p/$w") {
            val nombre = f.archivo ?: return@getOrPut Typeface.create(Typeface.SANS_SERIF, p, false)
            try {
                // «opsz» alto: el diseño para tamaños grandes (como SF Pro Display); si la fuente no tiene ese eje,
                // se ignora.
                val ajustes = buildString {
                    append("'wght' $p, 'opsz' 72")
                    if (w != null) append(", 'wdth' $w")
                }
                Typeface.Builder(archivo(c, nombre)).setFontVariationSettings(ajustes).build()
            } catch (_: Exception) {
                Typeface.create(Typeface.SANS_SERIF, p, false)
            }
        }
    }

    /**
     * La fuente copiada de los assets a un archivo (una vez): así Android la lee del disco en vez de copiarla
     * entera en memoria cada vez que cambia el grosor o el ancho.
     */
    private fun archivo(c: Context, nombre: String): File {
        val destino = File(File(c.noBackupFilesDir, "fuentes").apply { mkdirs() }, nombre)
        // Se vuelve a copiar si la app se ha actualizado después (por si cambia la fuente).
        val actualizada = try {
            c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime
        } catch (_: Exception) {
            0L
        }
        if (!destino.exists() || destino.length() == 0L || destino.lastModified() < actualizada) {
            val temporal = File(destino.path + ".tmp")
            c.assets.open("fuentes/$nombre").use { e -> temporal.outputStream().use { e.copyTo(it) } }
            temporal.renameTo(destino)
        }
        return destino
    }
}
