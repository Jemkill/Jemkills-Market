package com.atajosbotones.app.iconos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.Motor
import com.atajosbotones.app.ui.EjecutarActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Forma en que se recorta la imagen del icono. */
enum class Forma(val titulo: String) {
    REDONDEADO("Redondeado"),
    CIRCULO("Círculo"),
    CUADRADO("Cuadrado"),
    ORIGINAL("Sin recortar"),
}

/** Qué abre el icono. */
enum class Destino { NADA, APP, ATAJO }

/**
 * Un icono personalizado: una imagen elegida por el usuario que abre una app o un atajo de Catapult.
 * Se coloca en la pantalla de inicio como widget 1×1 (WidgetIcono) o como acceso directo fijado.
 * La imagen de origen se guarda aparte para poder volver a encuadrarla.
 */
data class Icono(
    val id: String,
    val nombre: String = "",
    val mostrarNombre: Boolean = true,
    val destino: Destino = Destino.NADA,
    /** Nombre de la app o del atajo, para enseñarlo en la lista. */
    val destinoNombre: String = "",
    val paquete: String = "",
    val clase: String = "",
    val atajoId: Long = 0,
    val forma: Forma = Forma.REDONDEADO,
    val zoom: Float = 1f,
    /** Desplazamiento del encuadre, en fracciones del lado del icono. */
    val desplX: Float = 0f,
    val desplY: Float = 0f,
    val imagenPropia: Boolean = false,
) {
    val etiqueta: String get() = nombre.ifBlank { destinoNombre.ifBlank { "Icono" } }
}

object Iconos {
    /** Lado en píxeles del icono final (de sobra para una celda 1×1 en pantallas de alta densidad). */
    const val TAM = 320

    /** Lado máximo con que se guarda la imagen de origen. */
    private const val TAM_ORIGEN = 1280

    const val EXTRA_ICONO = "icono_id"

    private const val LISTA = "lista"
    private const val PENDIENTE = "pendiente"
    private const val PENDIENTE_T = "pendiente_t"

    private fun sp(c: Context) = c.getSharedPreferences("iconos", Context.MODE_PRIVATE)

    // ------------------------------------------------------------------ guardar y leer

