package com.atajosbotones.app.lanzadera

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.atajosbotones.app.buscador.Catalogo
import java.util.concurrent.Executors

/**
 * Iconos ya dibujados (redondos, como en un Pixel), cada uno una sola vez y a un solo tamaño. Se comparten
 * con el Buscador (Catalogo.iconos) para no tener cada icono dos veces en memoria.
 */
object Iconos {
    private val cache = HashMap<String, Bitmap>()
    private val principal = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor { r ->
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }.apply { name = "iconos" }
    }

    /** Lado del icono en píxeles (se fija al arrancar). */
    var lado = 144
        private set

    private lateinit var app: Context
    private var colores: Colores? = null

    fun iniciar(c: Context) {
        app = c.applicationContext
        lado = ladoPara(c)
    }

    /** Se dibujan al tamaño más grande que se vaya a ver (así no se ven borrosos al agrandarlos). */
    private fun ladoPara(c: Context): Int {
        val pct = maxOf(Ajustes.i(c, Ajustes.ICONO_INICIO), Ajustes.i(c, Ajustes.ICONO_CAJON))
        return c.dp(52 * pct / 100)
    }

    /** Tras cambiar el tamaño de los iconos: si hace falta dibujarlos más grandes, se redibujan. */
    fun revisarTamano(c: Context) {
        val nuevo = ladoPara(c)
        if (nuevo != lado) {
            lado = nuevo
            olvidarTodo()
        }
    }

    fun guardado(clave: String): Bitmap? = synchronized(cache) { cache[clave] }

    /** Devuelve el icono si ya está; si no, lo prepara en segundo plano y llama a [listo] en el hilo principal. */
    fun pedir(e: Elemento, listo: (Bitmap) -> Unit): Bitmap? {
        guardado(e.clave)?.let { return it }
        hilo.execute {
            val b = guardado(e.clave) ?: dibujar(e)?.also { guardar(e, it) }
            if (b != null) principal.post { listo(b) }
        }
        return null
    }

    fun precargar(c: Context, apps: List<ComponentName>) {
        hilo.execute {
            for (cn in apps) {
                val e = Elemento.App(cn)
                if (guardado(e.clave) == null) dibujar(e)?.let { guardar(e, it) }
            }
            // Ahora que los iconos están, el Buscador carga su lista sin volver a leerlos.
            principal.post { Catalogo.cargar(c) }
            Apps.avisar()
        }
    }

    private fun guardar(e: Elemento, b: Bitmap) {
        synchronized(cache) { cache[e.clave] = b }
        if (e is Elemento.App) Catalogo.iconos[e.claveBuscador] = BitmapDrawable(app.resources, b)
    }

    /** Tras cambiar el paquete de iconos, los temáticos o el modo oscuro: se vuelven a dibujar todos. */
    fun olvidarTodo() {
        hilo.execute {
            synchronized(cache) { cache.clear() }
            Catalogo.olvidarIconos()
            colores = null
            PaqueteIconos.olvidar()
            Apps.avisar()
            precargar(app, Apps.lista.map { it.cn })
        }
    }

    fun olvidar(clave: String) {
        synchronized(cache) { cache.remove(clave) }
        if (clave.startsWith("a:")) Catalogo.iconos.remove("app:" + clave.substring(2))
    }

    fun olvidarPaquete(p: String) {
        synchronized(cache) { cache.keys.removeAll { it.startsWith("a:$p/") || it.startsWith("s:$p/") } }
        Catalogo.iconos.keys.removeAll { it.startsWith("app:$p/") }
    }

    fun olvidarAtajos(p: String) {
        synchronized(cache) { cache.keys.removeAll { it.startsWith("s:$p/") } }
    }

    // ------------------------------------------------------------------ dibujo

    private fun dibujar(e: Elemento): Bitmap? = try {
        when (e) {
            is Elemento.App -> dibujarApp(e)
            is Elemento.Atajo -> Apps.atajoFijado(app, e)?.let { si ->
                Apps.la(app).getShortcutIconDrawable(si, app.resources.displayMetrics.densityDpi)?.let { d ->
                    // Los accesos con imagen propia (Iconos de Catapult) se respetan tal cual.
                    if (d is AdaptiveIconDrawable) redondo(d, false) else PaqueteIconos.aBitmap(d, lado)
                }
            }
            // Las carpetas y los widgets se pintan con su propia vista.
            is Elemento.Carpeta, is Elemento.Widget, is Elemento.Pila -> null
        }
    } catch (_: Throwable) {
        null
    }

    private fun dibujarApp(e: Elemento.App): Bitmap? {
        // 1. Icono elegido a mano para esta app.
        val propio = Ajustes.s(app, Ajustes.ICONO + e.clave)
        if (propio.startsWith(IconoGaleria.PREFIJO)) {
            IconoGaleria.leer(app, propio, lado)?.let { return it }
        } else if (propio.isNotEmpty()) {
            val i = propio.indexOf('|')
            if (i > 0) {
                PaqueteIconos.de(app, propio.substring(0, i))?.dibujo(propio.substring(i + 1))?.let {
                    return PaqueteIconos.aBitmap(it, lado)
                }
            }
        }
        val original = Apps.info(e.cn)?.getIcon(app.resources.displayMetrics.densityDpi)
            ?: try {
                app.packageManager.getActivityIcon(e.cn)
            } catch (_: Exception) {
                null
            }
            ?: return null

        // Catapult: si el paquete de iconos lo trae, manda el paquete.
        val paquete = PaqueteIconos.elegido(app)
        val delPaquete = paquete?.para(e.cn)

        // Catapult, con los colores del fondo de pantalla (Material You).
        if (delPaquete == null && e.cn.packageName == app.packageName && e.cn.className.endsWith(".ui.MainActivity") &&
            Build.VERSION.SDK_INT >= 31 && Ajustes.b(app, Ajustes.CATAPULT_YOU)
        ) {
            catapultYou()?.let { return it }
        }

        // 2. Paquete de iconos.
        if (paquete != null) {
            delPaquete?.let { return PaqueteIconos.aBitmap(it, lado) }
            if (paquete.sabeAdaptar) return paquete.adaptar(redondo(original, false), e.clave)
        }

        // 3. Iconos temáticos (Android 13+), 4. icono normal en círculo.
        val tematico = Build.VERSION.SDK_INT >= 33 && Ajustes.b(app, Ajustes.TEMATICOS)
        return redondo(original, tematico)
    }

    /** La catapulta clara sobre el color principal del fondo de pantalla. */
    private fun catapultYou(): Bitmap? {
        if (Build.VERSION.SDK_INT < 31) return null
        val dibujo = androidx.core.content.ContextCompat.getDrawable(app, com.atajosbotones.app.R.drawable.ic_launcher_foreground)?.mutate()
            ?: return null
        val s = lado
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(b)
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
        pincel.color = app.getColor(android.R.color.system_accent1_600)
        lienzo.drawCircle(s / 2f, s / 2f, s / 2f, pincel)
        dibujo.setTint(app.getColor(android.R.color.system_accent1_50))
        // Como las capas de un icono adaptativo: 108 de las que se ven 72.
        val m = s / 4
        dibujo.setBounds(-m, -m, s + m, s + m)
        dibujo.draw(lienzo)
        return b
    }

    /**
     * Icono en círculo, como en un Pixel. Los adaptativos se recortan en círculo; los antiguos van
     * encogidos dentro de un círculo blanco.
     */
    private fun redondo(d: Drawable, tematico: Boolean): Bitmap {
        val s = lado
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(b)
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
        val col = colores ?: Colores(app).also { colores = it }

        if (d is AdaptiveIconDrawable) {
            val mono = if (tematico && Build.VERSION.SDK_INT >= 33) d.monochrome else null
            pincel.color = if (mono != null) col.tematicoFondo else Color.WHITE
            lienzo.drawCircle(s / 2f, s / 2f, s / 2f, pincel)
            // Las capas miden 108 de las que se ven 72: se dibujan más grandes y el círculo las recorta.
            val capa = lienzo.saveLayer(null, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) })
            val m = s / 4
            if (mono != null) {
                val dib = mono.mutate()
                dib.setTint(col.tematicoDibujo)
                dib.setBounds(-m, -m, s + m, s + m)
                dib.draw(lienzo)
            } else {
                d.background?.let { it.setBounds(-m, -m, s + m, s + m); it.draw(lienzo) }
                d.foreground?.let { it.setBounds(-m, -m, s + m, s + m); it.draw(lienzo) }
            }
            lienzo.restoreToCount(capa)
        } else {
            pincel.color = Color.WHITE
            lienzo.drawCircle(s / 2f, s / 2f, s / 2f, pincel)
            val m = (s * 0.16f).toInt()
            d.setBounds(m, m, s - m, s - m)
            d.draw(lienzo)
        }
        return b
    }
}
