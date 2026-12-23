package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.mantenerPulsado
import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.AppEntry

/**
 * Cajón de apps vertical, como el de un Pixel: las apps más usadas, luego todas por orden alfabético y, abajo, a mano
 * del pulgar, la barra de búsqueda (abre el Buscador de Catapult). Se cierra deslizando hacia abajo desde arriba
 * de la lista.
 */
@SuppressLint("ViewConstructor")
class Cajon(private val act: InicioActivity) : FrameLayout(act) {

    private var col = Colores(act)
    private val columna = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val barra = LinearLayout(act)
    private val textoBarra = TextView(act)
    private val lupa = ImageView(act)
    val lista = RecyclerView(act)
    private val gestor = GridLayoutManager(act, 5)
    private val adaptador = Adaptador()
    private val desplazador = Desplazador()
    private val burbuja = TextView(act)

    private var filas: List<Fila> = emptyList()
    private var inicioApps = 0
    private var tamIcono = act.dp(52)
    private var conNombres = true

    val arrastre = Arrastre(
        act,
        puedeEmpezar = { dy -> dy > 0 && !lista.canScrollVertically(-1) },
        empezar = { act.desCajon.empezar() },
        mover = { act.desCajon.mover(it) },
        soltar = { act.desCajon.soltar(it) },
    )

    private sealed class Fila {
        class App(val e: AppEntry) : Fila()
        object Linea : Fila()
    }

    init {
        // La barra de búsqueda, como la del cajón de un Pixel.
        barra.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(act.dp(18), 0, act.dp(18), 0)
            isClickable = true
            setOnClickListener { act.abrirBuscador() }
        }
        lupa.setImageResource(R.drawable.ic_buscar)
        barra.addView(lupa, LinearLayout.LayoutParams(act.dp(22), act.dp(22)))
        textoBarra.apply {
            text = "Buscar apps, contactos y más"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(act.dp(14), 0, 0, 0)
        }
        barra.addView(textoBarra)

