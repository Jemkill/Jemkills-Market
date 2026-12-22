package com.atajosbotones.app.lanzadera

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Paquete de iconos de los que funcionan con Nova, Lawnchair, ADW… (los de Play Store): se lee su
 * «appfilter.xml» (qué dibujo va con cada app) una sola vez y solo se cargan los dibujos de las apps
 * instaladas. Para las apps que el paquete no trae se usan su fondo, máscara y brillo, si los tiene.
 *
 * También vale un paquete en un archivo .zip (appfilter.xml y los dibujos en PNG) sin instalar ninguna app:
 * se guarda en `files/paquetes-iconos/` y su nombre es «archivo:carpeta».
 */
class PaqueteIconos private constructor(
    val paquete: String,
    private val res: Resources?,
    private val carpeta: File? = null,
) {

    /** «paquete/clase» → nombre del dibujo. */
    private val mapa = HashMap<String, String>()
    private val porPaquete = HashMap<String, String>()
    private val fondos = mutableListOf<String>()
    private var mascara: String? = null
    private var encima: String? = null
    private var escala = 1f

    fun dibujo(nombre: String): Drawable? = if (carpeta != null) deCarpeta(nombre) else deApp(nombre)

    private fun deCarpeta(nombre: String): Drawable? {
        if (!NOMBRE.matches(nombre)) return null
        val b = BitmapFactory.decodeFile(File(carpeta, "$nombre.png").path) ?: return null
        return BitmapDrawable(Resources.getSystem(), b).apply { isFilterBitmap = true }
    }

    private fun deApp(nombre: String): Drawable? = try {
        val res = res!!
        val id = res.getIdentifier(nombre, "drawable", paquete)
        if (id == 0) null else res.getDrawable(id, null)
    } catch (_: Exception) {
        null
    }

    /** El dibujo del paquete para esta app, o null si no lo trae. */
    fun para(cn: ComponentName): Drawable? {
        val nombre = mapa[cn.packageName + "/" + cn.className] ?: porPaquete[cn.packageName] ?: return null
        return dibujo(nombre)
    }

    val sabeAdaptar get() = fondos.isNotEmpty() || mascara != null || encima != null

    /** Adapta un icono que el paquete no trae: lo encoge, lo recorta con la máscara y le pone fondo y brillo. */
    fun adaptar(original: Bitmap, clave: String): Bitmap {
        val s = original.width
        val salida = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(salida)
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val m = s * (1 - escala) / 2
        lienzo.drawBitmap(original, null, android.graphics.RectF(m, m, s - m, s - m), pincel)
        mascara?.let { dibujo(it) }?.let {
            pincel.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            lienzo.drawBitmap(aBitmap(it, s), 0f, 0f, pincel)
        }
        if (fondos.isNotEmpty()) {
            dibujo(fondos[Math.floorMod(clave.hashCode(), fondos.size)])?.let {
                pincel.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OVER)
                lienzo.drawBitmap(aBitmap(it, s), 0f, 0f, pincel)
            }
        }
        encima?.let { dibujo(it) }?.let {
            pincel.xfermode = null
            lienzo.drawBitmap(aBitmap(it, s), 0f, 0f, pincel)
        }
        return salida
    }

    /** Todos los dibujos del paquete (para elegir uno a mano), sin repetir. */
    fun nombres(): List<String> {
        val lista = LinkedHashSet<String>()
        if (res != null) try {
            val id = res.getIdentifier("drawable", "xml", paquete)
            if (id != 0) {
                val p = res.getXml(id)
                while (p.next() != XmlPullParser.END_DOCUMENT) {
                    if (p.eventType == XmlPullParser.START_TAG && p.name == "item") {
                        p.getAttributeValue(null, "drawable")?.let { lista.add(it) }
                    }
                }
            }
        } catch (_: Exception) {
        }
        if (lista.isEmpty()) lista.addAll(mapa.values.sorted())
        return lista.toList()
    }

    private fun leer(p: XmlPullParser) {
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType != XmlPullParser.START_TAG) continue
            when (p.name) {
                "item" -> {
                    val comp = p.getAttributeValue(null, "component") ?: continue
                    val dib = p.getAttributeValue(null, "drawable") ?: continue
                    val limpio = comp.removePrefix("ComponentInfo{").removeSuffix("}")
                    val i = limpio.indexOf('/')
                    if (i <= 0) continue
                    val pkg = limpio.substring(0, i)
                    var cls = limpio.substring(i + 1)
                    if (cls.startsWith(".")) cls = pkg + cls
                    mapa["$pkg/$cls"] = dib
                    porPaquete.putIfAbsent(pkg, dib)
                }
                "iconback" -> for (k in 0 until p.attributeCount) p.getAttributeValue(k)?.let { fondos.add(it) }
                "iconmask" -> mascara = p.getAttributeValue(null, "img1")
                "iconupon" -> encima = p.getAttributeValue(null, "img1")
                "scale" -> escala = p.getAttributeValue(null, "factor")?.toFloatOrNull() ?: 1f
            }
        }
    }

    companion object {
        /** Delante del nombre de los paquetes que vienen de un archivo. */
        const val ARCHIVO = "archivo:"
        private val NOMBRE = Regex("[a-z0-9_]+")

        private fun raiz(c: Context) = File(c.filesDir, "paquetes-iconos")

        /**
         * Guarda un paquete de iconos en .zip y devuelve su nombre interno («archivo:…»). El título sale de
         * `nombre.txt`. Solo se sacan el appfilter y los PNG de la raíz, nunca rutas. Fuera del hilo principal.
         */
        fun importar(c: Context, entrada: InputStream): String {
            val tmp = File(raiz(c), "tmp-" + System.nanoTime()).apply { mkdirs() }
            try {
                var total = 0L
                ZipInputStream(entrada.buffered()).use { zip ->
                    while (true) {
                        val e = zip.nextEntry ?: break
                        val n = e.name
                        val vale = n == "appfilter.xml" || n == "nombre.txt" ||
                            (n.endsWith(".png") && NOMBRE.matches(n.removeSuffix(".png")))
                        if (!vale) continue
                        File(tmp, n).outputStream().use { sal ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val k = zip.read(buf)
                                if (k < 0) break
                                total += k
                                require(total < 100L * 1024 * 1024) { "El archivo es demasiado grande" }
                                sal.write(buf, 0, k)
                            }
                        }
                    }
                }
                require(File(tmp, "appfilter.xml").exists()) { "No es un paquete de iconos (falta appfilter.xml)" }
                val titulo = titulo(tmp)
                val clave = com.atajosbotones.app.buscador.normalizar(titulo).replace(Regex("[^a-z0-9]+"), "-").trim('-')
                    .ifEmpty { "paquete" }
                val destino = File(raiz(c), clave)
                destino.deleteRecursively()
                check(tmp.renameTo(destino)) { "No se ha podido guardar" }
                return ARCHIVO + clave
            } finally {
                tmp.deleteRecursively()
            }
        }

        private fun titulo(f: File) =
            (try { File(f, "nombre.txt").readText().trim().take(40) } catch (_: Exception) { "" }).ifEmpty { "Paquete importado" }

        private fun importados(c: Context): List<Pair<String, String>> =
            raiz(c).listFiles()?.filter { File(it, "appfilter.xml").exists() && !it.name.startsWith("tmp-") }
                ?.map { ARCHIVO + it.name to titulo(it) } ?: emptyList()

        /** Acciones con las que se anuncian los paquetes de iconos. */
        private val ACCIONES = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme",
            "org.adw.launcher.icons.ACTION_PICK_ICON",
            "com.teslacoilsw.launcher.THEME",
            "app.lawnchair.icons.THEMED_ICON",
        )

        @Volatile
        private var actual: PaqueteIconos? = null

        /** Paquetes de iconos instalados: paquete → nombre. */
        fun instalados(c: Context): List<Pair<String, String>> {
            val pm = c.packageManager
            val vistos = LinkedHashMap<String, String>()
            for (a in ACCIONES) {
                try {
                    for (r in pm.queryIntentActivities(Intent(a), PackageManager.GET_META_DATA)) {
                        val p = r.activityInfo.packageName
                        if (p !in vistos) vistos[p] = r.activityInfo.applicationInfo.loadLabel(pm).toString()
                    }
                } catch (_: Exception) {
                }
            }
            return importados(c).sortedBy { it.second.lowercase() } + vistos.toList().sortedBy { it.second.lowercase() }
        }

        /** El paquete elegido en los ajustes (cargado una vez y guardado). */
        fun elegido(c: Context): PaqueteIconos? {
            val p = Ajustes.s(c, Ajustes.PAQUETE_ICONOS)
            if (p.isEmpty()) return null
            actual?.let { if (it.paquete == p) return it }
            return cargar(c, p).also { actual = it }
        }

        private val otros = HashMap<String, PaqueteIconos>()

        /** Para elegir un icono suelto de otro paquete (se queda en memoria mientras se usa). */
        fun de(c: Context, p: String): PaqueteIconos? {
            if (actual?.paquete == p) return actual
            return synchronized(otros) { otros[p] ?: cargar(c, p)?.also { otros[p] = it } }
        }

        /** Libera los paquetes que se cargaron solo para elegir iconos. */
        fun soltarOtros() = synchronized(otros) { otros.clear() }

        fun olvidar() {
            actual = null
            soltarOtros()
        }

        private fun cargar(c: Context, p: String): PaqueteIconos? =
            if (p.startsWith(ARCHIVO)) cargarArchivo(c, p) else cargarApp(c, p)

        private fun cargarArchivo(c: Context, p: String): PaqueteIconos? = try {
            val carpeta = File(raiz(c), File(p.removePrefix(ARCHIVO)).name)
            val pi = PaqueteIconos(p, null, carpeta)
            File(carpeta, "appfilter.xml").inputStream().use { flujo ->
                val parser = Xml.newPullParser()
                parser.setInput(flujo, "UTF-8")
                pi.leer(parser)
            }
            pi
        } catch (_: Exception) {
            null
        }

        private fun cargarApp(c: Context, p: String): PaqueteIconos? = try {
            val res = c.packageManager.getResourcesForApplication(p)
            val pi = PaqueteIconos(p, res)
            val id = res.getIdentifier("appfilter", "xml", p)
            if (id != 0) {
                pi.leer(res.getXml(id))
            } else {
                // Algunos paquetes lo llevan en «assets».
                c.createPackageContext(p, 0).assets.open("appfilter.xml").use { flujo ->
                    val parser = Xml.newPullParser()
                    parser.setInput(flujo, "UTF-8")
                    pi.leer(parser)
                }
            }
            pi
        } catch (_: Exception) {
            null
        }

        fun aBitmap(d: Drawable, s: Int): Bitmap {
            val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, s, s)
            d.draw(Canvas(b))
            return b
        }
    }
}
