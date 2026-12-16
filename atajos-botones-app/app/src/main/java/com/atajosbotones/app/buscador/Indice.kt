package com.atajosbotones.app.buscador

import android.content.Context
import java.io.File
import java.util.Calendar
import java.util.Locale

/**
 * Índice de todos los archivos del almacenamiento, hecho con Shizuku (`find` como usuario shell). A
 * diferencia del índice de Android (MediaStore), ve también `Android/data` y `Android/obb` y las carpetas
 * con `.nomedia`. Se guarda en disco y se rehace en segundo plano cuando tiene más de [EDAD_MAX].
 */
object Indice {
    const val RAIZ = "/storage/emulated/0/"
    private const val EDAD_MAX = 10 * 60_000L
    private const val ARCHIVO = "buscador_indice.tsv"

    class Archivo(val ruta: String, val tam: Long, val fecha: Long) {
        val nombre = ruta.substringAfterLast('/')
        val norm = normalizar(nombre)
        val rel = ruta.removePrefix(RAIZ)
        val relMin = rel.lowercase(Locale.ROOT)
        val ext = nombre.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    @Volatile
    var archivos: List<Archivo> = emptyList()
        private set

    /** Cuándo se hizo el índice (0: nunca). */
    @Volatile
    var hecho = 0L
        private set

    @Volatile
    private var trabajando = false

    @Volatile
    private var leidoDisco = false

    fun disponible() = archivos.isNotEmpty()

    /**
     * Carga el índice guardado y, si hay Shizuku y está viejo (o [forzar]), lo rehace. [alTerminar] se llama
     * (en otro hilo) si hay índice nuevo.
     */
    fun actualizar(c: Context, forzar: Boolean = false, alTerminar: (() -> Unit)? = null) {
        if (trabajando) return
        trabajando = true
        val app = c.applicationContext
        Thread {
            try {
                if (!leidoDisco) {
                    leidoDisco = true
                    if (leerDisco(app)) alTerminar?.invoke()
                }
                if ((forzar || System.currentTimeMillis() - hecho > EDAD_MAX) && rehacer(app)) alTerminar?.invoke()
            } catch (_: Throwable) {
            } finally {
                trabajando = false
            }
        }.start()
    }

    private fun rehacer(c: Context): Boolean {
        val salida = EnlacesBuscador.ejecutar("find $RAIZ -type f -printf '%s\\t%T@\\t%p\\n' 2>/dev/null") ?: return false
        val lista = ArrayList<Archivo>(40_000)
        for (linea in salida.lineSequence()) {
            val a = linea.split('\t', limit = 3)
            if (a.size < 3) continue
            val tam = a[0].toLongOrNull() ?: continue
            val fecha = (a[1].substringBefore('.').toLongOrNull() ?: 0L) * 1000
            val ruta = a[2]
            if (!ruta.startsWith(RAIZ) || oculto(ruta)) continue
            lista += Archivo(ruta, tam, fecha)
        }
        if (lista.isEmpty()) return false
        archivos = lista
        hecho = System.currentTimeMillis()
        guardarDisco(c, lista)
        return true
    }

    /** Fuera lo oculto (carpetas y archivos con punto) y las cachés de las apps: es ruido, no se busca. */
    private fun oculto(ruta: String): Boolean {
        val rel = ruta.substring(RAIZ.length)
        if (rel.startsWith(".") || rel.contains("/.")) return true
        if (rel.startsWith("Android/") && (rel.contains("/cache/") || rel.contains("/Cache/"))) return true
        return false
    }

    private fun guardarDisco(c: Context, lista: List<Archivo>) {
        try {
            val tmp = File(c.filesDir, "$ARCHIVO.tmp")
            tmp.bufferedWriter().use { w ->
                w.write(hecho.toString())
                w.write("\n")
                for (a in lista) {
                    w.write(a.tam.toString()); w.write("\t")
                    w.write(a.fecha.toString()); w.write("\t")
                    w.write(a.ruta); w.write("\n")
                }
            }
            tmp.renameTo(File(c.filesDir, ARCHIVO))
        } catch (_: Exception) {
        }
    }

