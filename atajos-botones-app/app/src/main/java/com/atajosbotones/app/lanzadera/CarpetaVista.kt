package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.mantenerPulsado
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.atajosbotones.app.R

/**
 * Una carpeta en la pantalla de inicio, como las de HyperOS:
 * - De 1 × 1: un cuadrado con las 9 primeras apps en pequeño; al tocarla se abre.
 * - Más grande (2 × 2, 3 × 2…): las apps se ven a buen tamaño y se abren directamente desde fuera; si no
 *   caben todas, la última casilla enseña el resto en pequeño y abre la carpeta.
 * Se dibuja entera en una sola vista (sin vistas dentro), como los iconos.
 */
class CarpetaVista(c: Context, val pieza: Pieza, private val enDock: Boolean) : View(c) {

    var apps: List<Elemento> = emptyList()
        private set
    var nombre = ""
        set(v) {
            field = v
            cortado = null
            contentDescription = "Carpeta $v"
            invalidate()
        }
    var conEtiqueta = true
    var tamIcono = c.dp(52)

    /** Al tocar: la app que se ha tocado (carpeta grande) o null para abrir la carpeta. */
    var alTocar: (Elemento?) -> Unit = {}

    val pequena get() = enDock || (pieza.w == 1 && pieza.h == 1)

    private val bitmaps = HashMap<String, Bitmap>()
    private val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4DFFFFFF }
    private val letra = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = c.dpf(12.5f)
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }
    private val hueco = c.dp(6)
    private val relleno = c.dp(4)
    private val margen = c.dp(6)
    private val rect = RectF()
    private val panel = RectF()
    private var cortado: CharSequence? = null
    private var tx = 0f
    private var ty = 0f

    init {
        setOnClickListener { alTocar(appEn(tx, ty)) }
    }

    fun poner(nombre: String, apps: List<Elemento>) {
        this.nombre = nombre
        this.apps = apps
        // Solo se piden los iconos que se ven.
        val n = if (pequena) 9 else pieza.w * pieza.h + 3
        for (e in apps.take(n)) {
            Iconos.pedir(e) { b ->
                bitmaps[e.clave] = b
                invalidate()
            }?.let { bitmaps[e.clave] = it }
        }
        invalidate()
    }

    /** Sin fondo (estilo «Sin fondo» de [FondoCarpeta]): solo las apps. */
    private var sinFondo = false

    /** [pintura]: el color del fondo según [FondoCarpeta] (null: sin fondo). */
    fun colores(texto: Int, sombra: Boolean, pintura: Int?) {
        letra.color = texto
        if (sombra) letra.setShadowLayer(context.dpf(2f), 0f, context.dpf(0.5f), 0x8A000000.toInt()) else letra.clearShadowLayer()
        sinFondo = pintura == null
        fondo.color = pintura ?: 0
        invalidate()
    }

    private fun altoTexto() = if (conEtiqueta) hueco + letra.fontMetricsInt.let { it.bottom - it.top } else 0

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val w = MeasureSpec.getSize(wSpec)
        if (pequena) setMeasuredDimension(w, relleno * 2 + tamIcono + altoTexto())
        else setMeasuredDimension(w, MeasureSpec.getSize(hSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        cortado = null
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            tx = ev.x
            ty = ev.y
        }
        return super.onTouchEvent(ev)
    }

    override fun setPressed(pressed: Boolean) {
        if (pressed != isPressed) {
            val s = if (pequena) 0.9f else 0.97f
            animate().scaleX(if (pressed) s else 1f).scaleY(if (pressed) s else 1f).setDuration(110).start()
        }
        super.setPressed(pressed)
    }

    // ------------------------------------------------------------------ dibujo

    override fun onDraw(canvas: Canvas) {
        if (pequena) dibujarPequena(canvas) else dibujarGrande(canvas)
        if (conEtiqueta && nombre.isNotEmpty()) {
            val t = cortado ?: TextUtils.ellipsize(nombre, letra, (width - relleno * 2).toFloat(), TextUtils.TruncateAt.END)
                .also { cortado = it }
            val base = if (pequena) relleno + tamIcono + hueco - letra.fontMetrics.top else height - letra.fontMetrics.bottom - relleno / 2f
            canvas.drawText(t, 0, t.length, width / 2f, base, letra)
        }
    }

    private fun icono(canvas: Canvas, e: Elemento, x: Float, y: Float, lado: Float) {
        val b = bitmaps[e.clave] ?: return
        rect.set(x, y, x + lado, y + lado)
        canvas.drawBitmap(b, null, rect, pincel)
    }

    private fun dibujarPequena(canvas: Canvas) {
        val t = tamIcono.toFloat()
        val x = (width - t) / 2f
        val y = if (conEtiqueta) relleno.toFloat() else (height - t) / 2f
        panel.set(x, y, x + t, y + t)
        if (!sinFondo) canvas.drawRoundRect(panel, t * 0.28f, t * 0.28f, fondo)
        val pad = t * 0.13f
        val gap = t * 0.05f
        val mini = (t - pad * 2 - gap * 2) / 3f
        apps.take(9).forEachIndexed { i, e ->
            icono(canvas, e, x + pad + (i % 3) * (mini + gap), y + pad + (i / 3) * (mini + gap), mini)
        }
        Insignias.dibujar(canvas, suma(apps), x, y, t)
    }

    private fun suma(l: List<Elemento>) = l.sumOf { Insignias.de(context, it) }

    /** Cuántas apps se abren directamente desde fuera (el resto va en la última casilla). */
    private fun directas(): Int {
        val capacidad = pieza.w * pieza.h
        return if (apps.size > capacidad) capacidad - 1 else apps.size
    }

    private fun dibujarGrande(canvas: Canvas) {
        panel.set(margen.toFloat(), margen.toFloat(), (width - margen).toFloat(), (height - margen - altoTexto()).toFloat())
        val radio = context.dpf(24f)
        if (!sinFondo) canvas.drawRoundRect(panel, radio, radio, fondo)
        val cw = panel.width() / pieza.w
        val ch = panel.height() / pieza.h
        val lado = minOf(tamIcono.toFloat(), minOf(cw, ch) * 0.78f)
        val directas = directas()
        for (i in 0 until directas) {
            val cx = panel.left + (i % pieza.w) * cw + cw / 2f
            val cy = panel.top + (i / pieza.w) * ch + ch / 2f
            icono(canvas, apps[i], cx - lado / 2f, cy - lado / 2f, lado)
            Insignias.dibujar(canvas, Insignias.de(context, apps[i]), cx - lado / 2f, cy - lado / 2f, lado)
        }
        if (directas < apps.size) {
            // La última casilla: el resto de apps en pequeño (2 × 2), como en HyperOS.
            val i = pieza.w * pieza.h - 1
            val x = panel.left + (i % pieza.w) * cw + (cw - lado) / 2f
            val y = panel.top + (i / pieza.w) * ch + (ch - lado) / 2f
            val gap = lado * 0.08f
            val mini = (lado - gap) / 2f
            apps.drop(directas).take(4).forEachIndexed { k, e ->
                icono(canvas, e, x + (k % 2) * (mini + gap), y + (k / 2) * (mini + gap), mini)
            }
            Insignias.dibujar(canvas, suma(apps.drop(directas)), x, y, lado)
        }
    }

    /** La app que hay bajo un punto en una carpeta grande (null: abrir la carpeta). */
    private fun appEn(x: Float, y: Float): Elemento? {
        if (pequena || panel.width() <= 0f || !panel.contains(x, y)) return null
        val col = ((x - panel.left) / (panel.width() / pieza.w)).toInt().coerceIn(0, pieza.w - 1)
        val fila = ((y - panel.top) / (panel.height() / pieza.h)).toInt().coerceIn(0, pieza.h - 1)
        val i = fila * pieza.w + col
        return if (i < directas()) apps[i] else null
    }
}

