package com.atajosbotones.app.reposo

import com.atajosbotones.app.logica.Haptica
import com.atajosbotones.app.logica.golpe
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.PathInterpolator
import com.atajosbotones.app.profundidad.NotifBloqueo
import java.util.Calendar
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * StandBy como en iOS, dibujado a mano en un Canvas (el móvil tiene poca memoria):
 * - tres pantallas que se pasan deslizando a un lado: widgets, fotos y reloj;
 * - en la de widgets, dos pilas que se deslizan arriba y abajo por separado;
 * - en la del reloj, cinco estilos que se cambian deslizando arriba y abajo;
 * - las notificaciones nuevas salen a pantalla completa (lo que dicen, solo si te ha reconocido);
 * - modo noche: todo en rojo tenue con poca luz;
 * - mantener pulsado pide desbloquear y sale.
 */
@SuppressLint("ViewConstructor")
class VistaReposo(
    contexto: Context,
    private val a: AjustesReposo,
    private val salir: () -> Unit,
    private val abrirAviso: (AvisoReposo) -> Unit,
    private val alCambiarNoche: () -> Unit,
) : View(contexto), SensorEventListener {

    private enum class Zona { IZQ, DER, FOTOS, RELOJ }
    private enum class Gesto { NINGUNO, LATERAL, VERTICAL }

    private val pintor = PintorReposo(contexto, a)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pPixel = Paint()
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val hilo = Executors.newSingleThreadExecutor()
    private val inicio = System.currentTimeMillis()
    private val sprites = Sprite.de(a.mascota)

    @Volatile private var datos = DatosReposo()
    private var ultimaLectura = 0L
    private var vistos: MutableSet<String>? = null
    private var aviso: AvisoReposo? = null
    private var avisoHasta = 0L

    private var pos = PrefsReposo.posicion(contexto)
    private val paginas = PaginaReposo.entries
    private val estilos = EstiloReloj.entries
    private val fotos: List<Uri> = PrefsReposo.fotos(contexto).map { Uri.parse(it) }
    private val cacheFotos = HashMap<Int, Bitmap?>()
    private val cargando = HashSet<Int>()
    private var fotoDesde = System.currentTimeMillis()

    private var animando = false
    private var anim: ValueAnimator? = null
    private var desplX = 0f
    private var desplY = 0f
    private var zonaY = Zona.RELOJ
    private var indicadoresHasta = 0L
    private val pilaMovida = HashMap<Zona, Long>()

    // --- Gestos ---
    private val umbral = ViewConfiguration.get(contexto).scaledTouchSlop.toFloat()
    private var x0 = 0f
    private var y0 = 0f
    private var gesto = Gesto.NINGUNO
    private var zonaToque = Zona.RELOJ
    private var vt: VelocityTracker? = null
    private var largaHecha = false
    private var ignorar = false
    private val pulsacionLarga = Runnable {
        largaHecha = true
        golpe(Haptica.Golpe.MEDIO)
        salir()
    }

    // --- Modo noche ---
    var noche = false
        private set
    private var oscuroDesde = 0L
    private var claroDesde = 0L
    private val sensores = contexto.getSystemService(SensorManager::class.java)
    private val filtroRojo = Paint().apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    0.27f, 0.53f, 0.1f, 0f, 0f,
                    0.02f, 0.04f, 0.01f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }

    private val tic = object : Runnable {
        override fun run() {
            if (!animando) return
            leerDatos()
            comprobarNocheHorario()
            if (paginaActual() == PaginaReposo.FOTOS && fotos.size > 1 && anim == null && gesto == Gesto.NINGUNO &&
                System.currentTimeMillis() - fotoDesde > a.cadaFoto * 1000L
            ) {
                cambiarVertical(Zona.FOTOS, +1)
            }
            invalidate()
            postDelayed(this, intervalo())
        }
    }

    /** Lo justo: rápido con animaciones (cifras flotantes, mascotas, segundero); si no, una vez por segundo. */
    private fun intervalo(): Long {
        val pag = paginaActual()
        return when {
            pag == PaginaReposo.RELOJ && pos.estilo == EstiloReloj.FLOTANTE -> 40L
            sprites.isNotEmpty() && pag != PaginaReposo.FOTOS -> 83L
            pag == PaginaReposo.RELOJ && pos.estilo == EstiloReloj.ANALOGICO -> 100L
            pag == PaginaReposo.WIDGETS && (a.pilaIzq.getOrNull(pos.izq) == WidgetReposo.RELOJ || a.pilaDer.getOrNull(pos.der) == WidgetReposo.RELOJ) -> 100L
            else -> 1_000L
        }
    }

    fun empezar() {
        if (animando) return
        animando = true
        if (a.noche == ModoNoche.AUTO) {
            sensores?.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sensores.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
        comprobarNocheHorario()
        post(tic)
    }

    fun parar() {
        animando = false
        removeCallbacks(tic)
        sensores?.unregisterListener(this)
        PrefsReposo.guardarPosicion(context, pos)
    }

    override fun onDetachedFromWindow() {
        parar()
        hilo.shutdown()
        super.onDetachedFromWindow()
    }

    // ------------------------------------------------------------------ noche

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        val lux = e.values.firstOrNull() ?: return
        val ahora = System.currentTimeMillis()
        // Con margen para que no parpadee: 8 s a oscuras para entrar y 4 s con luz para salir.
        if (lux < 4f) {
            claroDesde = 0
            if (oscuroDesde == 0L) oscuroDesde = ahora
            if (!noche && ahora - oscuroDesde > 8_000) ponerNoche(true)
        } else if (lux > 12f) {
            oscuroDesde = 0
            if (claroDesde == 0L) claroDesde = ahora
            if (noche && ahora - claroDesde > 4_000) ponerNoche(false)
        }
    }

    private fun comprobarNocheHorario() {
        when (a.noche) {
            ModoNoche.HORARIO -> {
                val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val es = h >= 23 || h < 7
                if (es != noche) ponerNoche(es)
            }
            ModoNoche.NUNCA -> if (noche) ponerNoche(false)
            ModoNoche.AUTO -> Unit
        }
    }

    private fun ponerNoche(si: Boolean) {
        noche = si
        if (si) setLayerType(LAYER_TYPE_HARDWARE, filtroRojo) else setLayerType(LAYER_TYPE_NONE, null)
        alCambiarNoche()
        invalidate()
    }

    // ------------------------------------------------------------------ datos

    private fun leerDatos() {
        val ahora = System.currentTimeMillis()
        if (ahora - ultimaLectura < 1_500 || hilo.isShutdown) return
        ultimaLectura = ahora
        hilo.execute {
            val d = LectorReposo.leer(context, a.notificaciones)
            post { alLeer(d) }
        }
    }

    private fun alLeer(d: DatosReposo) {
        datos = d
        val claves = d.avisos.map { it.clave }
        val antes = vistos
        if (antes == null) {
            // Las que ya estaban al abrir no saltan.
            vistos = claves.toMutableSet()
        } else {
            val nueva = d.avisos.firstOrNull { it.clave !in antes }
            antes.addAll(claves)
            if (nueva != null) {
                aviso = nueva
                avisoHasta = System.currentTimeMillis() + 8_000
            }
        }
        invalidate()
    }

    private fun verContenido(): Boolean = when (NotifBloqueo.contenido(context)) {
        NotifBloqueo.SIEMPRE -> true
        NotifBloqueo.NUNCA -> false
        else -> context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false
    }

    // ------------------------------------------------------------------ fotos

    private fun foto(i: Int): Bitmap? {
        if (fotos.isEmpty()) return null
        val k = ((i % fotos.size) + fotos.size) % fotos.size
        if (cacheFotos.containsKey(k)) return cacheFotos[k]
        if (k in cargando || hilo.isShutdown) return null
        cargando += k
        val w = max(width, 1)
        val h = max(height, 1)
        hilo.execute {
            val bm = try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, fotos[k])) { dec, info, _ ->
                    val esc = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height).coerceAtMost(1f)
                    dec.setTargetSize((info.size.width * esc).toInt().coerceAtLeast(1), (info.size.height * esc).toInt().coerceAtLeast(1))
                    dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } catch (_: Exception) {
                null
            }
            post {
                cargando -= k
                // Solo se guardan la actual y sus vecinas.
                val actual = ((pos.foto % fotos.size) + fotos.size) % fotos.size
                cacheFotos.keys.filter { abs(it - actual) > 1 && abs(it - actual) < fotos.size - 1 }.forEach { cacheFotos.remove(it) }
                cacheFotos[k] = bm
                invalidate()
            }
        }
        return null
    }

    // ------------------------------------------------------------------ dibujo

    private fun paginaActual() = paginas[paginas.indexOf(pos.pagina).coerceAtLeast(0)]

    override fun onDraw(c: Canvas) {
        c.drawColor(a.col(ColorReposo.FONDO))
        val w = width.toFloat()
        val h = height.toFloat()
        val ahora = System.currentTimeMillis()
        pintor.botones.clear()
        val actual = paginas.indexOf(pos.pagina)
        for (i in actual - 1..actual + 1) {
            if (i !in paginas.indices) continue
            val x = (i - actual) * w + desplX
            if (x <= -w || x >= w) continue
            c.save()
            c.translate(x, 0f)
            c.clipRect(0f, 0f, w, h)
            pagina(c, paginas[i], w, h, ahora, x)
            c.restore()
        }
        if (gesto == Gesto.LATERAL || desplX != 0f || ahora < indicadoresHasta) {
            puntosPagina(c, w, h, actual)
        }
        avisos(c, w, h, ahora)
    }

    /** Desplazamiento contra las marcas en la pantalla: cambia cada minuto, recorriendo 9 posiciones. */
    private fun antiMarcas(c: Canvas, w: Float, h: Float) {
        val paso = ((System.currentTimeMillis() / 60_000) % 9).toInt()
        val margen = min(w, h) * 0.012f
        c.translate((paso % 3 - 1) * margen, (paso / 3 - 1) * margen)
    }

    private fun pagina(c: Canvas, pag: PaginaReposo, w: Float, h: Float, ahora: Long, x: Float) {
        when (pag) {
            PaginaReposo.WIDGETS -> {
                c.save()
                antiMarcas(c, w, h)
                val antes = pintor.botones.size
                pila(c, Zona.IZQ, a.pilaIzq, pos.izq, rectPila(Zona.IZQ, w, h), ahora)
                pila(c, Zona.DER, a.pilaDer, pos.der, rectPila(Zona.DER, w, h), ahora)
                // Los botones de la música, en coordenadas de pantalla.
                val paso = ((System.currentTimeMillis() / 60_000) % 9).toInt()
                val margen = min(w, h) * 0.012f
                for (k in antes until pintor.botones.size) pintor.botones[k].first.offset(x + (paso % 3 - 1) * margen, (paso / 3 - 1) * margen)
                c.restore()
                mascotas(c, w, h)
            }
            PaginaReposo.FOTOS -> paginaFotos(c, w, h, ahora)
            PaginaReposo.RELOJ -> {
                val i = estilos.indexOf(pos.estilo)
                val dy = if (zonaY == Zona.RELOJ) desplY else 0f
                for (k in i - 1..i + 1) {
                    if (k !in estilos.indices) continue
                    val y = (k - i) * h + dy
                    if (y <= -h || y >= h) continue
                    c.save()
                    c.translate(0f, y)
                    if (estilos[k] != EstiloReloj.SOLAR) antiMarcas(c, w, h)
                    pintor.reloj(c, estilos[k], w, h, datos, ahora)
                    c.restore()
                }
                mascotas(c, w, h)
                if (zonaY == Zona.RELOJ && (desplY != 0f || ahora < (pilaMovida[Zona.RELOJ] ?: 0L))) {
                    puntosVerticales(c, w - w * 0.015f, h / 2, estilos.size, i)
                }
            }
        }
    }

    private fun rectPila(z: Zona, w: Float, h: Float): RectF =
        if (z == Zona.IZQ) RectF(w * 0.035f, h * 0.05f, w * 0.485f, h * 0.95f)
        else RectF(w * 0.515f, h * 0.05f, w * 0.965f, h * 0.95f)

    private fun pila(c: Canvas, z: Zona, lista: List<WidgetReposo>, i: Int, r: RectF, ahora: Long) {
        if (lista.isEmpty()) return
        val idx = i.coerceIn(0, lista.size - 1)
        val dy = if (zonaY == z) desplY else 0f
        val alto = r.height() + r.height() * 0.1f
        c.save()
        c.clipRect(r.left - r.width() * 0.05f, r.top - r.height() * 0.04f, r.right + r.width() * 0.05f, r.bottom + r.height() * 0.04f)
        for (k in idx - 1..idx + 1) {
            if (k !in lista.indices) continue
            val y = (k - idx) * alto + dy
            if (abs(y) >= alto) continue
            c.save()
            c.translate(0f, y)
            // El que entra o sale se va apagando, como en iOS.
            val antes = pintor.botones.size
            pintor.widget(c, lista[k], r, datos, ahora)
            if (k != idx || dy != 0f) while (pintor.botones.size > antes) pintor.botones.removeAt(pintor.botones.size - 1)
            c.restore()
        }
        c.restore()
        if (lista.size > 1 && (zonaY == z && desplY != 0f || ahora < (pilaMovida[z] ?: 0L) || ahora < indicadoresHasta)) {
            val x = if (z == Zona.IZQ) r.left - r.width() * 0.04f else r.right + r.width() * 0.04f
            puntosVerticales(c, x, r.centerY(), lista.size, idx)
        }
    }

    private fun puntosVerticales(c: Canvas, x: Float, cy: Float, n: Int, actual: Int) {
        val rad = height * 0.007f
        val paso = rad * 3.2f
        val y0 = cy - (n - 1) * paso / 2
        p.style = Paint.Style.FILL
        p.shader = null
        for (k in 0 until n) {
            p.color = if (k == actual) a.col(ColorReposo.PUNTOS) else a.col(ColorReposo.PUNTOS) and 0x00FFFFFF or 0x55000000
            c.drawCircle(x, y0 + k * paso, rad, p)
        }
    }

    private fun puntosPagina(c: Canvas, w: Float, h: Float, actual: Int) {
        val rad = h * 0.008f
        val paso = rad * 3.4f
        val x0 = w / 2 - (paginas.size - 1) * paso / 2
        p.style = Paint.Style.FILL
        p.shader = null
        for (k in paginas.indices) {
            p.color = if (k == actual) a.col(ColorReposo.PUNTOS) else a.col(ColorReposo.PUNTOS) and 0x00FFFFFF or 0x55000000
            c.drawCircle(x0 + k * paso, h * 0.965f, rad, p)
        }
    }

    private fun paginaFotos(c: Canvas, w: Float, h: Float, ahora: Long) {
        if (fotos.isEmpty()) {
            texto(c, "Fotos", w / 2, h * 0.45f, h * 0.09f, a.col(ColorReposo.TEXTO), Paint.Align.CENTER, true)
            texto(c, "Elige tus fotos en Catapult › Reposo", w / 2, h * 0.56f, h * 0.05f, a.col(ColorReposo.SECUNDARIO), Paint.Align.CENTER, false)
            return
        }
        val dy = if (zonaY == Zona.FOTOS) desplY else 0f
        for (k in pos.foto - 1..pos.foto + 1) {
            val y = (k - pos.foto) * h + dy
            if (abs(y) >= h) continue
            val bm = foto(k) ?: continue
            val esc = max(w / bm.width, h / bm.height)
            val dw = bm.width * esc
            val dh = bm.height * esc
            c.drawBitmap(bm, null, RectF((w - dw) / 2, y + (h - dh) / 2, (w + dw) / 2, y + (h + dh) / 2), p.apply { shader = null; isFilterBitmap = true })
        }
        // Hora y fecha encima, con sombra para que se lean en cualquier foto.
        tp.setShadowLayer(h * 0.02f, 0f, 0f, 0x99000000.toInt())
        val fecha = android.text.format.DateFormat.format("EEEE d MMMM", ahora).toString().replaceFirstChar { it.titlecase() }
        texto(c, fecha, w * 0.05f, h * 0.14f, h * 0.055f, a.col(ColorReposo.FOTOS_HORA) and 0x00FFFFFF or 0xE6000000.toInt(), Paint.Align.LEFT, true)
        texto(c, pintor.textoHora(ahora), w * 0.045f, h * 0.36f, h * 0.24f, a.col(ColorReposo.FOTOS_HORA), Paint.Align.LEFT, true)
        tp.clearShadowLayer()
    }

    private fun texto(c: Canvas, t: String, x: Float, y: Float, tam: Float, color: Int, alinear: Paint.Align, gruesa: Boolean, ancho: Float = width * 0.9f) {
        tp.typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, if (gruesa) 600 else 400, false)
        tp.textSize = tam
        tp.color = color
        tp.textAlign = alinear
        c.drawText(TextUtils.ellipsize(t, tp, ancho, TextUtils.TruncateAt.END).toString(), x, y, tp)
    }

    /** Las mascotas pixel art van y vienen por la franja de abajo, cada una a su ritmo. */
    private fun mascotas(c: Canvas, w: Float, h: Float) {
        if (sprites.isEmpty()) return
        val segundos = (System.currentTimeMillis() - inicio) / 1000f
        val lado = h * 0.009f
        sprites.forEachIndexed { i, s ->
            val anchoS = s.ancho * lado
            val recorrido = max(1f, w - anchoS - lado * 4)
            val avance = (segundos * s.velocidad * lado + i * recorrido * 0.37f) % (2 * recorrido)
            val derecha = avance < recorrido
            val x = lado * 2 + if (derecha) avance else 2 * recorrido - avance
            val fotograma = ((segundos * 4).toInt() + i) % 2
            val salto = if (s.bota && fotograma == 0) lado * 2 else 0f
            val y = h - s.alto * lado - h * 0.015f - salto
            s.dibujar(c, pPixel, fotograma, x, y, lado, espejo = !derecha, tinte = { it })
        }
    }

    /** Arriba, los iconos de las apps con notificaciones; y la que llega, a pantalla completa. */
    private fun avisos(c: Canvas, w: Float, h: Float, ahora: Long) {
        val av = aviso
        if (av != null && ahora < avisoHasta) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = a.col(ColorReposo.AVISO_FONDO)
            c.drawRect(0f, 0f, w, h, p)
            val lado = h * 0.26f
            LectorReposo.icono(context, av.paquete)?.let { ic ->
                ic.setBounds((w / 2 - lado / 2).toInt(), (h * 0.12f).toInt(), (w / 2 + lado / 2).toInt(), (h * 0.12f + lado).toInt())
                ic.draw(c)
            }
            texto(c, av.app, w / 2, h * 0.52f, h * 0.075f, a.col(ColorReposo.AVISO_APP), Paint.Align.CENTER, true)
            if (verContenido()) {
                if (av.titulo.isNotBlank()) texto(c, av.titulo, w / 2, h * 0.64f, h * 0.06f, a.col(ColorReposo.TEXTO), Paint.Align.CENTER, true, w * 0.8f)
                if (av.texto.isNotBlank()) texto(c, av.texto, w / 2, h * 0.74f, h * 0.05f, a.col(ColorReposo.SECUNDARIO), Paint.Align.CENTER, false, w * 0.8f)
            } else {
                texto(c, "Notificación", w / 2, h * 0.64f, h * 0.055f, a.col(ColorReposo.SECUNDARIO), Paint.Align.CENTER, false)
            }
            texto(c, "Toca para abrirla", w / 2, h * 0.92f, h * 0.04f, 0xFF636366.toInt(), Paint.Align.CENTER, false)
            return
        }
        if (av != null) aviso = null
        val apps = datos.avisos.map { it.paquete }.distinct().take(5)
        if (apps.isEmpty()) return
        val lado = h * 0.05f
        val paso = lado * 1.3f
        var x = w / 2 - (apps.size * paso - (paso - lado)) / 2
        for (paquete in apps) {
            LectorReposo.icono(context, paquete)?.let { ic ->
                ic.setBounds(x.toInt(), (h * 0.02f).toInt(), (x + lado).toInt(), (h * 0.02f + lado).toInt())
                ic.alpha = 200
                ic.draw(c)
                ic.alpha = 255
            }
            x += paso
        }
    }

    // ------------------------------------------------------------------ gestos

    private fun zonaEn(x: Float): Zona = when (paginaActual()) {
        PaginaReposo.WIDGETS -> if (x < width / 2f) Zona.IZQ else Zona.DER
        PaginaReposo.FOTOS -> Zona.FOTOS
        PaginaReposo.RELOJ -> Zona.RELOJ
    }

    private fun cuantos(z: Zona) = when (z) {
        Zona.IZQ -> a.pilaIzq.size
        Zona.DER -> a.pilaDer.size
        Zona.FOTOS -> fotos.size
        Zona.RELOJ -> estilos.size
    }

    private fun indice(z: Zona) = when (z) {
        Zona.IZQ -> pos.izq
        Zona.DER -> pos.der
        Zona.FOTOS -> pos.foto
        Zona.RELOJ -> estilos.indexOf(pos.estilo)
    }

    private fun ponerIndice(z: Zona, i: Int) {
        pos = when (z) {
            Zona.IZQ -> pos.copy(izq = i)
            Zona.DER -> pos.copy(der = i)
            Zona.FOTOS -> pos.copy(foto = if (fotos.isEmpty()) 0 else ((i % fotos.size) + fotos.size) % fotos.size)
            Zona.RELOJ -> pos.copy(estilo = estilos[i])
        }
        if (z == Zona.FOTOS) fotoDesde = System.currentTimeMillis()
        pilaMovida[z] = System.currentTimeMillis() + 1_200
        PrefsReposo.guardarPosicion(context, pos)
    }

    private fun altoZona(z: Zona): Float = when (z) {
        Zona.IZQ, Zona.DER -> rectPila(z, width.toFloat(), height.toFloat()).height() * 1.1f
        else -> height.toFloat()
    }

    /** ¿Se puede ir en esa dirección? Las fotos dan la vuelta; las pilas y los estilos, no. */
    private fun puede(z: Zona, paso: Int): Boolean {
        val n = cuantos(z)
        if (n <= 1) return false
        if (z == Zona.FOTOS) return true
        return indice(z) + paso in 0 until n
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                ignorar = anim != null
                x0 = ev.x
                y0 = ev.y
                gesto = Gesto.NINGUNO
                largaHecha = false
                zonaToque = zonaEn(ev.x)
                vt?.recycle()
                vt = VelocityTracker.obtain().also { it.addMovement(ev) }
                if (!ignorar) postDelayed(pulsacionLarga, 700)
            }
            MotionEvent.ACTION_MOVE -> {
                if (ignorar || largaHecha) return true
                vt?.addMovement(ev)
                val dx = ev.x - x0
                val dy = ev.y - y0
                if (gesto == Gesto.NINGUNO && hypot(dx, dy) > umbral) {
                    removeCallbacks(pulsacionLarga)
                    gesto = if (abs(dx) > abs(dy)) Gesto.LATERAL else Gesto.VERTICAL
                    zonaY = zonaToque
                }
                when (gesto) {
                    Gesto.LATERAL -> {
                        val i = paginas.indexOf(pos.pagina)
                        val borde = i == 0 && dx > 0 || i == paginas.size - 1 && dx < 0
                        desplX = if (borde) dx * 0.25f else dx
                        invalidate()
                    }
                    Gesto.VERTICAL -> {
                        val paso = if (dy < 0) 1 else -1
                        desplY = if (puede(zonaToque, paso)) dy else dy * 0.2f
                        invalidate()
                    }
                    Gesto.NINGUNO -> Unit
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(pulsacionLarga)
                if (ignorar || largaHecha) return true
                vt?.addMovement(ev)
                vt?.computeCurrentVelocity(1000)
                val vx = vt?.xVelocity ?: 0f
                val vy = vt?.yVelocity ?: 0f
                vt?.recycle()
                vt = null
                val rapido = resources.displayMetrics.density * 700
                when (gesto) {
                    Gesto.LATERAL -> {
                        val i = paginas.indexOf(pos.pagina)
                        val paso = when {
                            desplX < -width * 0.2f || vx < -rapido -> 1
                            desplX > width * 0.2f || vx > rapido -> -1
                            else -> 0
                        }
                        val destino = (i + paso).coerceIn(0, paginas.size - 1)
                        animarLateral(destino)
                    }
                    Gesto.VERTICAL -> {
                        val alto = altoZona(zonaToque)
                        val paso = when {
                            desplY < -alto * 0.15f || vy < -rapido -> 1
                            desplY > alto * 0.15f || vy > rapido -> -1
                            else -> 0
                        }
                        if (paso != 0 && puede(zonaToque, paso)) cambiarVertical(zonaToque, paso) else animarVertical(zonaToque, 0f) {}
                    }
                    Gesto.NINGUNO -> if (ev.actionMasked == MotionEvent.ACTION_UP) tocar(ev.x, ev.y)
                }
                gesto = Gesto.NINGUNO
            }
        }
        return true
    }

    private fun tocar(x: Float, y: Float) {
        val av = aviso
        if (av != null && System.currentTimeMillis() < avisoHasta) {
            aviso = null
            abrirAviso(av)
            return
        }
        pintor.botones.firstOrNull { it.first.contains(x, y) }?.let { (_, accion) ->
            try {
                accion()
            } catch (_: Exception) {
            }
            ultimaLectura = 0
            postDelayed({ leerDatos() }, 400)
            return
        }
        if (paginaActual() == PaginaReposo.FOTOS && fotos.size > 1) {
            cambiarVertical(Zona.FOTOS, +1)
            return
        }
        indicadoresHasta = System.currentTimeMillis() + 1_500
        invalidate()
    }

    private val curva = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)

    private fun animarLateral(destino: Int) {
        val i = paginas.indexOf(pos.pagina)
        val fin = (i - destino) * width.toFloat()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(desplX, fin).apply {
            duration = 320
            interpolator = curva
            addUpdateListener { desplX = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(an: Animator) {
                    desplX = 0f
                    anim = null
                    if (destino != i) {
                        pos = pos.copy(pagina = paginas[destino])
                        PrefsReposo.guardarPosicion(context, pos)
                        indicadoresHasta = System.currentTimeMillis() + 1_200
                        fotoDesde = System.currentTimeMillis()
                    }
                    invalidate()
                }
            })
            start()
        }
    }

    private fun cambiarVertical(z: Zona, paso: Int) {
        zonaY = z
        animarVertical(z, -paso * altoZona(z)) { ponerIndice(z, indice(z) + paso) }
    }

    private fun animarVertical(z: Zona, fin: Float, alAcabar: () -> Unit) {
        zonaY = z
        anim?.cancel()
        anim = ValueAnimator.ofFloat(desplY, fin).apply {
            duration = 360
            interpolator = curva
            addUpdateListener { desplY = it.animatedValue as Float; invalidate() }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(an: Animator) {
                    alAcabar()
                    desplY = 0f
                    anim = null
                    invalidate()
                }
            })
            start()
        }
    }
}
