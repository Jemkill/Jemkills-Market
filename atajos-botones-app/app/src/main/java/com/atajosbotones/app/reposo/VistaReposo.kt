package com.atajosbotones.app.reposo

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.provider.CalendarContract
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import androidx.core.content.ContextCompat
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Una línea de la columna de información. */
private data class Linea(val texto: String, val titulo: Boolean = false)

/** Lo que se lee de fuera (alarma, agenda, notificaciones); se refresca en segundo plano. */
private data class Datos(
    val alarma: String? = null,
    val eventos: List<String> = emptyList(),
    val notificaciones: List<String> = emptyList(),
    val totalNotificaciones: Int = 0,
)

/**
 * Pantalla de reposo dibujada a mano en un Canvas: reloj, fecha, batería, alarma, agenda, notificaciones
 * y las mascotas pixel art paseando por abajo.
 *
 * Contra las marcas en la pantalla OLED, todo se desplaza unos píxeles cada minuto. De noche (23–7 h,
 * si está activado) todo pasa a rojo tenue.
 */
@SuppressLint("ViewConstructor")
class VistaReposo(contexto: Context, private val a: AjustesReposo) : View(contexto) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pPixel = Paint() // sin suavizado: los píxeles, cuadrados
    private val hilo = Executors.newSingleThreadExecutor()
    @Volatile private var datos = Datos()
    private var ultimaLectura = 0L
    private val inicio = System.currentTimeMillis()
    private val sprites = Sprite.de(a.mascota)
    private var animando = false

    private val fina = Typeface.create("sans-serif-thin", Typeface.NORMAL)
    private val ligera = Typeface.create("sans-serif-light", Typeface.NORMAL)
    private val estrecha = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    private val siguienteFotograma = object : Runnable {
        override fun run() {
            if (!animando) return
            invalidate()
            // Con mascotas, ~12 imágenes por segundo; sin ellas basta con una por segundo.
            postDelayed(this, if (sprites.isEmpty()) 1_000L else 83L)
        }
    }

    fun empezar() {
        if (animando) return
        animando = true
        leerDatos()
        post(siguienteFotograma)
    }

    fun parar() {
        animando = false
        removeCallbacks(siguienteFotograma)
    }

    override fun onDetachedFromWindow() {
        parar()
        hilo.shutdown()
        super.onDetachedFromWindow()
    }

    /** ¿Es de noche y se quiere el rojo tenue? */
    fun esNoche(): Boolean {
        if (!a.modoNoche) return false
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h >= 23 || h < 7
    }

    // ------------------------------------------------------------------ datos

    private fun leerDatos() {
        val ahora = System.currentTimeMillis()
        if (ahora - ultimaLectura < 5_000) return
        ultimaLectura = ahora
        if (hilo.isShutdown) return
        hilo.execute {
            datos = Datos(
                alarma = if (a.alarma) proximaAlarma() else null,
                eventos = if (a.calendario) eventos() else emptyList(),
            ).let { d ->
                if (!a.notificaciones) d else {
                    val (lineas, total) = notificaciones()
                    d.copy(notificaciones = lineas, totalNotificaciones = total)
                }
            }
        }
    }

    private fun hora(ms: Long): String = DateFormat.getTimeFormat(context).format(ms)

    private fun cuando(ms: Long): String {
        val hoy = Calendar.getInstance()
        val dia = Calendar.getInstance().apply { timeInMillis = ms }
        val dias = dia.get(Calendar.DAY_OF_YEAR) - hoy.get(Calendar.DAY_OF_YEAR) +
            365 * (dia.get(Calendar.YEAR) - hoy.get(Calendar.YEAR))
        return when (dias) {
            0 -> hora(ms)
            1 -> "mañana ${hora(ms)}"
            else -> DateFormat.format("EEE", dia).toString() + " " + hora(ms)
        }
    }

    private fun proximaAlarma(): String? = try {
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime?.let { "⏰ " + cuando(it) }
    } catch (_: Exception) {
        null
    }

    private fun eventos(): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val ahora = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(ahora.toString())
            .appendPath((ahora + 36 * 3_600_000L).toString())
            .build()
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                null, null,
                "${CalendarContract.Instances.ALL_DAY} DESC, ${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cur ->
                val lista = mutableListOf<String>()
                while (cur.moveToNext() && lista.size < 3) {
                    val titulo = cur.getString(0)?.takeIf { it.isNotBlank() } ?: "(sin título)"
                    val todoElDia = cur.getInt(2) == 1
                    lista += if (todoElDia) "Hoy · $titulo" else "${cuando(max(cur.getLong(1), ahora))} · $titulo"
                }
                lista
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Líneas por app (las más recientes primero) y el total. */
    private fun notificaciones(): Pair<List<String>, Int> {
        val pm = context.packageManager
        val utiles = FiltroNotificacionesService.activas().filter { s ->
            val n = s.notification
            s.isClearable && !s.isOngoing && s.packageName != context.packageName &&
                n.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }.sortedByDescending { it.postTime }
        val porApp = utiles.groupBy { it.packageName }
        val lineas = porApp.entries.take(4).map { (paquete, lista) ->
            val nombre = try {
                pm.getApplicationLabel(pm.getApplicationInfo(paquete, 0)).toString()
            } catch (_: Exception) {
                paquete
            }
            val ultima = lista.first().notification
            val secreta = ultima.visibility == Notification.VISIBILITY_SECRET
            if (a.ocultarContenido || secreta) {
                "$nombre · ${lista.size}"
            } else {
                val t = ultima.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val x = ultima.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                listOf(nombre, t, x).filter { it.isNotBlank() }.joinToString(" · ")
            }
        }
        return lineas to utiles.size
    }

    // ------------------------------------------------------------------ colores

    private val noche get() = esNoche()

    private fun cReloj() = if (noche) 0xFFB71C1C.toInt() else a.colorReloj
    private fun cAcento() = if (noche) 0xFF8E1B1B.toInt() else a.colorAcento
    private fun cSuave() = if (noche) 0xFF5A1010.toInt() else mezclar(a.colorAcento, 0.6f)

    private fun mezclar(color: Int, f: Float) = Color.argb(
        255,
        (Color.red(color) * f).toInt(),
        (Color.green(color) * f).toInt(),
        (Color.blue(color) * f).toInt(),
    )

    /** De noche, los colores de las mascotas pasan a tonos de rojo según su brillo. */
    private val tinte: (Int) -> Int = { c ->
        if (!noche) c else {
            val luz = (Color.red(c) * 0.3f + Color.green(c) * 0.59f + Color.blue(c) * 0.11f) / 255f
            Color.argb(255, (60 + 140 * luz).toInt(), (10 * luz).toInt(), (10 * luz).toInt())
        }
    }

    // ------------------------------------------------------------------ dibujo

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.BLACK)
        leerDatos()
        val w = width.toFloat()
        val h = height.toFloat()

        // Desplazamiento contra las marcas: cambia cada minuto, recorriendo 9 posiciones.
        val paso = ((System.currentTimeMillis() / 60_000) % 9).toInt()
        val margen = min(w, h) * 0.015f
        c.save()
        c.translate((paso % 3 - 1) * margen, (paso / 3 - 1) * margen)

        val ahoraTexto = textoHora()
        when (a.diseno) {
            Diseno.CLASICO -> clasico(c, w, h, ahoraTexto)
            Diseno.CENTRADO -> centrado(c, w, h, ahoraTexto)
            Diseno.MINIMO -> minimo(c, w, h, ahoraTexto)
            Diseno.PIXEL -> pixel(c, w, h, ahoraTexto)
        }
        c.restore()

        val anchoPaseo = if (a.diseno == Diseno.CLASICO) w * 0.6f else w
        mascotas(c, anchoPaseo, h)
    }

    private fun textoHora(): String {
        val f = if (DateFormat.is24HourFormat(context)) {
            if (a.segundos) "HH:mm:ss" else "HH:mm"
        } else {
            if (a.segundos) "h:mm:ss" else "h:mm"
        }
        return DateFormat.format(f, System.currentTimeMillis()).toString()
    }

    private fun fecha(): String =
        DateFormat.format("EEEE, d 'de' MMMM", System.currentTimeMillis()).toString()
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }

    private fun bateria(): String {
        val n = Reposo.nivelBateria(context)
        return if (n >= 0) "⚡ $n %" else "⚡"
    }

    /** Ajusta el tamaño de letra para que [texto] quepa en [ancho] sin pasar de [maximo]. */
    private fun ajustar(texto: String, ancho: Float, maximo: Float): Float {
        p.textSize = maximo
        val medido = p.measureText(texto)
        return if (medido > ancho) maximo * ancho / medido else maximo
    }

    private fun texto(c: Canvas, t: String, x: Float, y: Float, tam: Float, color: Int, tipo: Typeface, alinear: Paint.Align = Paint.Align.LEFT, ancho: Float = Float.MAX_VALUE) {
        p.typeface = tipo
        p.textSize = tam
        p.color = color
        p.textAlign = alinear
        val recortado = if (ancho < Float.MAX_VALUE) {
            TextUtils.ellipsize(t, android.text.TextPaint(p), ancho, TextUtils.TruncateAt.END).toString()
        } else {
            t
        }
        c.drawText(recortado, x, y, p)
    }

    private fun lineasInfo(): List<Linea> {
        val d = datos
        val l = mutableListOf<Linea>()
        if (a.alarma && d.alarma != null) {
            l += Linea("Alarma", titulo = true)
            l += Linea(d.alarma)
        }
        if (a.calendario && d.eventos.isNotEmpty()) {
            l += Linea("Agenda", titulo = true)
            d.eventos.forEach { l += Linea(it) }
        }
        if (a.notificaciones && d.notificaciones.isNotEmpty()) {
            l += Linea("Notificaciones", titulo = true)
            d.notificaciones.forEach { l += Linea(it) }
        }
        return l
    }

    private fun clasico(c: Canvas, w: Float, h: Float, hora: String) {
        val izq = w * 0.05f
        val anchoReloj = w * 0.55f
        p.typeface = fina
        val tam = ajustar(hora, anchoReloj, h * 0.42f)
        texto(c, hora, izq, h * 0.55f, tam, cReloj(), fina)
        texto(c, fecha(), izq + tam * 0.04f, h * 0.55f + h * 0.1f, h * 0.06f, cAcento(), ligera, ancho = anchoReloj)
        texto(c, bateria(), izq + tam * 0.04f, h * 0.55f + h * 0.18f, h * 0.045f, cSuave(), ligera)

        // Columna derecha.
        val x = w * 0.64f
        val anchoCol = w * 0.33f
        var y = h * 0.16f
        val lineas = lineasInfo()
        if (lineas.isEmpty()) {
            texto(c, "Todo tranquilo", x, h * 0.5f, h * 0.05f, cSuave(), ligera, ancho = anchoCol)
        }
        for (l in lineas) {
            if (y > h * 0.92f) break
            if (l.titulo) {
                y += h * 0.03f
                texto(c, l.texto.uppercase(Locale.getDefault()), x, y, h * 0.04f, cReloj(), estrecha, ancho = anchoCol)
                y += h * 0.065f
            } else {
                texto(c, l.texto, x, y, h * 0.05f, cAcento(), ligera, ancho = anchoCol)
                y += h * 0.075f
            }
        }
    }

    private fun resumen(): String {
        val d = datos
        return listOfNotNull(
            d.alarma.takeIf { a.alarma },
            d.eventos.firstOrNull()?.takeIf { a.calendario },
            if (a.notificaciones && d.totalNotificaciones > 0) "🔔 ${d.totalNotificaciones}" else null,
            bateria(),
        ).joinToString("    ")
    }

    private fun centrado(c: Canvas, w: Float, h: Float, hora: String) {
        p.typeface = estrecha
        val tam = ajustar(hora, w * 0.8f, h * 0.45f)
        texto(c, hora, w / 2, h * 0.52f, tam, cReloj(), estrecha, Paint.Align.CENTER)
        texto(c, fecha(), w / 2, h * 0.64f, h * 0.065f, cAcento(), ligera, Paint.Align.CENTER, w * 0.9f)
        texto(c, resumen(), w / 2, h * 0.75f, h * 0.05f, cSuave(), ligera, Paint.Align.CENTER, w * 0.9f)
    }

    private fun minimo(c: Canvas, w: Float, h: Float, hora: String) {
        p.typeface = fina
        val tam = ajustar(hora, w * 0.92f, h * 0.7f)
        texto(c, hora, w / 2, h * 0.5f + tam * 0.35f, tam, cReloj(), fina, Paint.Align.CENTER)
        texto(c, bateria(), w - w * 0.03f, h * 0.08f, h * 0.04f, cSuave(), ligera, Paint.Align.RIGHT)
    }

    private fun pixel(c: Canvas, w: Float, h: Float, hora: String) {
        val columnas = CifrasPixel.ancho(hora)
        val lado = min(w * 0.8f / columnas, h * 0.5f / 5)
        val x = (w - columnas * lado) / 2
        val y = h * 0.12f
        pPixel.color = cReloj()
        CifrasPixel.dibujar(c, pPixel, hora, x, y, lado)
        texto(c, fecha().uppercase(Locale.getDefault()), w / 2, y + 5 * lado + h * 0.09f, h * 0.05f, cAcento(), mono, Paint.Align.CENTER, w * 0.9f)
        texto(c, resumen(), w / 2, y + 5 * lado + h * 0.17f, h * 0.042f, cSuave(), mono, Paint.Align.CENTER, w * 0.9f)
    }

    /** Las mascotas van y vienen por la franja de abajo, cada una a su ritmo. */
    private fun mascotas(c: Canvas, anchoPaseo: Float, h: Float) {
        if (sprites.isEmpty()) return
        val segundos = (System.currentTimeMillis() - inicio) / 1000f
        val lado = h * 0.012f
        sprites.forEachIndexed { i, s ->
            val anchoS = s.ancho * lado
            val recorrido = max(1f, anchoPaseo - anchoS - lado * 4)
            // Ida y vuelta: posición en un ciclo de 2·recorrido, desfasada para cada una.
            val avance = (segundos * s.velocidad * lado + i * recorrido * 0.37f) % (2 * recorrido)
            val haciaLaDerecha = avance < recorrido
            val x = lado * 2 + if (haciaLaDerecha) avance else 2 * recorrido - avance
            val fotograma = ((segundos * 4).toInt() + i) % 2
            val salto = if (s.bota && fotograma == 0) lado * 2 else 0f
            val y = h - s.alto * lado - h * 0.03f - salto
            s.dibujar(c, pPixel, fotograma, x, y, lado, espejo = !haciaLaDerecha, tinte = tinte)
        }
    }
}
