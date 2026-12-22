package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import com.atajosbotones.app.R

/**
 * Centro de control personalizable, al estilo de los ajustes rápidos de un Pixel: hora, brillo, los
 * mosaicos elegidos (2 por fila) y el volumen. Se abre deslizando hacia abajo en la pantalla de inicio y
 * se cierra deslizando hacia arriba.
 */
@SuppressLint("ViewConstructor")
class CentroControl(private val act: Activity, private val des: () -> Deslizable) : FrameLayout(act) {

    private var col = Colores(act)
    private val scroll = ScrollView(act).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        clipToPadding = false
    }
    private val contenido = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private lateinit var brillo: Deslizador
    private lateinit var volumen: Deslizador
    private lateinit var auto: ImageView
    private val vistas = mutableListOf<Pair<Mosaico, LinearLayout>>()

    val arrastre = Arrastre(
        act,
        puedeEmpezar = { dy -> dy < 0 && !scroll.canScrollVertically(1) },
        empezar = { des().empezar() },
        mover = { des().mover(it) },
        soltar = { des().soltar(it) },
    )

    /** La linterna o el modo lectura cambian. Lo pone el último centro de control que se refresca. */
    private val oyente: () -> Unit = { if (des().abierto) refrescar() }

    init {
        scroll.addView(contenido)
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Mosaicos.iniciar(act, oyente)
        construir()
    }

    fun aplicarInsets(arriba: Int, abajo: Int) {
        // Lo de arriba (la barra de estado) se queda fuera: al desplazar, nada pasa por debajo de la hora.
        scroll.setPadding(0, arriba, 0, 0)
        scroll.clipToPadding = true
        contenido.setPadding(act.dp(16), act.dp(12), act.dp(16), abajo + act.dp(24))
    }

    fun construir() {
        col = Colores(act)
        setBackgroundColor(col.panel)
        contenido.removeAllViews()
        vistas.clear()

        // Cabecera: hora grande y fecha, con editar y ajustes a la derecha.
        val cabecera = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(act.dp(8), 0, 0, act.dp(16))
        }
        val tiempo = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        tiempo.addView(TextClock(act).apply {
            format12Hour = "h:mm"
            format24Hour = "H:mm"
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        })
        tiempo.addView(TextClock(act).apply {
            format12Hour = "EEEE, d 'de' MMMM"
            format24Hour = "EEEE, d 'de' MMMM"
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        cabecera.addView(tiempo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        cabecera.addView(boton(R.drawable.ic_editar, "Editar") {
            act.startActivity(Intent(act, EditarCentroActivity::class.java))
        })
        cabecera.addView(boton(R.drawable.ic_ajustes, "Ajustes") {
            act.startActivity(Intent(act, PreferenciasActivity::class.java))
        })
        contenido.addView(cabecera)

        // Brillo (con el botón de brillo automático al lado).
        val filaBrillo = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brillo = Deslizador(R.drawable.ic_brillo)
        brillo.alEmpezar = { if (!Sistema.puedeEscribir(act)) Mosaicos.pedirAjustesSistema(act, "cambiar el brillo") }
        brillo.alCambiar = { Sistema.ponerBrillo(act, it); pintarAuto() }
        filaBrillo.addView(brillo, LinearLayout.LayoutParams(0, act.dp(52), 1f))
        auto = ImageView(act).apply {
            setImageResource(R.drawable.ic_auto)
            setPadding(act.dp(14), act.dp(14), act.dp(14), act.dp(14))
            contentDescription = "Brillo automático"
            setOnClickListener {
                if (!Sistema.puedeEscribir(act)) {
                    Mosaicos.pedirAjustesSistema(act, "cambiar el brillo")
                } else {
                    Sistema.ponerBrilloAuto(act, !Sistema.brilloAuto(act))
                    pintarAuto()
                }
            }
        }
        filaBrillo.addView(auto, LinearLayout.LayoutParams(act.dp(52), act.dp(52)).apply { marginStart = act.dp(8) })
        contenido.addView(filaBrillo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = act.dp(12)
        })

        // Mosaicos, de dos en dos.
        val activos = Mosaicos.activos(act)
        activos.chunked(2).forEach { par ->
            val fila = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
            par.forEachIndexed { k, m ->
                val v = mosaico(m)
                vistas.add(m to v)
                fila.addView(v, LinearLayout.LayoutParams(0, act.dp(68), 1f).apply { if (k == 1) marginStart = act.dp(10) })
            }
            if (par.size == 1) fila.addView(View(act), LinearLayout.LayoutParams(0, act.dp(68), 1f).apply { marginStart = act.dp(10) })
            contenido.addView(fila, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = act.dp(10)
            })
        }
        if (activos.isEmpty()) {
            contenido.addView(TextView(act).apply {
                text = "Toca el lápiz para elegir los mosaicos"
                setTextColor(col.textoSec)
                gravity = Gravity.CENTER
                setPadding(0, act.dp(24), 0, act.dp(24))
            })
        }

        // Volumen multimedia.
        volumen = Deslizador(R.drawable.ic_volumen)
        volumen.alCambiar = { Sistema.ponerVolumen(act, it) }
        contenido.addView(volumen, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, act.dp(52)).apply { topMargin = act.dp(2) })

        // Asa para cerrar, abajo (también se cierra deslizando hacia arriba en cualquier sitio).
        contenido.addView(View(act).apply {
            background = GradientDrawable().apply {
                setColor(col.textoSec)
                cornerRadius = act.dpf(2f)
            }
            alpha = 0.5f
            setOnClickListener { des().cerrar() }
        }, LinearLayout.LayoutParams(act.dp(36), act.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = act.dp(24)
        })
        refrescar()
    }

    private fun boton(icono: Int, descripcion: String, accion: () -> Unit) = ImageView(act).apply {
        setImageResource(icono)
        setColorFilter(col.texto)
        contentDescription = descripcion
        setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12))
        background = RippleDrawable(ColorStateList.valueOf(col.campo), null, GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFFFFFFF.toInt()) })
        layoutParams = LinearLayout.LayoutParams(act.dp(48), act.dp(48))
        setOnClickListener { accion() }
    }

    private fun mosaico(m: Mosaico): LinearLayout {
        val v = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(act.dp(18), 0, act.dp(12), 0)
            isClickable = true
            setOnClickListener {
                if (Mosaicos.tocar(act, m.id)) des().cerrar(false)
                // Algunos cambios tardan un poco en reflejarse (con Shizuku, el wifi o los datos, más).
                postDelayed({ refrescar() }, 150)
                postDelayed({ refrescar() }, 900)
                postDelayed({ refrescar() }, 2000)
            }
            setOnLongClickListener {
                if (Mosaicos.mantener(act, m.id)) des().cerrar(false)
                true
            }
        }
        v.addView(ImageView(act).apply { setImageDrawable(Mosaicos.dibujo(act, m)) }, LinearLayout.LayoutParams(act.dp(22), act.dp(22)))
        val textos = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(act.dp(14), 0, 0, 0)
        }
        textos.addView(TextView(act).apply {
            text = m.nombre
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        textos.addView(TextView(act).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        v.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return v
    }

    /** Lee el estado de cada mosaico y de los deslizadores (al abrir y tras cada toque). */
    fun refrescar() {
        Mosaicos.iniciar(act, oyente)
        for ((m, v) in vistas) {
            val on = Mosaicos.encendido(act, m.id)
            val activo = on == true
            val fondo = if (activo) col.mosaicoOn else col.mosaicoOff
            val texto = if (activo) col.textoOn else col.textoOff
            v.background = RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF),
                GradientDrawable().apply {
                    setColor(fondo)
                    cornerRadius = act.dpf(24f)
                },
                null,
            )
            (v.getChildAt(0) as ImageView).apply {
                // Apagado: el icono sale tachado (si no se sabe el estado, tal cual).
                val tachar = on == false
                if (tag != tachar) {
                    tag = tachar
                    val d = Mosaicos.dibujo(act, m)
                    setImageDrawable(if (tachar && d != null) IconoTachado(d) else d)
                }
                setColorFilter(texto)
            }
            val textos = v.getChildAt(1) as LinearLayout
            (textos.getChildAt(0) as TextView).setTextColor(texto)
            (textos.getChildAt(1) as TextView).apply {
                text = Mosaicos.subtitulo(act, m.id, on)
                setTextColor(texto)
                alpha = 0.8f
            }
        }
        brillo.valor = Sistema.brillo(act)
        volumen.valor = Sistema.volumen(act)
        pintarAuto()
    }

    private fun pintarAuto() {
        val on = Sistema.brilloAuto(act)
        auto.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (on) col.mosaicoOn else col.mosaicoOff)
        }
        auto.setColorFilter(if (on) col.textoOn else col.texto)
    }

    /** Deslizar a la derecha pasa a las notificaciones (están a la izquierda, como en HyperOS). */
    val lateral = CambioLateral(this, izquierda = false, des)

    override fun onInterceptTouchEvent(ev: MotionEvent) = lateral.interceptar(ev) or arrastre.interceptar(ev)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent) = lateral.tocar(ev) or arrastre.tocar(ev)

    // ------------------------------------------------------------------ deslizador

    /** Barra gruesa y redondeada con el icono dentro, como las de brillo y volumen de un Pixel. */
    private inner class Deslizador(icono: Int) : View(act) {
        init {
            tag = SIN_LATERAL
        }

        var valor = 0.5f
            set(v) {
                field = v.coerceIn(0f, 1f)
                invalidate()
            }
        var alCambiar: (Float) -> Unit = {}
        var alEmpezar: () -> Unit = {}
        private val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()
        private val dibujo: Drawable? = act.getDrawable(icono)?.mutate()

        override fun onDraw(canvas: Canvas) {
            val h = height.toFloat()
            val rad = h / 2
            pincel.color = col.mosaicoOff
            r.set(0f, 0f, width.toFloat(), h)
            canvas.drawRoundRect(r, rad, rad, pincel)
            pincel.color = col.mosaicoOn
            r.set(0f, 0f, h + (width - h) * valor, h)
            canvas.drawRoundRect(r, rad, rad, pincel)
            dibujo?.let {
                val t = act.dp(22)
                val x = act.dp(16)
                val y = ((h - t) / 2).toInt()
                it.setTint(col.textoOn)
                it.setBounds(x, y, x + t, y + t)
                it.draw(canvas)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    alEmpezar()
                    mover(ev.x)
                }
                MotionEvent.ACTION_MOVE -> mover(ev.x)
            }
            return true
        }

        private fun mover(x: Float) {
            val h = height.toFloat()
            valor = (x - h / 2) / (width - h).coerceAtLeast(1f)
            alCambiar(valor)
        }
    }
}
