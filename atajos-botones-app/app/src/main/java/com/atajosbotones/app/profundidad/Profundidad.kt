package com.atajosbotones.app.profundidad

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.reposo.Reposo
import com.atajosbotones.app.servicio.ServicioAtajos
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.io.FileOutputStream

/**
 * Pantalla de bloqueo con **efecto profundidad**, como en iOS: la foto de fondo, encima un reloj grande y
 * encima de todo la persona, animal u objeto de la foto recortado, que tapa parte del reloj.
 *
 * HyperOS no deja cambiar su pantalla de bloqueo, así que es una pantalla de Catapult ([BloqueoProfundidadActivity])
 * que se pone **encima** de la de verdad al apagarse la pantalla (así ya está al encenderla). Desbloquear sigue
 * siendo cosa de HyperOS: deslizar hacia arriba pide la huella o el PIN, y la huella vale también directamente.
 *
 * El recorte lo hace el móvil, sin internet, con ML Kit (*Subject Segmentation* de Google Play Services; el
 * modelo se descarga solo la primera vez). Se guardan `fondo.jpg` y `sujeto.png` (mismo tamaño) en
 * `files/profundidad/`; el encuadre y el reloj, en las SharedPreferences `profundidad`.
 */
object Profundidad {
    private const val PREFS = "profundidad" // lo común a todas las pantallas de bloqueo (ver [Galeria])
    private const val ACTIVO = "activo"
    private const val LADO_MAX = 2000
    private const val TAG = "Profundidad"

    data class Estilo(
        /** Encuadre de la foto: 0 = pegada a la izquierda/arriba, 0.5 = centrada, 1 = a la derecha/abajo. */
        val ox: Float = 0.5f,
        val oy: Float = 0.5f,
        /** Altura del centro del reloj, como fracción del alto de la pantalla. */
        val altura: Float = 0.24f,
        /** Tamaño de la letra del reloj, como fracción del ancho de la pantalla. */
        val tamano: Float = 0.34f,
        val color: Int = 0xFFFFFFFF.toInt(),
        /** Posición en [Fuentes.pesos]: 0 fina, 1 ligera, 2 normal, 3 gruesa, 4 negra. */
        val grosor: Int = 1,
        /** Posición en [Fuentes.lista] (0 = la del sistema). */
        val fuente: Int = 0,
        val fecha: Boolean = true,
        /** Cuánto se alargan las cifras hacia arriba y abajo, como el reloj de HyperOS (1 = normal). */
        val estirar: Float = 1f,
        /** Ancho de las cifras respecto al normal de la fuente (1 = normal, 0,4 = muy estrechas). */
        val ancho: Float = 1f,
        /**
         * Zoom de la foto (1 = llena la pantalla justo). Con más, hay sitio para mover el sujeto en los dos ejes; con
         * menos, la foto queda más pequeña y el resto se rellena ([relleno]).
         */
        val zoom: Float = 1f,
        /** Lo que hay detrás de la foto si es más pequeña que la pantalla: 0 la misma foto difuminada, 1 [colorRelleno]. */
        val relleno: Int = 0,
        val colorRelleno: Int = 0xFF000000.toInt(),
        /**
         * El sujeto recortado, aparte de la foto: tamaño (1 = el de la foto) y desplazamiento (fracción del ancho y
         * del alto). Si no está como en la foto, el fondo pasa a ser el relleno (la foto tiene al sujeto dentro y
         * saldría dos veces): ver [sujetoSuelto].
         */
        val sujetoTam: Float = 1f,
        val sujetoX: Float = 0f,
        val sujetoY: Float = 0f,
        /** Estilo de la foto, como en iOS: posición en [FILTROS]. */
        val filtro: Int = 0,
        /** Color del duotono y del lavado de color. */
        val tinte: Int = 0xFF3F51B5.toInt(),
        /** Efecto profundidad: el sujeto por encima del reloj (apagado, el reloj va encima de todo). */
        val profundidad: Boolean = true,
    )

    /** La foto en pequeño, para dibujarla ampliada (sale difuminada): el relleno detrás de una foto reducida. */
    fun difuminada(b: Bitmap): Bitmap {
        val w = 24
        val h = maxOf(1, (b.height * w / b.width.toFloat()).toInt())
        val paso = Bitmap.createScaledBitmap(b, w * 4, h * 4, true)
        return Bitmap.createScaledBitmap(paso, w, h, true)
    }

