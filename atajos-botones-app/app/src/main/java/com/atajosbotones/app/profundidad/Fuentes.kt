package com.atajosbotones.app.profundidad

import android.content.Context
import android.graphics.Typeface
import java.io.File

/**
 * Fuentes del reloj del efecto profundidad.
 * - Las de iOS 26 (SF Pro…) son de Apple y no se pueden meter en el APK: van las libres (OFL, de Google Fonts)
 *   que más se parecen, en `assets/fuentes/` con sus licencias en `assets/fuentes/licencias/`.
 * - Las de HyperOS (la del reloj de su pantalla de bloqueo es MiSans Rounded) **no van en el APK**: se leen del
 *   propio móvil (`/product/fonts`). Solo salen en la lista si el móvil las tiene.
 *
 * Todas son variables (eje de grosor `wght`). Las que tienen eje de **ancho** (`wdth`) estrechan o ensanchan las
 * cifras sin deformarlas, y las de HyperOS tienen además eje de **alto** (`HGHT`): así alarga HyperOS su reloj.
 * Cómo se usan los ejes al alargar: [VistaProfundidad].
 *
 * Las posiciones de [lista] se guardan en los ajustes: las nuevas, siempre al final.
 */
object Fuentes {
    /**
     * [archivo]: en los assets, o una ruta absoluta si es del móvil. [wdth]: mínimo, normal y máximo del eje de
     * ancho (o `null`). [hght]: mínimo y máximo del eje de alto (o `null`); el mínimo es la altura normal.
     */
    class Fuente(
        val nombre: String,
        val archivo: String?,
        val wdth: Triple<Float, Float, Float>? = null,
        val hght: Pair<Float, Float>? = null,
    ) {
        val delMovil get() = archivo?.startsWith("/") == true
        fun disponible() = !delMovil || File(archivo!!).canRead()
    }

    private const val MOVIL = "/product/fonts/"

    val lista = listOf(
        Fuente("Sistema (Roboto)", null),
        Fuente("Inter · como SF Pro", "inter.ttf"),
        Fuente("Nunito · como SF Pro Rounded", "nunito.ttf"),
        Fuente("Source Serif · como New York", "sourceserif4.ttf"),
        Fuente("Oswald · alta y estrecha", "oswald.ttf"),
        Fuente("Big Shoulders · estarcida", "bigshouldersstencil.ttf"),
        Fuente("Roboto Flex · se alarga ↕", "robotoflex.ttf", Triple(25f, 100f, 151f)),
        Fuente("Mona Sans · se alarga ↕", "monasans.ttf", Triple(75f, 100f, 125f)),
        Fuente("Instrument Sans · se alarga ↕", "instrumentsans.ttf", Triple(75f, 100f, 100f)),
        Fuente("Archivo · se alarga ↕", "archivo.ttf", Triple(62f, 100f, 125f)),
        Fuente("Encode Sans · se alarga ↕", "encodesans.ttf", Triple(75f, 75f, 125f)),
        Fuente("Bricolage Grotesque · se alarga ↕", "bricolagegrotesque.ttf", Triple(75f, 100f, 100f)),
        Fuente("Anybody · se alarga ↕", "anybody.ttf", Triple(50f, 100f, 150f)),
        Fuente("Saira · se alarga ↕", "saira.ttf", Triple(50f, 100f, 125f)),
        Fuente("Roboto Serif · se alarga ↕", "robotoserif.ttf", Triple(50f, 100f, 150f)),
        // Del móvil (HyperOS).
        Fuente("HyperOS · la de su reloj", MOVIL + "MiSansRoundedF.ttf", Triple(10f, 10f, 100f), 10f to 100f),
        Fuente("HyperOS · cuadrada", MOVIL + "MiSansSquareF.ttf", Triple(10f, 10f, 100f), 10f to 100f),
        Fuente("HyperOS · RC", MOVIL + "MiSansRCF.ttf", Triple(10f, 10f, 100f), 10f to 100f),
        Fuente("HyperOS · condensada", MOVIL + "MiSansCondensed2T.ttf", Triple(10f, 100f, 200f)),
    )

    /** Las posiciones de [lista] que se pueden elegir en este móvil. */
    fun disponibles() = lista.indices.filter { lista[it].disponible() }

    val pesos = listOf("Fina" to 100, "Ligera" to 300, "Normal" to 400, "Gruesa" to 700, "Negra" to 900)

    fun fuente(i: Int) = lista.getOrNull(i) ?: lista[0]

    fun peso(grosor: Int) = pesos[grosor.coerceIn(0, pesos.size - 1)].second

    private val cache = HashMap<String, Typeface>()

    fun conPeso(c: Context, fuente: Int, peso: Int) = variable(c, fuente, peso, null, null)

    /**
     * La fuente con un grosor, un ancho y un alto concretos (`null`: el normal de la fuente; se ignoran si la
     * fuente no tiene ese eje). Se redondean para no crear una fuente nueva por cada píxel del deslizador.
     */
    @Synchronized
    fun variable(c: Context, fuente: Int, peso: Int, ancho: Float?, alto: Float?): Typeface {
        val f = fuente(fuente)
        val p = (peso / 10) * 10
        val w = f.wdth?.let { Math.round((ancho ?: it.second).coerceIn(it.first, it.third)) }
        val h = f.hght?.let { Math.round((alto ?: it.first).coerceIn(it.first, it.second)) }
        return cache.getOrPut("$fuente/$p/$w/$h") {
            val nombre = f.archivo ?: return@getOrPut Typeface.create(Typeface.SANS_SERIF, p, false)
            try {
                // «opsz» alto: el diseño para tamaños grandes; si la fuente no tiene ese eje, se ignora.
                val ajustes = buildString {
                    append("'wght' $p, 'opsz' 72")
                    if (w != null) append(", 'wdth' $w")
                    if (h != null) append(", 'HGHT' $h")
                }
                val archivo = if (f.delMovil) File(nombre) else copia(c, nombre)
                Typeface.Builder(archivo).setFontVariationSettings(ajustes).build()
            } catch (_: Exception) {
                Typeface.create(Typeface.SANS_SERIF, p, false)
            }
        }
    }

    /**
     * La fuente de los assets copiada a un archivo (una vez): así Android la lee del disco en vez de copiarla
     * entera en memoria cada vez que cambia el grosor o el ancho.
     */
    private fun copia(c: Context, nombre: String): File {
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