    private fun leerDisco(c: Context): Boolean {
        val f = File(c.filesDir, ARCHIVO)
        if (!f.exists()) return false
        return try {
            val lista = ArrayList<Archivo>(40_000)
            var cuando = 0L
            f.bufferedReader().useLines { lineas ->
                var primera = true
                for (l in lineas) {
                    if (primera) {
                        cuando = l.toLongOrNull() ?: 0L
                        primera = false
                        continue
                    }
                    val a = l.split('\t', limit = 3)
                    if (a.size < 3) continue
                    lista += Archivo(a[2], a[0].toLongOrNull() ?: 0L, a[1].toLongOrNull() ?: 0L)
                }
            }
            if (lista.isEmpty() || archivos.isNotEmpty()) return false
            archivos = lista
            hecho = cuando
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Quita del índice un archivo borrado desde el Buscador. */
    fun olvidar(ruta: String) {
        archivos = archivos.filter { it.ruta != ruta }
    }

    // ---------------------------------------------------------------- filtros

    /** Lo que se busca: palabras del nombre y filtros sacados del propio texto («pdf ayer > 10 mb»). */
    class Filtro(
        val palabras: List<String>,
        val exts: Set<String>?,
        val desde: Long?,
        val hasta: Long?,
        val min: Long?,
        val max: Long?,
        val carpeta: String?,
        val etiquetas: List<String>,
        /** true: [carpeta] es una carpeta concreta desde la raíz («carpeta:», con «_» por espacios). */
        val carpetaExacta: Boolean = false,
    ) {
        val conFiltros get() = exts != null || desde != null || hasta != null || min != null || max != null || carpeta != null
    }

    private val TIPOS: List<Triple<Set<String>, String, Set<String>>> = listOf(
        Triple(setOf("pdf", "pdfs"), "PDF", setOf("pdf")),
        Triple(setOf("foto", "fotos", "imagen", "imagenes"), "Fotos", setOf("jpg", "jpeg", "png", "heic", "heif", "webp", "gif", "bmp", "dng")),
        Triple(setOf("video", "videos"), "Vídeos", setOf("mp4", "mkv", "mov", "3gp", "webm", "avi")),
        Triple(setOf("musica", "audio", "audios", "cancion", "canciones"), "Audio", setOf("mp3", "m4a", "flac", "ogg", "wav", "opus", "aac", "amr")),
        Triple(
            setOf("documento", "documentos", "docs"), "Documentos",
            setOf("pdf", "doc", "docx", "odt", "rtf", "txt", "md", "xls", "xlsx", "ods", "csv", "ppt", "pptx", "odp", "epub"),
        ),
        Triple(setOf("apk", "apks", "instalables"), "APK", setOf("apk", "apks", "xapk", "apkm")),
        Triple(setOf("zip", "comprimido", "comprimidos"), "Comprimidos", setOf("zip", "rar", "7z", "tar", "gz", "tgz")),
    )

    private val CARPETAS = mapOf(
        "descargas" to ("download/" to "Descargas"),
        "capturas" to ("screenshots/" to "Capturas"),
        "camara" to ("dcim/camera/" to "Cámara"),
        "whatsapp" to ("whatsapp" to "WhatsApp"),
        "telegram" to ("telegram" to "Telegram"),
    )

    private val MESES = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    private val RE_TAM = Regex("(>|<|mas de|menos de)\\s*(\\d+(?:[.,]\\d+)?)\\s*(kb|mb|gb|k|m|g)?\\b")

    /** [q] ya normalizado (sin tildes, en minúsculas). */
    fun filtro(q: String): Filtro {
        var t = " $q "
        val etiquetas = ArrayList<String>()
        var exts: MutableSet<String>? = null
        var desde: Long? = null
        var hasta: Long? = null
        var min: Long? = null
        var max: Long? = null
        var carpeta: String? = null
        var exacta = false

        RE_TAM.findAll(t).toList().forEach { m ->
            val n = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val mult = when (m.groupValues[3].firstOrNull()) {
                'k' -> 1L shl 10
                'g' -> 1L shl 30
                else -> 1L shl 20
            }
            val bytes = (n * mult).toLong()
            if (m.groupValues[1] == ">" || m.groupValues[1] == "mas de") {
                min = bytes
                etiquetas += "más de " + tamano(bytes)
            } else {
                max = bytes
                etiquetas += "menos de " + tamano(bytes)
            }
            t = t.replace(m.value, " ")
        }

        val hoy = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        fun quitar(frase: String): Boolean {
            if (!t.contains(" $frase ")) return false
            t = t.replace(" $frase ", " ")
            return true
        }
        fun rango(d: Calendar, h: Calendar?, etiqueta: String) {
            desde = d.timeInMillis
            hasta = h?.timeInMillis
            etiquetas += etiqueta
        }
        val c = { hoy.clone() as Calendar }
        when {
            quitar("hoy") -> rango(c(), null, "hoy")
            quitar("ayer") -> rango(c().apply { add(Calendar.DAY_OF_MONTH, -1) }, c(), "ayer")
            quitar("esta semana") -> rango(c().apply { set(Calendar.DAY_OF_WEEK, firstDayOfWeek) }, null, "esta semana")
            quitar("la semana pasada") || quitar("semana pasada") -> {
                val ini = c().apply { set(Calendar.DAY_OF_WEEK, firstDayOfWeek) }
                rango((ini.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -7) }, ini, "la semana pasada")
            }
            quitar("este mes") -> rango(c().apply { set(Calendar.DAY_OF_MONTH, 1) }, null, "este mes")
            quitar("el mes pasado") || quitar("mes pasado") -> {
                val ini = c().apply { set(Calendar.DAY_OF_MONTH, 1) }
                rango((ini.clone() as Calendar).apply { add(Calendar.MONTH, -1) }, ini, "el mes pasado")
            }
            quitar("este ano") -> rango(c().apply { set(Calendar.DAY_OF_YEAR, 1) }, null, "este año")
        }
        if (desde == null) {
            for ((i, mes) in MESES.withIndex()) {
                val m = Regex(" (?:de |en )?$mes(?: (?:de |del )?((?:19|20)\\d\\d))? ").find(t) ?: continue
                val anoActual = hoy.get(Calendar.YEAR)
                val ano = m.groupValues[1].toIntOrNull()
                    ?: if (i <= hoy.get(Calendar.MONTH)) anoActual else anoActual - 1
                val ini = c().apply { set(Calendar.YEAR, ano); set(Calendar.MONTH, i); set(Calendar.DAY_OF_MONTH, 1) }
                rango(ini, (ini.clone() as Calendar).apply { add(Calendar.MONTH, 1) }, "$mes $ano")
                t = t.replace(m.value, " ")
                break
            }
        }
        if (desde == null) {
            Regex(" (?:ano|del|en el) ((?:19|20)\\d\\d) ").find(t)?.let { m ->
                val ano = m.groupValues[1].toInt()
                val ini = c().apply { set(Calendar.YEAR, ano); set(Calendar.DAY_OF_YEAR, 1) }
                rango(ini, (ini.clone() as Calendar).apply { add(Calendar.YEAR, 1) }, "año $ano")
                t = t.replace(m.value, " ")
            }
        }
        if (quitar("grandes") || quitar("grande")) {
            if (min == null) {
                min = 100L shl 20
                etiquetas += "más de 100 MB"
            }
        }

        val palabras = ArrayList<String>()
        for (p in t.split(' ').filter { it.isNotBlank() }) {
            val tipo = TIPOS.firstOrNull { p in it.first }
            val dir = CARPETAS[p]
            when {
                tipo != null -> {
                    exts = (exts ?: mutableSetOf()).apply { addAll(tipo.third) }
                    etiquetas += tipo.second
                }
                p.length in 2..5 && p.startsWith(".") -> {
                    exts = (exts ?: mutableSetOf()).apply { add(p.substring(1)) }
                    etiquetas += p
                }
                dir != null && carpeta == null -> {
                    carpeta = dir.first
                    etiquetas += "en " + dir.second
                }
                p.startsWith("carpeta:") -> {
                    carpeta = p.removePrefix("carpeta:").trimEnd('/') + "/"
                    exacta = true
                    etiquetas += "en " + p.removePrefix("carpeta:").replace('_', ' ')
                }
                else -> palabras += p
            }
        }
        return Filtro(palabras, exts, desde, hasta, min, max, carpeta, etiquetas, exacta)
    }

    /**
     * Busca en el índice. Con palabras, primero lo que mejor coincide; sin palabras, lo más nuevo (o lo más
     * grande si se filtra por tamaño). Devuelve los [max] primeros y cuántos hay en total.
     */
    fun buscar(f: Filtro, max: Int): Pair<List<Archivo>, Int> {
        if (!f.conFiltros && f.palabras.joinToString("").length < 2) return emptyList<Archivo>() to 0
        val q = f.palabras.joinToString(" ")
        val encontrados = ArrayList<Pair<Archivo, Int>>()
        for (a in archivos) {
            if (f.exts != null && a.ext !in f.exts) continue
            if (f.desde != null && a.fecha < f.desde) continue
            if (f.hasta != null && a.fecha >= f.hasta) continue
            if (f.min != null && a.tam < f.min) continue
            if (f.max != null && a.tam > f.max) continue
            if (f.carpeta != null) {
                if (f.carpetaExacta) {
                    if (!a.relMin.startsWith(f.carpeta) && !a.relMin.replace(' ', '_').startsWith(f.carpeta)) continue
                } else if (!a.relMin.contains(f.carpeta)) continue
            }
            val p = if (q.isEmpty()) 1 else puntuar(a.norm, q)
            if (p == 0) continue
            encontrados += a to p
        }
        val orden: Comparator<Pair<Archivo, Int>> = when {
            q.isNotEmpty() -> compareByDescending<Pair<Archivo, Int>> { it.second }.thenByDescending { it.first.fecha }
            f.min != null || f.carpetaExacta -> compareByDescending<Pair<Archivo, Int>> { it.first.tam }
            else -> compareByDescending<Pair<Archivo, Int>> { it.first.fecha }
        }
        return encontrados.sortedWith(orden).take(max).map { it.first } to encontrados.size
    }

    /** Los archivos más grandes. */
    fun masGrandes(n: Int): List<Archivo> = archivos.sortedByDescending { it.tam }.take(n)

    /**
     * Las carpetas que más ocupan: la primera carpeta del almacenamiento y, dentro de `Android/data`,
     * `Android/media` y `Android/obb`, la de cada app. Devuelve (ruta relativa, bytes).
     */
    fun carpetasGrandes(n: Int): List<Pair<String, Long>> {
        val suma = HashMap<String, Long>()
        for (a in archivos) {
            val partes = a.rel.split('/')
            if (partes.size < 2) continue
            val clave = if (partes[0] == "Android" && partes.size >= 4) partes.take(3).joinToString("/") else partes[0]
            suma[clave] = (suma[clave] ?: 0L) + a.tam
        }
        return suma.entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }
    }

    fun tamano(b: Long): String = when {
        b >= 1L shl 30 -> String.format(Locale("es", "ES"), "%.1f GB", b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> String.format(Locale("es", "ES"), "%.0f MB", b / (1L shl 20).toDouble())
        b >= 1L shl 10 -> "${b / 1024} KB"
        else -> "$b B"
    }
}