    /**
     * Pinta lo que va detrás de la foto si no llena [w]×[h] (con zoom menor que 1): la foto difuminada (llenando
     * la pantalla y algo más oscura) o un color. [borrosa] es [difuminada] de la foto.
     */
    fun dibujarRelleno(
        c: android.graphics.Canvas, w: Int, h: Int, b: Bitmap, borrosa: Bitmap?, e: Estilo, pintura: android.graphics.Paint,
        siempre: Boolean = false,
    ) {
        if (e.zoom >= 1f && !siempre) return
        if (e.relleno == 1 || borrosa == null) {
            c.drawColor(e.colorRelleno or 0xFF000000.toInt())
            return
        }
        val k = maxOf(w / borrosa.width.toFloat(), h / borrosa.height.toFloat()) * 1.1f
        val m = Matrix().apply {
            setScale(k, k)
            postTranslate((w - borrosa.width * k) / 2f, (h - borrosa.height * k) / 2f)
        }
        c.drawBitmap(borrosa, m, pintura)
        c.drawColor(0x33000000)
    }

    val FILTROS = listOf("Natural", "Blanco y negro", "Duotono", "Lavado de color")

    /** El filtro de color de la foto (y del sujeto, para que casen), o `null` si es la natural. */
    fun filtroFoto(e: Estilo): android.graphics.ColorFilter? {
        fun canal(c: Int) = floatArrayOf(((c shr 16) and 255).toFloat(), ((c shr 8) and 255).toFloat(), (c and 255).toFloat())
        fun mezcla(c: Int, con: Int, t: Float): FloatArray {
            val a = canal(c)
            val b = canal(con)
            return FloatArray(3) { a[it] + (b[it] - a[it]) * t }
        }
        val m = android.graphics.ColorMatrix()
        when (e.filtro) {
            1 -> {
                m.setSaturation(0f)
                // Un poco más de contraste, como el blanco y negro de iOS.
                val c = 1.15f
                val t = 128f * (1f - c)
                m.postConcat(android.graphics.ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)))
            }
            2, 3 -> {
                // Cada píxel pasa a gris y el gris va de un tono oscuro a uno claro del tinte.
                val oscuro = if (e.filtro == 2) mezcla(e.tinte, 0xFF000000.toInt(), 0.75f) else mezcla(e.tinte, 0xFF000000.toInt(), 0.15f)
                val claro = if (e.filtro == 2) mezcla(e.tinte, 0xFFFFFFFF.toInt(), 0.55f) else mezcla(e.tinte, 0xFFFFFFFF.toInt(), 0.8f)
                val pesos = floatArrayOf(0.299f, 0.587f, 0.114f)
                val v = FloatArray(20)
                for (fila in 0..2) {
                    val d = (claro[fila] - oscuro[fila]) / 255f
                    for (k in 0..2) v[fila * 5 + k] = d * pesos[k]
                    v[fila * 5 + 4] = oscuro[fila]
                }
                v[18] = 1f
                m.set(v)
            }
            else -> return null
        }
        return android.graphics.ColorMatrixColorFilter(m)
    }

    /** Coloca la foto [b] llenando [w]×[h] con el zoom y el encuadre de [e]. La usan la vista y el fondo del sistema. */
    /** Si el sujeto se ha movido o cambiado de tamaño respecto a la foto. */
    fun sujetoSuelto(e: Estilo) = Math.abs(e.sujetoTam - 1f) > 0.01f || Math.abs(e.sujetoX) > 0.002f || Math.abs(e.sujetoY) > 0.002f

    const val ZOOM_MIN = 0.3f
    const val ZOOM_MAX = 4f

    fun matrizFoto(b: Bitmap, w: Int, h: Int, e: Estilo, m: Matrix = Matrix()): Matrix {
        val k = maxOf(w / b.width.toFloat(), h / b.height.toFloat()) * e.zoom.coerceIn(ZOOM_MIN, ZOOM_MAX)
        m.setScale(k, k)
        m.postTranslate((w - b.width * k) * e.ox, (h - b.height * k) * e.oy)
        return m
    }

    private fun sp(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun estilo(c: Context, id: String = Galeria.puesta(c)): Estilo {
        val p = Galeria.prefs(c, id)
        val d = Estilo()
        return Estilo(
            ox = p.getFloat("ox", d.ox), oy = p.getFloat("oy", d.oy), altura = p.getFloat("altura", d.altura),
            tamano = p.getFloat("tamano", d.tamano), color = p.getInt("color", d.color), grosor = p.getInt("grosor", d.grosor),
            fuente = p.getInt("fuente", d.fuente), fecha = p.getBoolean("fecha", d.fecha), estirar = p.getFloat("estirar", d.estirar),
            ancho = p.getFloat("ancho", d.ancho), zoom = p.getFloat("zoom", d.zoom),
            filtro = p.getInt("filtro", d.filtro), tinte = p.getInt("tinte", d.tinte),
            profundidad = p.getBoolean("profundidad", d.profundidad),
            relleno = p.getInt("relleno", d.relleno), colorRelleno = p.getInt("color_relleno", d.colorRelleno),
            sujetoTam = p.getFloat("sujeto_tam", d.sujetoTam), sujetoX = p.getFloat("sujeto_x", d.sujetoX),
            sujetoY = p.getFloat("sujeto_y", d.sujetoY),
        )
    }

    fun guardar(c: Context, e: Estilo) {
        Galeria.prefs(c).edit()
            .putFloat("ox", e.ox).putFloat("oy", e.oy).putFloat("altura", e.altura).putFloat("tamano", e.tamano)
            .putInt("color", e.color).putInt("grosor", e.grosor).putBoolean("fecha", e.fecha)
            .putFloat("estirar", e.estirar)
            .putInt("fuente", e.fuente)
            .putFloat("ancho", e.ancho).putFloat("zoom", e.zoom)
            .putInt("filtro", e.filtro).putInt("tinte", e.tinte).putBoolean("profundidad", e.profundidad)
            .putInt("relleno", e.relleno).putInt("color_relleno", e.colorRelleno)
            .putFloat("sujeto_tam", e.sujetoTam).putFloat("sujeto_x", e.sujetoX).putFloat("sujeto_y", e.sujetoY)
            .apply()
    }

    fun encendida(c: Context) = sp(c).getBoolean(ACTIVO, false)

    fun encender(c: Context, si: Boolean) = sp(c).edit().putBoolean(ACTIVO, si).apply()

    /** Si hay que ponerla al apagar la pantalla. */
    fun activa(c: Context) = Funciones.extras && encendida(c) && fondo(c).exists()

    fun fondo(c: Context, id: String = Galeria.puesta(c)) = File(Galeria.carpeta(c, id), "fondo.jpg")
    fun sujeto(c: Context, id: String = Galeria.puesta(c)) = File(Galeria.carpeta(c, id), "sujeto.png")

    // --- Las dos capas, en memoria mientras no cambien (se usan cada vez que se apaga la pantalla) ---

    private var capas: Pair<Bitmap?, Bitmap?>? = null
    private var firma = ""

    @Synchronized
    fun capas(c: Context): Pair<Bitmap?, Bitmap?> {
        val f = fondo(c)
        val s = sujeto(c)
        val nueva = "${f.path}|${f.lastModified()}|${s.lastModified()}"
        val actuales = capas
        if (actuales != null && nueva == firma) return actuales
        val r = (if (f.exists()) BitmapFactory.decodeFile(f.path) else null) to (if (s.exists()) BitmapFactory.decodeFile(s.path) else null)
        capas = r
        firma = nueva
        return r
    }

    // --- Importar una foto: escalarla, guardarla y recortar el sujeto ---

    private val principal = Handler(Looper.getMainLooper())

    /** Llama a [listo] en el hilo principal con `null` si ha ido bien o con el motivo si no. */
    fun importar(c: Context, uri: Uri, avance: (String) -> Unit, listo: (String?) -> Unit) {
        val app = c.applicationContext
        // La pantalla de bloqueo que se está editando: si mientras tanto toca otra, la foto sigue yendo a esta.
        val id = Galeria.puesta(app)
        Thread {
            val bmp = try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, uri)) { d, info, _ ->
                    val lado = maxOf(info.size.width, info.size.height)
                    if (lado > LADO_MAX) {
                        val k = LADO_MAX.toFloat() / lado
                        d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
                    }
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    // Las fotos HDR (10 bits) salen en RGBA_F16, que el recortador no entiende: siempre sRGB.
                    d.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
                }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
            } catch (e: Exception) {
                principal.post { listo("No he podido abrir la foto: ${e.message ?: e.javaClass.simpleName}") }
                return@Thread
            }
            try {
                FileOutputStream(fondo(app, id)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            } catch (e: Exception) {
                principal.post { listo("No he podido guardar la foto: ${e.message}") }
                return@Thread
            }
            principal.post { recortar(app, id, bmp, 0, avance, listo) }
        }.start()
    }

    /** Vuelve a recortar la foto que ya hay (por si la primera vez falló). */
    fun recortarOtraVez(c: Context, avance: (String) -> Unit, listo: (String?) -> Unit) {
        val app = c.applicationContext
        val id = Galeria.puesta(app)
        Thread {
            val bmp = BitmapFactory.decodeFile(fondo(app, id).path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            principal.post {
                if (bmp == null) listo("No hay foto que recortar") else recortar(app, id, bmp, 0, avance, listo)
            }
        }.start()
    }

    /** El recorte con ML Kit; si el modelo aún se está descargando, lo vuelve a intentar un rato. */
    private fun recortar(c: Context, id: String, bmp: Bitmap, intento: Int, avance: (String) -> Unit, listo: (String?) -> Unit) {
        val opciones = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        val cliente = SubjectSegmentation.getClient(opciones)
        avance(if (intento == 0) "Recortando…" else "Descargando el recortador de Google (solo la primera vez)…")
        Log.i(TAG, "Recortando ${bmp.width}×${bmp.height} ${bmp.config}, intento $intento")
        cliente.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener { r ->
                cliente.close()
                val fg = r.foregroundBitmap
                Log.i(TAG, "Recorte: ${fg?.let { "${it.width}×${it.height}" } ?: "sin sujeto"}, ${r.subjects.size} sujeto(s)")
                if (fg == null) {
                    sujeto(c, id).delete()
                    listo("No he encontrado ninguna persona, animal u objeto que recortar. La foto se queda sin efecto profundidad.")
                    return@addOnSuccessListener
                }
                Thread {
                    val error = try {
                        FileOutputStream(sujeto(c, id)).use { fg.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        null
                    } catch (e: Exception) {
                        Log.w(TAG, "Guardar el recorte", e)
                        "No he podido guardar el recorte: ${e.message}"
                    }
                    principal.post { listo(error) }
                }.start()
            }
            .addOnFailureListener { e ->
                cliente.close()
                Log.w(TAG, "Recorte fallido (intento $intento): ${e.message}")
                if (intento < 24) {
                    // Lo normal la primera vez: «Waiting for the subject segmentation module to be downloaded».
                    principal.postDelayed({ recortar(c, id, bmp, intento + 1, avance, listo) }, 5000)
                } else {
                    sujeto(c, id).delete()
                    listo("No se ha podido recortar: ${e.message ?: e.javaClass.simpleName}")
                }
            }
    }

    // --- Cuándo se pone ---

    /** Al apagarse la pantalla: se abre ya, para que esté al encenderla (y no se vea antes la de HyperOS). */
    fun alApagarPantalla(s: ServicioAtajos) {
        // La que toca ahora (por horario o por Shh), ya puesta para cuando se encienda.
        if (Funciones.extras && encendida(s)) Galeria.revisar(s)
        // «abierta» puede seguir a true con la pantalla quedándose detrás de otra app (p. ej. al desbloquear sin que
        // le llegue el aviso): solo se salta si de verdad está a la vista; si no, abrir() la vuelve a traer delante.
        if (!activa(s) || BloqueoProfundidadActivity.aLaVista) return
        if (Reposo.mostrando()) return
        // En una llamada, el sensor de proximidad apaga la pantalla: no taparle la llamada.
        val audio = s.getSystemService(AudioManager::class.java)
        if (audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION) return
        abrir(s)
    }

    /**
     * Al encender la pantalla: si está bloqueada y no está la de Catapult delante (no se pudo abrir al apagar),
     * se pone ahora. Al encender aún no sale el PIN de HyperOS, así que no se le quita de en medio.
     */
    fun alEncenderPantalla(s: ServicioAtajos) {
        if (Funciones.extras && encendida(s)) Galeria.revisar(s)
        if (!activa(s) || BloqueoProfundidadActivity.aLaVista || Reposo.mostrando()) return
        if (s.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked != true) return
        if (camaraHasta != 0L) return
        val audio = s.getSystemService(AudioManager::class.java)
        if (audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION) return
        android.util.Log.w("Catapult", "bloqueo: no estaba delante al encender, se vuelve a poner")
        abrir(s)
    }

    // --- La cámara desde el bloqueo ---
    // La cámara «segura» se abre encima del bloqueo; al cerrarla, HyperOS enseña su propia pantalla de bloqueo.
    // Mientras está abierta se apunta su paquete y, en cuanto otra ventana se pone delante con el móvil aún
    // bloqueado, se vuelve a poner la de Catapult.

    @Volatile
    private var camaraHasta = 0L
    private var paqueteCamara: String? = null

    fun alAbrirCamara(paquete: String?) {
        paqueteCamara = paquete
        camaraHasta = android.os.SystemClock.elapsedRealtime() + 15 * 60_000L
    }

    /** Lo llama el servicio de accesibilidad con cada ventana que se pone delante. */
    fun alCambiarVentana(s: ServicioAtajos, paquete: String) {
        if (camaraHasta == 0L) return
        if (android.os.SystemClock.elapsedRealtime() > camaraHasta) {
            camaraHasta = 0L
            return
        }
        if (paquete == paqueteCamara || paquete == s.packageName) return
        camaraHasta = 0L
        val bloqueado = s.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        val encendida = s.getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
        if (bloqueado && encendida && activa(s)) abrir(s)
    }

    fun abrir(c: Context) {
        val i = Intent(c, BloqueoProfundidadActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            // Desde el servicio de accesibilidad: es lo que deja abrirla con Catapult en segundo plano.
            (ServicioAtajos.instancia ?: c).startActivity(i)
        } catch (_: Exception) {
        }
    }
}