/**
 * La carpeta abierta: encima de la pantalla de inicio, con su nombre (se cambia tocándolo), sus apps y un
 * botón para añadir más. Mantener pulsada una app da sus opciones (sacarla de la carpeta, quitarla…).
 */
@SuppressLint("ViewConstructor")
class CarpetaAbierta(private val act: InicioActivity, private val col: Colores, val carpetaId: String) : FrameLayout(act) {

    var apps: MutableList<Elemento> = Carpetas.apps(act, carpetaId)
        private set
    var alCerrar: () -> Unit = {}
    private var cerrada = false

    // Con un fondo de color o Material You, la carpeta abierta también lo lleva (y el texto, el que se lea).
    private val fondoTarjeta = FondoCarpeta.de(act, carpetaId).tarjeta(act) ?: col.fondo
    private val oscura = androidx.core.graphics.ColorUtils.calculateLuminance(fondoTarjeta) < 0.45
    private val texto = if (fondoTarjeta == col.fondo) col.texto else if (oscura) Color.WHITE else 0xFF1C1B1F.toInt()
    private val textoSec = if (fondoTarjeta == col.fondo) col.textoSec else (texto and 0xFFFFFF) or 0x99000000.toInt()
    private val campo = if (fondoTarjeta == col.fondo) col.campo else if (oscura) 0x33FFFFFF else 0x1F000000

    private val nombre = EditText(act)
    private val filas = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val tarjeta = LinearLayout(act)

