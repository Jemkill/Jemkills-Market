package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import com.atajosbotones.app.R
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService
import kotlin.math.abs

/**
 * Las notificaciones con el aspecto de Catapult (mismos colores y tarjetas que el centro de control). Se
 * abre deslizando hacia abajo por la mitad izquierda, como en HyperOS (la derecha es el centro de control).
 * Las lee el lector de notificaciones de Shh (`FiltroNotificacionesService`), que ya tiene el permiso.
 * Tocar una la abre; deslizarla a un lado la quita (si se puede quitar).
 */
@SuppressLint("ViewConstructor")
class PanelNotificaciones(private val act: InicioActivity) : FrameLayout(act) {

    private var col = Colores(act)
    private val scroll = ScrollView(act).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        clipToPadding = false
    }
    private val contenido = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val lista = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val iconos = HashMap<String, Drawable?>()

    val arrastre = Arrastre(
        act,
        puedeEmpezar = { dy -> dy < 0 && !scroll.canScrollVertically(1) },
        empezar = { act.desNotif.empezar() },
        mover = { act.desNotif.mover(it) },
        soltar = { act.desNotif.soltar(it) },
    )

    init {
        scroll.addView(contenido)
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        FiltroNotificacionesService.alCambiar = { post { if (act.desNotif.abierto) refrescar() } }
        construir()
    }

    fun aplicarInsets(arriba: Int, abajo: Int) {
        contenido.setPadding(act.dp(16), arriba + act.dp(12), act.dp(16), abajo + act.dp(24))
    }

    fun construir() {
        col = Colores(act)
        setBackgroundColor(col.panel)
        contenido.removeAllViews()

        // Cabecera como la del centro de control: hora y fecha, borrar todo y ajustes.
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
        tiempo.addView(TextView(act).apply {
            text = "Notificaciones"
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        cabecera.addView(tiempo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        cabecera.addView(boton(R.drawable.ic_papelera, "Borrar todas") {
            FiltroNotificacionesService.descartarTodas()
            postDelayed({ refrescar() }, 250)
        })
        cabecera.addView(boton(R.drawable.ic_ajustes, "Ajustes de notificaciones") {
            // «android.settings.NOTIFICATION_SETTINGS» no es pública en el SDK, pero existe en los móviles.
            abrir(Intent("android.settings.NOTIFICATION_SETTINGS").takeIf { it.resolveActivity(act.packageManager) != null }
                ?: Intent(Settings.ACTION_SETTINGS))
        })
        contenido.addView(cabecera)
        contenido.addView(lista)

        // Asa para cerrar, como en el centro de control.
        contenido.addView(View(act).apply {
            background = GradientDrawable().apply {
                setColor(col.textoSec)
                cornerRadius = act.dpf(2f)
            }
            alpha = 0.5f
            setOnClickListener { act.desNotif.cerrar() }
        }, LinearLayout.LayoutParams(act.dp(36), act.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = act.dp(24)
        })
        refrescar()
    }

    /** Vuelve a leer las notificaciones (al abrir y cada vez que llega o se va una). */
    fun refrescar() {
        lista.removeAllViews()
        if (FiltroNotificacionesService.instancia == null) {
            lista.addView(aviso("Catapult no tiene acceso a las notificaciones. Tócalo para dárselo.") {
                abrir(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            })
            return
        }
        val todas = FiltroNotificacionesService.activas()
        // Fuera los resúmenes de grupo que tienen sus notificaciones sueltas, y las que no dicen nada.
        val conHijas = todas.filter { !esResumen(it) }.mapNotNull { it.groupKey }.toSet()
        val visibles = todas
            .filter { !(esResumen(it) && it.groupKey in conHijas) }
            .filter { titulo(it).isNotEmpty() || texto(it).isNotEmpty() }
            .sortedWith(compareBy<StatusBarNotification> { it.isOngoing }.thenByDescending { it.notification.`when`.takeIf { w -> w > 0 } ?: it.postTime })
        if (visibles.isEmpty()) {
            lista.addView(TextView(act).apply {
                text = "Sin notificaciones"
                setTextColor(col.textoSec)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                setPadding(0, act.dp(48), 0, act.dp(48))
            })
            return
        }
        for (sbn in visibles) lista.addView(tarjeta(sbn), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = act.dp(8)
        })
    }

    private fun esResumen(s: StatusBarNotification) = s.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun titulo(s: StatusBarNotification): String {
        val e = s.notification.extras
        return (e.getCharSequence(Notification.EXTRA_TITLE_BIG) ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim() ?: ""
    }

    private fun texto(s: StatusBarNotification): String {
        val e = s.notification.extras
        val lineas = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!lineas.isNullOrEmpty()) return lineas.joinToString("\n") { it.toString() }.trim()
        return (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim() ?: ""
    }

    private fun nombreApp(paquete: String): String = try {
        act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(paquete, 0)).toString()
    } catch (_: Exception) {
        paquete
    }

    private fun icono(paquete: String): Drawable? = iconos.getOrPut(paquete) {
        try {
            act.packageManager.getApplicationIcon(paquete)
        } catch (_: Exception) {
            null
        }
    }

    private fun tarjeta(sbn: StatusBarNotification): View {
        val n = sbn.notification
        val fila = Tarjeta(sbn).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(act.dp(16), act.dp(14), act.dp(16), act.dp(14))
            background = RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF),
                GradientDrawable().apply {
                    setColor(col.mosaicoOff)
                    cornerRadius = act.dpf(24f)
                },
                null,
            )
            isClickable = true
            setOnClickListener { abrirNotificacion(sbn) }
        }
        fila.addView(ImageView(act).apply { setImageDrawable(icono(sbn.packageName)) }, LinearLayout.LayoutParams(act.dp(36), act.dp(36)).apply {
            marginEnd = act.dp(14)
            topMargin = act.dp(2)
        })
        val textos = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val cuando = n.`when`.takeIf { it > 0 } ?: sbn.postTime
        val hace = DateUtils.getRelativeTimeSpanString(cuando, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
        textos.addView(TextView(act).apply {
            text = nombreApp(sbn.packageName) + " · " + hace
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val t = titulo(sbn)
        if (t.isNotEmpty()) textos.addView(TextView(act).apply {
            text = t
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, act.dp(2), 0, 0)
        })
        val x = texto(sbn)
        if (x.isNotEmpty()) textos.addView(TextView(act).apply {
            text = x
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, act.dp(2), 0, 0)
        })
        fila.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return fila
    }

    private fun abrirNotificacion(sbn: StatusBarNotification) {
        val pi = sbn.notification.contentIntent
        if (pi != null) {
            try {
                // Desde Android 14 hay que decir que la app (que está delante) deja abrir la pantalla.
                val opciones: Bundle? = if (Build.VERSION.SDK_INT >= 34) {
                    ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                        .toBundle()
                } else {
                    null
                }
                pi.send(act, 0, null, null, null, null, opciones)
            } catch (_: Exception) {
            }
        } else {
            act.packageManager.getLaunchIntentForPackage(sbn.packageName)?.let { abrir(it) }
        }
        if (sbn.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) FiltroNotificacionesService.descartar(sbn.key)
        act.desNotif.cerrar(false)
    }

    private fun abrir(i: Intent) {
        try {
            act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            act.desNotif.cerrar(false)
        } catch (_: Exception) {
        }
    }

    private fun aviso(texto: String, accion: () -> Unit) = TextView(act).apply {
        text = texto
        setTextColor(col.texto)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setPadding(act.dp(18), act.dp(16), act.dp(18), act.dp(16))
        background = GradientDrawable().apply {
            setColor(col.mosaicoOff)
            cornerRadius = act.dpf(24f)
        }
        setOnClickListener { accion() }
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

    override fun onInterceptTouchEvent(ev: MotionEvent) = arrastre.interceptar(ev)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent) = arrastre.tocar(ev)

    /** Una tarjeta que se quita deslizándola a un lado (si la notificación se puede quitar). */
    @SuppressLint("ViewConstructor")
    private inner class Tarjeta(private val sbn: StatusBarNotification) : LinearLayout(act) {
        private val umbral = ViewConfiguration.get(act).scaledTouchSlop
        private var x0 = 0f
        private var y0 = 0f
        private var lateral = false

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            seguir(ev)
            return lateral
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            seguir(ev)
            return if (lateral) true else super.onTouchEvent(ev)
        }

        private fun seguir(ev: MotionEvent) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.rawX
                    y0 = ev.rawY
                    lateral = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - x0
                    if (!lateral && sbn.isClearable && abs(dx) > umbral && abs(dx) > abs(ev.rawY - y0) * 1.5f) {
                        lateral = true
                        isPressed = false
                        cancelLongPress()
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (lateral) {
                        translationX = dx
                        alpha = (1f - abs(dx) / width.coerceAtLeast(1)).coerceIn(0.2f, 1f)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (lateral) {
                    lateral = false
                    val dx = ev.rawX - x0
                    if (ev.actionMasked == MotionEvent.ACTION_UP && abs(dx) > width * 0.35f) {
                        animate().translationX(if (dx > 0) width.toFloat() else -width.toFloat()).alpha(0f).setDuration(150)
                            .withEndAction { FiltroNotificacionesService.descartar(sbn.key) }.start()
                    } else {
                        animate().translationX(0f).alpha(1f).setDuration(150).start()
                    }
                }
            }
        }
    }
}