        gestor.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(p: Int) = if (filas.getOrNull(p) is Fila.Linea) gestor.spanCount else 1
        }
        lista.apply {
            layoutManager = gestor
            adapter = adaptador
            setHasFixedSize(true)
            itemAnimator = null // sin animaciones al recargar: menos trabajo
            setItemViewCacheSize(10)
            recycledViewPool.setMaxRecycledViews(0, 60)
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            setPadding(act.dp(8), act.dp(12), act.dp(8), act.dp(8))
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) = desplazador.invalidate()
            })
        }
        columna.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        columna.addView(barra, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, act.dp(52)).apply {
            setMargins(act.dp(20), act.dp(8), act.dp(20), act.dp(20))
        })
        addView(columna, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        addView(desplazador, LayoutParams(act.dp(28), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END))
        burbuja.apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            visibility = View.INVISIBLE
        }
        addView(burbuja, LayoutParams(act.dp(64), act.dp(64), Gravity.END or Gravity.TOP).apply { marginEnd = act.dp(44) })
        pintarColores()
    }

    private fun pintarColores() {
        col = Colores(act)
        setBackgroundColor(col.fondo)
        barra.background = GradientDrawable().apply {
            setColor(col.campo)
            cornerRadius = act.dpf(26f)
        }
        lupa.setColorFilter(col.texto)
        textoBarra.setTextColor(col.textoSec)
        burbuja.setTextColor(col.textoOn)
        burbuja.background = GradientDrawable().apply {
            setColor(col.mosaicoOn)
            shape = GradientDrawable.OVAL
        }
    }

    fun aplicarInsets(arriba: Int, abajo: Int) {
        columna.setPadding(0, arriba, 0, abajo)
        // La barra de búsqueda ocupa 80 dp por debajo de la lista: la franja de las letras acaba donde ella.
        desplazador.setPadding(0, arriba + act.dp(12), 0, abajo + act.dp(88))
    }

    /** Vuelve a montar la lista (apps nuevas, ocultas, columnas o colores cambiados). */
    @SuppressLint("NotifyDataSetChanged")
    fun recargar() {
        pintarColores()
        val n = Ajustes.i(act, Ajustes.COLUMNAS_CAJON)
        gestor.spanCount = n
        tamIcono = act.dp(52 * Ajustes.i(act, Ajustes.ICONO_CAJON) / 100)
        conNombres = Ajustes.b(act, Ajustes.NOMBRES_CAJON)
        val nuevas = mutableListOf<Fila>()
        if (Ajustes.b(act, Ajustes.SUGERENCIAS)) {
            val frecuentes = Apps.frecuentes(act, n)
            if (frecuentes.size >= n) {
                frecuentes.forEach { nuevas.add(Fila.App(it)) }
                nuevas.add(Fila.Linea)
            }
        }
        inicioApps = nuevas.size
        Apps.delCajon(act).forEach { nuevas.add(Fila.App(it)) }
        filas = nuevas
        adaptador.notifyDataSetChanged()
    }

    fun alPrincipio() = gestor.scrollToPositionWithOffset(0, 0)

    override fun onInterceptTouchEvent(ev: MotionEvent) = arrastre.interceptar(ev)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent) = arrastre.tocar(ev)

    // ------------------------------------------------------------------ lista

    private inner class Hueco(v: View) : RecyclerView.ViewHolder(v)

    private inner class Adaptador : RecyclerView.Adapter<Hueco>() {
        override fun getItemCount() = filas.size
        override fun getItemViewType(p: Int) = if (filas[p] is Fila.Linea) 1 else 0

        override fun onCreateViewHolder(padre: ViewGroup, tipo: Int): Hueco {
            if (tipo == 1) {
                return Hueco(View(act).apply {
                    layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, act.dp(1)).apply {
                        setMargins(act.dp(24), act.dp(4), act.dp(24), act.dp(12))
                    }
                    background = GradientDrawable().apply { setColor(col.campo) }
                })
            }
            val v = IconoVista(act)
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            v.setPadding(0, act.dp(6), 0, act.dp(10))
            return Hueco(v)
        }

        override fun onBindViewHolder(h: Hueco, p: Int) {
            val f = filas[p] as? Fila.App ?: return
            val v = h.itemView as IconoVista
            if (v.tamIcono != tamIcono || v.conEtiqueta != conNombres) {
                v.tamIcono = tamIcono
                v.conEtiqueta = conNombres
            }
            v.colorTexto(col.texto, false)
            val e = Elemento.App(f.e.cn)
            v.mostrar(e, f.e.etiqueta)
            v.setOnClickListener { Apps.abrir(act, f.e.cn, v) }
            v.mantenerPulsado {
                act.menuCajon(e, v)
                // Si además se arrastra, la app sale del cajón hacia la pantalla de inicio.
                act.empezarArrastreCajon(e)
                v.parent?.requestDisallowInterceptTouchEvent(true)
                true
            }
        }
    }

    // ------------------------------------------------------------------ desplazamiento rápido

    private fun letra(e: AppEntry): String {
        val c = e.norm.firstOrNull() ?: return "#"
        return if (c.isLetter()) c.uppercaseChar().toString() else "#"
    }

    /** Franja de la derecha: arrastrar el dedo por ella salta por las letras, con la letra en grande. */
    private inner class Desplazador : View(act) {
        private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        private var tocando = false

        override fun onDraw(canvas: Canvas) {
            val rango = lista.computeVerticalScrollRange() - lista.computeVerticalScrollExtent()
            if (rango <= 0) return
            val alto = height - paddingTop - paddingBottom
            val asa = act.dp(48)
            val y = paddingTop + (alto - asa) * (lista.computeVerticalScrollOffset().toFloat() / rango)
            pincel.color = if (tocando) col.mosaicoOn else col.textoSec and 0x66FFFFFF
            val w = act.dpf(if (tocando) 6f else 4f)
            r.set(width - act.dpf(8f) - w, y, width - act.dpf(8f), y + asa)
            canvas.drawRoundRect(r, w, w, pincel)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val apps = filas.size - inicioApps
            if (apps <= 0) return false
            // Por debajo está la barra de búsqueda: esos toques son suyos.
            if (ev.actionMasked == MotionEvent.ACTION_DOWN && ev.y > height - paddingBottom) return false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    tocando = true
                    val alto = (height - paddingTop - paddingBottom).coerceAtLeast(1)
                    val f = ((ev.y - paddingTop) / alto).coerceIn(0f, 1f)
                    val pos = inicioApps + (f * (apps - 1)).toInt()
                    gestor.scrollToPositionWithOffset(pos, 0)
                    (filas[pos] as? Fila.App)?.let { burbuja.text = letra(it.e) }
                    burbuja.visibility = View.VISIBLE
                    burbuja.translationY = (ev.y - act.dp(32)).coerceAtLeast(0f)
                    invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tocando = false
                    burbuja.visibility = View.INVISIBLE
                    invalidate()
                }
            }
            return true
        }
    }
}
