package com.atajosbotones.app.profundidad

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.Person
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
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
import android.widget.TextView
import com.atajosbotones.app.lanzadera.dp
import com.atajosbotones.app.lanzadera.dpf
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService
import kotlin.math.abs

/** Cómo se ven las notificaciones en la pantalla de bloqueo (preferencias de [Profundidad]). */
object NotifBloqueo {
    const val PILA = 0
    const val LISTA = 1
    const val NUMERO = 2
    const val NINGUNA = 3
    val NOMBRES = listOf("Apiladas", "Lista", "Número", "Ninguna")

    private fun sp(c: Context) = c.getSharedPreferences("profundidad", Context.MODE_PRIVATE)
    fun modo(c: Context) = sp(c).getInt("notif_modo", PILA)
    fun ponerModo(c: Context, m: Int) = sp(c).edit().putInt("notif_modo", m).apply()

    /**
     * Cuándo se ve lo que dicen (si no, solo la app y «Notificación»), como «Mostrar previsualizaciones» de iOS:
     * siempre, al reconocer la cara o la huella (el móvil está desbloqueado aunque siga la pantalla de bloqueo) o nunca.
     */
    const val SIEMPRE = 0
    const val AL_RECONOCER = 1
    const val NUNCA = 2
    val NOMBRES_CONTENIDO = listOf("Siempre", "Al reconocerte", "Nunca")
    fun contenido(c: Context) = sp(c).let {
        if (it.contains("notif_ver")) it.getInt("notif_ver", AL_RECONOCER)
        else if (!it.getBoolean("notif_contenido", true)) NUNCA else AL_RECONOCER
    }
    fun ponerContenido(c: Context, v: Int) = sp(c).edit().putInt("notif_ver", v).apply()
}

/**
 * Las notificaciones en la pantalla de bloqueo con efecto profundidad, como en iOS: abajo, encima de los
 * botones, apiladas (se ve la última y detrás asoman las demás); al tocar la pila se despliegan en una lista.
 * Tocar una pide desbloquear y la abre; deslizarla a un lado la quita. Las lee el lector de notificaciones de
 * Shh (el mismo que el panel de notificaciones de la pantalla de inicio).
 *
 * Se respetan las que las apps marcan como secretas en la pantalla de bloqueo y las que se han ocultado en el
 * panel de la pantalla de inicio; no salen las fijas (descargas, música, servicios).
 */