    init {
        setBackgroundColor(0x73000000)
        isClickable = true
        setOnClickListener { cerrar() }

        tarjeta.apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(fondoTarjeta)
                cornerRadius = act.dpf(32f)
            }
            setPadding(act.dp(12), act.dp(18), act.dp(12), act.dp(14))
            isClickable = true // tocar dentro no cierra
        }
        nombre.apply {
            setText(Carpetas.nombre(act, carpetaId))
            hint = "Carpeta"
            setTextColor(texto)
            setHintTextColor(textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
            background = null
            isSingleLine = true
            isEnabled = !act.bloqueada()
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { v, _, _ ->
                esconderTeclado()
                v.clearFocus()
                guardar()
                true
            }
        }
        tarjeta.addView(nombre, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = act.dp(8)
        })
        val maximo = (act.resources.displayMetrics.heightPixels * 0.6f).toInt()
        val scroll = object : ScrollView(act) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec(maximo, MeasureSpec.AT_MOST))
        }.apply { isVerticalScrollBarEnabled = false }
        scroll.addView(filas)
        tarjeta.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val ancho = minOf(act.resources.displayMetrics.widthPixels - act.dp(40), act.dp(420))
        addView(tarjeta, LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        pintar()

        alpha = 0f
        tarjeta.scaleX = 0.9f
        tarjeta.scaleY = 0.9f
        animate().alpha(1f).setDuration(160).start()
        tarjeta.animate().scaleX(1f).scaleY(1f).setDuration(200).start()
    }

    /** Para cambiar el nombre nada más abrir. */
    fun editarNombre() {
        nombre.requestFocus()
        nombre.selectAll()
        post { act.getSystemService(InputMethodManager::class.java)?.showSoftInput(nombre, 0) }
    }

    private fun pintar() {
        filas.removeAllViews()
        val celdas: List<Elemento?> = if (act.bloqueada()) apps else apps + listOf(null) // null: botón de añadir
        for (trozo in celdas.chunked(4)) {
            val fila = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
            for (e in trozo) {
                val v = if (e == null) botonAnadir() else icono(e)
                fila.addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            repeat(4 - trozo.size) { fila.addView(View(act), LinearLayout.LayoutParams(0, 1, 1f)) }
            filas.addView(fila, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = act.dp(6)
            })
        }
    }

    private fun icono(e: Elemento): IconoVista = IconoVista(act).apply {
        colorTexto(texto, false)
        mostrar(e, act.nombre(e))
        setOnClickListener {
            Apps.abrirElemento(act, e, this)
            cerrar(animado = false)
        }
        mantenerPulsado {
            act.menuEnCarpeta(this@CarpetaAbierta, e, this)
            true
        }
    }

    private fun botonAnadir(): View {
        val caja = FrameLayout(act).apply {
            setPadding(0, act.dp(4), 0, act.dp(4))
            isClickable = true
            contentDescription = "Añadir apps"
            setOnClickListener { elegirApps() }
        }
        val circulo = ImageView(act).apply {
            setImageResource(R.drawable.ic_anadir)
            setColorFilter(texto)
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(campo)
            }
        }
        caja.addView(circulo, LayoutParams(act.dp(52), act.dp(52), Gravity.CENTER_HORIZONTAL))
        return caja
    }

    /** Lista de todas las apps con casillas: las marcadas quedan en la carpeta. */
    private fun elegirApps() {
        val todas = Apps.visibles(act)
        val claves = apps.map { it.clave }.toSet()
        val marcadas = BooleanArray(todas.size) { "a:" + todas[it].cn.flattenToString() in claves }
        AlertDialog.Builder(act)
            .setTitle("Apps de la carpeta")
            .setMultiChoiceItems(todas.map { it.etiqueta }.toTypedArray(), marcadas) { _, i, si -> marcadas[i] = si }
            .setPositiveButton("Listo") { _, _ ->
                val elegidas = todas.indices.filter { marcadas[it] }.map { "a:" + todas[it].cn.flattenToString() }.toSet()
                // Se respeta el orden: primero las que ya estaban (si siguen marcadas), luego las nuevas.
                val nueva = apps.filter { it !is Elemento.App || it.clave in elegidas }.toMutableList()
                for (i in todas.indices) {
                    if (!marcadas[i]) continue
                    val e = Elemento.App(todas[i].cn)
                    if (nueva.none { it.clave == e.clave }) nueva.add(e)
                }
                apps = nueva
                guardar()
                pintar()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    fun quitar(e: Elemento) {
        apps.removeAll { it.clave == e.clave }
        guardar()
        if (apps.isEmpty()) cerrar() else pintar()
    }

    fun guardar() = Carpetas.guardar(act, carpetaId, nombre.text.toString().trim().ifEmpty { "Carpeta" }, apps)

    private fun esconderTeclado() {
        act.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(nombre.windowToken, 0)
    }

    fun cerrar(animado: Boolean = true) {
        if (cerrada) return
        cerrada = true
        esconderTeclado()
        guardar()
        val quitar = { (parent as? ViewGroup)?.removeView(this) }
        if (animado) animate().alpha(0f).setDuration(140).withEndAction { quitar() }.start() else quitar()
        alCerrar()
    }
}