    fun lista(c: Context): List<Icono> {
        val texto = sp(c).getString(LISTA, null) ?: return emptyList()
        return try {
            val a = JSONArray(texto)
            (0 until a.length()).map { desdeJson(a.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun obtener(c: Context, id: String): Icono? = lista(c).firstOrNull { it.id == id }

    @Synchronized
    fun guardar(c: Context, i: Icono) {
        val actual = lista(c)
        val nueva = if (actual.any { it.id == i.id }) actual.map { if (it.id == i.id) i else it } else actual + i
        escribir(c, nueva)
    }

    @Synchronized
    fun borrar(c: Context, i: Icono) {
        escribir(c, lista(c).filter { it.id != i.id })
        val e = sp(c).edit()
        sp(c).all.forEach { (k, v) -> if (k.startsWith("w_") && v == i.id) e.remove(k) }
        e.apply()
        archivoFinal(c, i.id).delete()
        archivoOrigen(c, i.id).delete()
        try {
            c.getSystemService(ShortcutManager::class.java)
                ?.disableShortcuts(listOf(i.id), "Este icono se ha borrado en Catapult")
        } catch (_: Exception) {
        }
    }

    private fun escribir(c: Context, l: List<Icono>) {
        val a = JSONArray()
        l.forEach { a.put(aJson(it)) }
        sp(c).edit().putString(LISTA, a.toString()).apply()
    }

    private fun aJson(i: Icono) = JSONObject()
        .put("id", i.id).put("nombre", i.nombre).put("mostrarNombre", i.mostrarNombre)
        .put("destino", i.destino.name).put("destinoNombre", i.destinoNombre)
        .put("paquete", i.paquete).put("clase", i.clase).put("atajoId", i.atajoId)
        .put("forma", i.forma.name).put("zoom", i.zoom.toDouble())
        .put("desplX", i.desplX.toDouble()).put("desplY", i.desplY.toDouble())
        .put("imagenPropia", i.imagenPropia)

    private fun desdeJson(o: JSONObject) = Icono(
        id = o.getString("id"),
        nombre = o.optString("nombre"),
        mostrarNombre = o.optBoolean("mostrarNombre", true),
        destino = runCatching { Destino.valueOf(o.optString("destino")) }.getOrDefault(Destino.NADA),
        destinoNombre = o.optString("destinoNombre"),
        paquete = o.optString("paquete"),
        clase = o.optString("clase"),
        atajoId = o.optLong("atajoId"),
        forma = runCatching { Forma.valueOf(o.optString("forma")) }.getOrDefault(Forma.REDONDEADO),
        zoom = o.optDouble("zoom", 1.0).toFloat(),
        desplX = o.optDouble("desplX", 0.0).toFloat(),
        desplY = o.optDouble("desplY", 0.0).toFloat(),
        imagenPropia = o.optBoolean("imagenPropia"),
    )

    // ------------------------------------------------------------------ widgets

    fun porWidget(c: Context, widgetId: Int): Icono? =
        sp(c).getString("w_$widgetId", null)?.let { obtener(c, it) }

    /** Widgets colocados que muestran este icono. */
    fun widgetsDe(c: Context, id: String): List<Int> {
        val vivos = try {
            AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, WidgetIcono::class.java)).toSet()
        } catch (_: Exception) {
            emptySet()
        }
        return sp(c).all.mapNotNull { (k, v) ->
            if (k.startsWith("w_") && v == id) k.removePrefix("w_").toIntOrNull()?.takeIf { it in vivos } else null
        }
    }

    fun asignarWidget(c: Context, iconoId: String, widgetId: Int) {
        sp(c).edit().putString("w_$widgetId", iconoId).remove(PENDIENTE).remove(PENDIENTE_T).apply()
        WidgetIcono.actualizar(c, AppWidgetManager.getInstance(c), widgetId)
    }

    fun desvincularWidget(c: Context, widgetId: Int) {
        sp(c).edit().remove("w_$widgetId").apply()
    }

    /** Icono que se acaba de pedir fijar como widget (por si el launcher abre la configuración). */
    fun pendienteReciente(c: Context): String? {
        val s = sp(c)
        val t = s.getLong(PENDIENTE_T, 0)
        return if (System.currentTimeMillis() - t < 120_000) s.getString(PENDIENTE, null) else null
    }

    /** Pide al launcher que coloque un widget con este icono. Devuelve false si no lo admite. */
    fun fijarWidget(c: Context, i: Icono): Boolean {
        val gestor = AppWidgetManager.getInstance(c)
        if (!gestor.isRequestPinAppWidgetSupported) return false
        sp(c).edit().putString(PENDIENTE, i.id).putLong(PENDIENTE_T, System.currentTimeMillis()).apply()
        val aviso = PendingIntent.getBroadcast(
            c,
            i.id.hashCode(),
            Intent(c, ReceptorIconoFijado::class.java).putExtra(EXTRA_ICONO, i.id),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return try {
            gestor.requestPinAppWidget(ComponentName(c, WidgetIcono::class.java), null, aviso)
        } catch (_: Exception) {
            false
        }
    }

    // ------------------------------------------------------------------ accesos directos

    fun accesoFijado(c: Context, id: String): Boolean = try {
        c.getSystemService(ShortcutManager::class.java)?.pinnedShortcuts?.any { it.id == id && it.isEnabled } == true
    } catch (_: Exception) {
        false
    }

    private fun infoAcceso(c: Context, i: Icono, imagen: Bitmap): ShortcutInfo =
        ShortcutInfo.Builder(c, i.id)
            .setShortLabel(i.etiqueta)
            .setLongLabel(i.etiqueta)
            .setIcon(Icon.createWithBitmap(imagen))
            .setIntent(intent(c, i))
            .build()

    /** Pide al launcher que coloque un acceso directo con este icono. */
    fun fijarAcceso(c: Context, i: Icono, imagen: Bitmap): Boolean = try {
        c.getSystemService(ShortcutManager::class.java)?.requestPinShortcut(infoAcceso(c, i, imagen), null) == true
    } catch (_: Exception) {
        false
    }

    /** Si el icono ya está fijado como acceso directo, le pone la imagen y el nombre nuevos. */
    fun actualizarAcceso(c: Context, i: Icono, imagen: Bitmap) {
        if (!accesoFijado(c, i.id)) return
        try {
            c.getSystemService(ShortcutManager::class.java)?.updateShortcuts(listOf(infoAcceso(c, i, imagen)))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ qué abre

    fun intent(c: Context, i: Icono): Intent = when (i.destino) {
        Destino.APP -> Motor.intentApp(ComponentName(i.paquete, i.clase))
        Destino.ATAJO -> EjecutarActivity.intent(c, i.atajoId)
            .setAction(Intent.ACTION_VIEW)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Sin destino todavía: abre el editor para elegirlo.
        Destino.NADA -> Intent(c, EditorIconoActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_ICONO, i.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    // ------------------------------------------------------------------ imágenes

    private fun carpeta(c: Context) = File(c.filesDir, "iconos").apply { mkdirs() }
    private fun archivoFinal(c: Context, id: String) = File(carpeta(c), "$id.png")
    private fun archivoOrigen(c: Context, id: String) = File(carpeta(c), "${id}_origen.png")

    fun imagenFinal(c: Context, id: String): Bitmap? = leer(archivoFinal(c, id))
    fun imagenOrigen(c: Context, id: String): Bitmap? = leer(archivoOrigen(c, id))

    private fun leer(f: File): Bitmap? = if (f.exists()) BitmapFactory.decodeFile(f.path) else null

    private fun escribirPng(f: File, b: Bitmap) {
        val tmp = File(f.path + ".tmp")
        tmp.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tmp.renameTo(f)
    }

    /** Guarda la imagen final y, si es propia, también la de origen para poder reencuadrarla. */
    fun guardarImagenes(c: Context, i: Icono, origen: Bitmap?, acabada: Bitmap) {
        escribirPng(archivoFinal(c, i.id), acabada)
        if (i.imagenPropia && origen != null) escribirPng(archivoOrigen(c, i.id), origen)
        else archivoOrigen(c, i.id).delete()
    }

    /** Lee una imagen de la galería, reducida si es muy grande. */
    fun leerImagen(c: Context, uri: Uri): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val m = max(w, h)
            if (m > TAM_ORIGEN) d.setTargetSize(w * TAM_ORIGEN / m, h * TAM_ORIGEN / m)
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: Exception) {
        null
    }

    /** Imagen que se usa si el usuario no elige ninguna: el icono de la app o la catapulta. */
    fun imagenPorDefecto(c: Context, i: Icono): Bitmap {
        if (i.destino == Destino.APP) {
            try {
                return c.packageManager.getActivityIcon(ComponentName(i.paquete, i.clase)).toBitmap(512, 512)
            } catch (_: Exception) {
            }
        }
        val b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawColor(0xFFF57C00.toInt())
        ContextCompat.getDrawable(c, R.drawable.ic_catapulta)?.mutate()?.let {
            it.setTint(Color.WHITE)
            it.setBounds(112, 112, 400, 400)
            it.draw(cv)
        }
        return b
    }

    /** Dónde se pinta la imagen dentro de un icono de lado [lado]. */
    fun encuadre(ancho: Int, alto: Int, lado: Float, forma: Forma, zoom: Float, dx: Float, dy: Float): RectF {
        val base = if (forma == Forma.ORIGINAL) lado / max(ancho, alto) else lado / min(ancho, alto)
        val s = base * zoom
        val w = ancho * s
        val h = alto * s
        val izq = (lado - w) / 2 + dx * lado
        val arr = (lado - h) / 2 + dy * lado
        return RectF(izq, arr, izq + w, arr + h)
    }

    /** Monta el icono final: la imagen encuadrada y recortada con la forma elegida. */
    fun componer(origen: Bitmap, forma: Forma, zoom: Float, dx: Float, dy: Float, lado: Int = TAM): Bitmap {
        val out = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val l = lado.toFloat()
        val recortar = forma == Forma.CIRCULO || forma == Forma.REDONDEADO
        if (recortar) {
            when (forma) {
                Forma.CIRCULO -> cv.drawCircle(l / 2, l / 2, l / 2, p)
                else -> cv.drawRoundRect(RectF(0f, 0f, l, l), l * 0.22f, l * 0.22f, p)
            }
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        cv.drawBitmap(origen, null, encuadre(origen.width, origen.height, l, forma, zoom, dx, dy), p)
        return out
    }
}