@SuppressLint("ViewConstructor")
class PilaNotificaciones(
    private val act: BloqueoProfundidadActivity,
    /** Pide desbloquear y, hecho, ejecuta lo que se le pasa. */
    private val desbloquear: ((() -> Unit)?) -> Unit,
) : FrameLayout(act) {

    private var desplegada = false
    private val oscuro = (act.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val fondoTarjeta = if (oscuro) 0xD91C1C1E.toInt() else 0xD9F2F2F7.toInt()
    private val texto = if (oscuro) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    private val textoSec = if (oscuro) 0x99FFFFFF.toInt() else 0x99000000.toInt()
    private val iconos = HashMap<String, Drawable?>()
    private val nombres = HashMap<String, String>()

    private val scroll = ScrollView(act).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isFillViewport = false
    }
    private val lista = LinearLayout(act).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.BOTTOM
    }

    private val oyente: () -> Unit = { post { refrescar() } }

    /** Alto máximo (lo pone la pantalla de bloqueo): más alto, la lista se desplaza. */
    var maxAlto = Int.MAX_VALUE

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val alto = MeasureSpec.getSize(hSpec)
        super.onMeasure(wSpec, MeasureSpec.makeMeasureSpec(minOf(maxAlto, if (alto > 0) alto else maxAlto), MeasureSpec.AT_MOST))
    }

    private val km = act.getSystemService(android.app.KeyguardManager::class.java)
    private val pantalla = act.getSystemService(android.os.PowerManager::class.java)

    /** El móvil te ha reconocido (cara, huella o en los segundos de gracia tras apagar la pantalla). */
    private fun reconocido() = km?.isDeviceLocked == false
    private var mostrandoContenido: Boolean? = null

    private fun verContenido() = when (NotifBloqueo.contenido(act)) {
        NotifBloqueo.SIEMPRE -> true
        NotifBloqueo.NUNCA -> false
        else -> reconocido()
    }

    /**
     * Android no avisa cuando la cara te reconoce sin quitar el bloqueo: mientras la pantalla está encendida y hay
     * notificaciones, se mira dos veces por segundo (es una llamada barata) y se repinta solo si cambia.
     */
    private val vigilar = object : Runnable {
        override fun run() {
            // Con la pantalla apagada se para; al encenderla la pantalla de bloqueo llama a refrescar(), que la reanuda.
            // Sin notificaciones tampoco: al llegar una, refrescar() la reanuda.
            if (pantalla?.isInteractive == false || visibility != View.VISIBLE ||
                NotifBloqueo.contenido(act) != NotifBloqueo.AL_RECONOCER
            ) return
            if (verContenido() != mostrandoContenido) refrescar() else postDelayed(this, 500)
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        scroll.addView(lista, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        refrescar()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        FiltroNotificacionesService.oyentes.add(oyente)
        refrescar()
    }

    override fun onDetachedFromWindow() {
        FiltroNotificacionesService.oyentes.remove(oyente)
        removeCallbacks(vigilar)
        super.onDetachedFromWindow()
    }


    /** Fuera de las tarjetas, los toques siguen a la pantalla de bloqueo (deslizar para desbloquear…). */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && !sobreAlgo(ev.x, ev.y)) return false
        return super.dispatchTouchEvent(ev)
    }

    private fun sobreAlgo(x: Float, y: Float): Boolean {
        val dentro = IntArray(2)
        val raiz = IntArray(2)
        getLocationOnScreen(raiz)
        for (i in 0 until lista.childCount) {
            val v = lista.getChildAt(i)
            v.getLocationOnScreen(dentro)
            val l = dentro[0] - raiz[0]
            val t = dentro[1] - raiz[1]
            if (x >= l && x < l + v.width && y >= t && y < t + v.height + v.paddingBottom) return true
        }
        return false
    }

    // ------------------------------------------------------------------ qué notificaciones

    private fun visibles(): List<StatusBarNotification> {
        val todas = FiltroNotificacionesService.activas()
        val ranking = try {
            FiltroNotificacionesService.instancia?.currentRanking
        } catch (_: Exception) {
            null
        }
        val conHijas = todas.filter { !esResumen(it) }.mapNotNull { it.groupKey }.toSet()
        val escondidas = com.atajosbotones.app.lanzadera.Ajustes.notifOcultas(act)
        return todas
            .filter {
                it.packageName != act.packageName && !it.isOngoing &&
                    // La música sale en su propio reproductor, encima.
                    !it.notification.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)
            }
            .filter { it.notification.flags and Notification.FLAG_FOREGROUND_SERVICE == 0 }
            .filter { it.packageName !in escondidas && "${it.packageName}|${it.notification.channelId}" !in escondidas }
            .filter { !(esResumen(it) && it.groupKey in conHijas) }
            .filter { secreta(it, ranking) != Notification.VISIBILITY_SECRET }
            .filter { titulo(it).isNotEmpty() || cuerpo(it).isNotEmpty() }
            .sortedByDescending { cuando(it) }
    }

    /** La visibilidad en la pantalla de bloqueo: la del canal (si el usuario la ha cambiado) o la de la app. */
    private fun secreta(s: StatusBarNotification, ranking: NotificationListenerService.RankingMap?): Int {
        try {
            val r = NotificationListenerService.Ranking()
            if (ranking?.getRanking(s.key, r) == true) {
                // -1000: el canal no cambia la visibilidad (NotificationManager.VISIBILITY_NO_OVERRIDE, oculta en el SDK).
                val o = r.channel?.lockscreenVisibility ?: -1000
                if (o != -1000) return o
            }
        } catch (_: Exception) {
        }
        return s.notification.visibility
    }

    private fun esResumen(s: StatusBarNotification) = s.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
    private fun cuando(s: StatusBarNotification) = s.notification.`when`.takeIf { it > 0 } ?: s.postTime

    private fun titulo(s: StatusBarNotification): String {
        val e = s.notification.extras
        return (e.getCharSequence(Notification.EXTRA_TITLE_BIG) ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim() ?: ""
    }

    @Suppress("DEPRECATION")
    private fun cuerpo(s: StatusBarNotification): String {
        val e = s.notification.extras
        e.getParcelableArray(Notification.EXTRA_MESSAGES)?.let { arr ->
            val t = titulo(s)
            val l = arr.mapNotNull { it as? Bundle }.mapNotNull { b ->
                val x = b.getCharSequence("text")?.toString()?.trim().orEmpty()
                if (x.isEmpty()) return@mapNotNull null
                val quien = (b.getCharSequence("sender") ?: (b.getParcelable("sender_person") as? Person)?.name)?.toString()?.trim().orEmpty()
                if (quien.isEmpty() || quien == t) x else "$quien: $x"
            }
            if (l.isNotEmpty()) return l.takeLast(3).joinToString("\n")
        }
        val lineas = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!lineas.isNullOrEmpty()) return lineas.joinToString("\n") { it.toString() }.trim()
        return (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim() ?: ""
    }

    private fun nombreApp(p: String) = nombres.getOrPut(p) {
        try {
            act.packageManager.getApplicationLabel(act.packageManager.getApplicationInfo(p, 0)).toString()
        } catch (_: Exception) {
            p
        }
    }

    private fun icono(p: String) = iconos.getOrPut(p) {
        try {
            act.packageManager.getApplicationIcon(p)
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ pintar

    fun refrescar() {
        lista.removeAllViews()
        mostrandoContenido = verContenido()
        removeCallbacks(vigilar)
        if (isAttachedToWindow) postDelayed(vigilar, 500)
        val modo = NotifBloqueo.modo(act)
        val ns = if (modo == NotifBloqueo.NINGUNA) emptyList() else visibles()
        visibility = if (ns.isEmpty()) View.GONE else View.VISIBLE
        if (ns.isEmpty()) {
            desplegada = false
            return
        }
        val abierta = desplegada || modo == NotifBloqueo.LISTA || ns.size == 1
        if (abierta) {
            if (modo != NotifBloqueo.LISTA && ns.size > 1) {
                lista.addView(cabecera("Mostrar menos") {
                    desplegada = false
                    refrescar()
                }, separada(8))
            }
            // La más nueva arriba; si no caben, la lista se desplaza.
            ns.forEach { lista.addView(tarjeta(it), separada(8)) }
            post { scroll.scrollTo(0, 0) }
        } else if (modo == NotifBloqueo.NUMERO) {
            lista.addView(pildora(if (ns.size == 1) "1 notificación" else "${ns.size} notificaciones"), LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { gravity = Gravity.CENTER_HORIZONTAL })
        } else {
            lista.addView(pila(ns))
        }
    }

    private fun separada(abajo: Int) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = act.dp(abajo) }

    private fun cabecera(texto: String, alTocar: () -> Unit) = TextView(act).apply {
        text = texto
        setTextColor(0xFFFFFFFF.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setShadowLayer(act.dpf(3f), 0f, act.dpf(1f), 0x80000000.toInt())
        gravity = Gravity.END
        setPadding(act.dp(12), act.dp(6), act.dp(12), act.dp(6))
        setOnClickListener { alTocar() }
    }

    private fun pildora(rotulo: String) = TextView(act).apply {
        text = rotulo
        setTextColor(texto)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(act.dp(20), act.dp(10), act.dp(20), act.dp(10))
        background = GradientDrawable().apply {
            setColor(fondoTarjeta)
            cornerRadius = act.dpf(22f)
        }
        setOnClickListener {
            desplegada = true
            refrescar()
        }
    }

    /** La última notificación y, detrás, asomando, dos más estrechas (como la pila de iOS). */
    private fun pila(ns: List<StatusBarNotification>): View {
        val caja = FrameLayout(act).apply { clipChildren = false }
        val detras = minOf(2, ns.size - 1)
        for (k in detras downTo 1) {
            caja.addView(View(act).apply {
                background = GradientDrawable().apply {
                    setColor(fondoTarjeta)
                    cornerRadius = act.dpf(22f)
                }
                alpha = if (k == 1) 0.85f else 0.65f
            }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, act.dp(40), Gravity.BOTTOM).apply {
                val m = act.dp(12 * k)
                setMargins(m, 0, m, -act.dp(7 * k))
            })
        }
        val primera = tarjeta(ns[0], mas = ns.size - 1) {
            desplegada = true
            refrescar()
        }
        caja.addView(primera, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        caja.setPadding(0, 0, 0, act.dp(7 * detras))
        caja.clipToPadding = false
        return caja
    }

    /** [alTocar] null: tocarla la abre (pide desbloquear). */
    private fun tarjeta(sbn: StatusBarNotification, mas: Int = 0, alTocar: (() -> Unit)? = null): View {
        val conContenido = mostrandoContenido ?: verContenido()
        val f = Tarjeta(sbn).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(act.dp(14), act.dp(12), act.dp(14), act.dp(12))
            background = GradientDrawable().apply {
                setColor(fondoTarjeta)
                cornerRadius = act.dpf(22f)
            }
            isClickable = true
            setOnClickListener { if (alTocar != null) alTocar() else abrir(sbn) }
        }
        f.addView(ImageView(act).apply {
            setImageDrawable(icono(sbn.packageName))
        }, LinearLayout.LayoutParams(act.dp(38), act.dp(38)).apply { marginEnd = act.dp(12) })
        val col = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val arriba = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val t = if (conContenido) titulo(sbn).ifEmpty { nombreApp(sbn.packageName) } else nombreApp(sbn.packageName)
        arriba.addView(TextView(act).apply {
            text = t
            setTextColor(texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        arriba.addView(TextView(act).apply {
            text = hace(cuando(sbn))
            setTextColor(textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(act.dp(8), 0, 0, 0)
        })
        col.addView(arriba)
        val c = if (conContenido) cuerpo(sbn) else "Notificación"
        if (c.isNotEmpty()) col.addView(TextView(act).apply {
            text = c
            setTextColor(texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = if (alTocar != null) 2 else 4
            ellipsize = TextUtils.TruncateAt.END
        })
        if (mas > 0) col.addView(TextView(act).apply {
            text = if (mas == 1) "1 notificación más" else "$mas notificaciones más"
            setTextColor(textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, act.dp(2), 0, 0)
        })
        f.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return f
    }

    private fun hace(t: Long): String {
        val d = System.currentTimeMillis() - t
        return if (d < 60_000) "ahora" else DateUtils.getRelativeTimeSpanString(
            t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }

    /** Pide desbloquear y abre la notificación (como tocarla en el panel). */
    private fun abrir(sbn: StatusBarNotification) {
        desbloquear {
            val pi = sbn.notification.contentIntent
            try {
                if (pi != null) {
                    val opciones: Bundle? = if (Build.VERSION.SDK_INT >= 34) {
                        ActivityOptions.makeBasic()
                            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                            .toBundle()
                    } else {
                        null
                    }
                    pi.send(act, 0, null, null, null, null, opciones)
                } else {
                    act.packageManager.getLaunchIntentForPackage(sbn.packageName)?.let {
                        act.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            } catch (_: Exception) {
            }
            if (sbn.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) FiltroNotificacionesService.descartar(sbn.key)
        }
    }

    /** Una tarjeta que se quita deslizándola a un lado (si la app deja quitarla). */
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
                            .withEndAction {
                                FiltroNotificacionesService.descartar(sbn.key)
                                postDelayed({ refrescar() }, 150)
                            }.start()
                    } else {
                        animate().translationX(0f).alpha(1f).setDuration(150).start()
                    }
                }
            }
        }
    }
}
