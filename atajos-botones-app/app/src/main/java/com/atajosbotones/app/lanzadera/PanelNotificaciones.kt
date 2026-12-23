package com.atajosbotones.app.lanzadera

import com.atajosbotones.app.logica.mantenerPulsado
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.Notification
import android.app.Person
import android.app.RemoteInput
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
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
class PanelNotificaciones(private val act: Activity, private val des: () -> Deslizable) : FrameLayout(act) {

    private var col = Colores(act)
    private val scroll = ScrollView(act).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        clipToPadding = false
    }
    private val contenido = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val lista = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
    private val iconos = HashMap<String, Drawable?>()

    /** Apps cuyo grupo de notificaciones está desplegado. */
    private val desplegadas = HashSet<String>()

    /** Hueco al final de la lista mientras se escribe una respuesta, para que el teclado no tape la tarjeta. */
    private val holgura = View(act)

    /** Hay una respuesta a medio escribir: las notificaciones que lleguen no repintan (se borraría). */
    private var escribiendo = false

    val arrastre = Arrastre(
        act,
        puedeEmpezar = { dy -> dy < 0 && !scroll.canScrollVertically(1) },
        empezar = { des().empezar() },
        mover = { des().mover(it) },
        soltar = { des().soltar(it) },
    )

    init {
        scroll.addView(contenido)
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        construir()
    }

    /** Llegan o se quitan notificaciones: con el panel abierto, se repinta. */
    private val oyente: () -> Unit = { post { if (des().abierto && !escribiendo) refrescar() } }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        FiltroNotificacionesService.oyentes.add(oyente)
    }

    override fun onDetachedFromWindow() {
        FiltroNotificacionesService.oyentes.remove(oyente)
        super.onDetachedFromWindow()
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
            setOnClickListener { des().cerrar() }
        }, LinearLayout.LayoutParams(act.dp(36), act.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = act.dp(24)
        })
        refrescar()
    }

    /** Vuelve a leer las notificaciones (al abrir y cada vez que llega o se va una). */
    fun refrescar() {
        escribiendo = false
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
        val escondidas = Ajustes.notifOcultas(act)
        val visibles = todas
            .filter { it.packageName !in escondidas && "${it.packageName}|${it.notification.channelId}" !in escondidas }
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
        // Lo que está sonando, arriba y con sus botones.
        val musica = visibles.firstOrNull { token(it) != null }
        if (musica != null) lista.addView(tarjetaMusica(musica), separada())
        // Agrupadas por app: plegadas se ve la última y «N más»; desplegadas, todas.
        val grupos = LinkedHashMap<String, MutableList<StatusBarNotification>>()
        for (n in visibles) if (n !== musica) grupos.getOrPut(n.packageName) { mutableListOf() }.add(n)
        for ((paquete, ns) in grupos) {
            val abierta = paquete in desplegadas
            if (ns.size == 1) {
                lista.addView(tarjeta(ns[0]), separada())
            } else if (!abierta) {
                lista.addView(tarjeta(ns[0], mas = ns.size - 1), separada())
            } else {
                ns.forEachIndexed { i, n -> lista.addView(tarjeta(n), separada(if (i == ns.size - 1) 8 else 3)) }
                lista.addView(enlace("Mostrar menos de ${nombreApp(paquete)}") {
                    desplegadas.remove(paquete)
                    refrescar()
                }, separada())
            }
        }
        holgura.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0)
        lista.addView(holgura)
    }

    /**
     * Mantener pulsada una notificación: esconderla en este panel (toda la app o solo las de su tipo, su
     * canal). Sirve para las fijas que no se pueden quitar, como las de Mi Connect. Se vuelven a mostrar en
     * Ajustes de la pantalla de inicio › «Notificaciones ocultas».
     */
    private fun menuOcultar(sbn: StatusBarNotification) {
        val app = nombreApp(sbn.packageName)
        val canal = sbn.notification.channelId
        val ejemplo = titulo(sbn).ifEmpty { texto(sbn) }.take(40)
        val opciones = mutableListOf<Pair<String, () -> Unit>>()
        if (canal != null) {
            opciones += "Ocultar las de este tipo" + (if (ejemplo.isNotEmpty()) " («$ejemplo»)" else "") to {
                Ajustes.ocultarNotif(act, "${sbn.packageName}|$canal", true)
            }
        }
        opciones += "Ocultar todas las de $app" to { Ajustes.ocultarNotif(act, sbn.packageName, true) }
        opciones += "Ajustes de notificaciones de $app" to {
            abrir(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, sbn.packageName),
            )
        }
        android.app.AlertDialog.Builder(act)
            .setTitle(app)
            .setItems(opciones.map { it.first }.toTypedArray()) { _, i ->
                opciones[i].second()
                refrescar()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun separada(abajo: Int = 8) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = act.dp(abajo) }

    private fun enlace(texto: String, accion: () -> Unit) = TextView(act).apply {
        text = texto
        setTextColor(col.mosaicoOn)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setPadding(act.dp(12), act.dp(8), act.dp(12), act.dp(8))
        setOnClickListener { accion() }
    }

    private fun esResumen(s: StatusBarNotification) = s.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun titulo(s: StatusBarNotification): String {
        val e = s.notification.extras
        return (e.getCharSequence(Notification.EXTRA_TITLE_BIG) ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim() ?: ""
    }

    /** Los últimos mensajes de un chat (MessagingStyle), con quién lo dice si no es el título del chat. */
    @Suppress("DEPRECATION")
    private fun mensajes(s: StatusBarNotification): String? {
        val arr = s.notification.extras.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val t = titulo(s)
        val lineas = arr.mapNotNull { it as? Bundle }.mapNotNull { b ->
            val texto = b.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (texto.isEmpty()) return@mapNotNull null
            val quien = (b.getCharSequence("sender") ?: (b.getParcelable("sender_person") as? Person)?.name)?.toString()?.trim().orEmpty()
            if (quien.isEmpty() || quien == t) texto else "$quien: $texto"
        }
        return lineas.takeLast(4).joinToString("\n").ifEmpty { null }
    }

    private fun texto(s: StatusBarNotification): String {
        mensajes(s)?.let { return it }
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

    private fun tarjeta(sbn: StatusBarNotification, mas: Int = 0): View {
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
            mantenerPulsado {
                menuOcultar(sbn)
                true
            }
        }
        fila.addView(ImageView(act).apply { setImageDrawable(icono(sbn.packageName)) }, LinearLayout.LayoutParams(act.dp(36), act.dp(36)).apply {
            marginEnd = act.dp(14)
            topMargin = act.dp(2)
        })
        val textos = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val cuando = n.`when`.takeIf { it > 0 } ?: sbn.postTime
        val hace = DateUtils.getRelativeTimeSpanString(cuando, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
        textos.addView(TextView(act).apply {
            text = nombreApp(sbn.packageName) + " · " + hace + if (mas > 0) " · +$mas" else ""
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val oculto = TrasDesbloquear.ocultarContenido(act)
        val t = if (oculto) "" else titulo(sbn)
        if (t.isNotEmpty()) textos.addView(TextView(act).apply {
            text = t
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, act.dp(2), 0, 0)
        })
        val x = if (oculto) "Desbloquea para ver el contenido" else texto(sbn)
        if (x.isNotEmpty()) textos.addView(TextView(act).apply {
            text = x
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, act.dp(2), 0, 0)
        })
        if (!oculto) acciones(sbn, textos)
        if (mas > 0) textos.addView(TextView(act).apply {
            text = if (mas == 1) "1 más · Toca aquí para verla" else "$mas más · Toca aquí para verlas"
            setTextColor(col.mosaicoOn)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, act.dp(8), 0, act.dp(2))
            setOnClickListener {
                desplegadas.add(sbn.packageName)
                refrescar()
            }
        })
        fila.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return fila
    }

    // ------------------------------------------------------------------ acciones y respuesta rápida

    /** Los botones de la notificación (hasta 3). Los que piden texto («Responder») abren un campo aquí mismo. */
    private fun acciones(sbn: StatusBarNotification, dentro: LinearLayout) {
        val lista = sbn.notification.actions?.filter { it.title != null && it.actionIntent != null }?.take(3).orEmpty()
        if (lista.isEmpty()) return
        val fila = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, act.dp(10), 0, 0)
        }
        for (a in lista) {
            val pide = a.remoteInputs?.firstOrNull { it.allowFreeFormInput }
            fila.addView(TextView(act).apply {
                text = a.title
                setTextColor(col.texto)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(act.dp(14), act.dp(7), act.dp(14), act.dp(7))
                background = RippleDrawable(
                    ColorStateList.valueOf(0x33FFFFFF),
                    GradientDrawable().apply { setColor(tinte()); cornerRadius = act.dpf(16f) },
                    null,
                )
                setOnClickListener {
                    if (pide != null) responder(sbn, a, dentro) else lanzar(a.actionIntent, null)
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = act.dp(8)
            })
        }
        dentro.addView(fila)
    }

    /** Campo para escribir la respuesta debajo de la tarjeta; enviar la manda a la app como su «Responder». */
    private fun responder(sbn: StatusBarNotification, a: Notification.Action, dentro: LinearLayout) {
        if (dentro.findViewWithTag<View>("respuesta") != null) return
        val fila = LinearLayout(act).apply {
            tag = "respuesta"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(act.dp(14), 0, act.dp(4), 0)
            background = GradientDrawable().apply { setColor(tinte()); cornerRadius = act.dpf(22f) }
        }
        val campo = EditText(act).apply {
            hint = a.remoteInputs.firstOrNull { it.allowFreeFormInput }?.label ?: "Escribe una respuesta"
            setTextColor(col.texto)
            setHintTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 4
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        val enviar = {
            val texto = campo.text.toString().trim()
            if (texto.isNotEmpty()) {
                val datos = Bundle()
                for (ri in a.remoteInputs) if (ri.allowFreeFormInput) datos.putCharSequence(ri.resultKey, texto)
                val intent = Intent()
                RemoteInput.addResultsToIntent(a.remoteInputs, intent, datos)
                if (lanzar(a.actionIntent, intent, cerrar = false)) Toast.makeText(act, "Enviado", Toast.LENGTH_SHORT).show()
                teclado(campo, false)
                dentro.removeView(fila)
                holgura.layoutParams = holgura.layoutParams.apply { height = 0 }
                escribiendo = false
                postDelayed({ if (!escribiendo && des().abierto) refrescar() }, 800)
            }
        }
        campo.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { enviar(); true } else false }
        fila.addView(campo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        fila.addView(ImageView(act).apply {
            setImageResource(R.drawable.ic_enviar)
            setColorFilter(col.mosaicoOn)
            contentDescription = "Enviar"
            setPadding(act.dp(10), act.dp(10), act.dp(10), act.dp(10))
            setOnClickListener { enviar() }
        }, LinearLayout.LayoutParams(act.dp(44), act.dp(44)))
        dentro.addView(fila, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = act.dp(10)
        })
        // Hueco al final y la tarjeta arriba, para que el teclado no la tape.
        holgura.layoutParams = holgura.layoutParams.apply { height = resources.displayMetrics.heightPixels / 2 }
        holgura.requestLayout()
        escribiendo = true
        campo.requestFocus()
        teclado(campo, true)
        scroll.postDelayed({
            var y = 0
            var v: View? = dentro
            while (v != null && v !== contenido) {
                y += v.top
                v = v.parent as? View
            }
            scroll.smoothScrollTo(0, (y - act.dp(96)).coerceAtLeast(0))
        }, 250)
    }

    /** Fondo de botones y campos dentro de una tarjeta: el color de acento suave (el de los campos es el de la tarjeta). */
    private fun tinte() = (col.mosaicoOn and 0x00FFFFFF) or 0x38000000

    private fun teclado(v: View, mostrar: Boolean) {
        val imm = act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (mostrar) v.post { imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT) } else imm.hideSoftInputFromWindow(v.windowToken, 0)
    }

    /** Lanza un PendingIntent de una notificación (permitiendo abrir pantallas, como hace el sistema). */
    private fun lanzar(pi: android.app.PendingIntent, datos: Intent?, cerrar: Boolean = true): Boolean = try {
        val opciones: Bundle? = if (Build.VERSION.SDK_INT >= 34) {
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                .toBundle()
        } else {
            null
        }
        if (TrasDesbloquear.bloqueado(act)) {
            TrasDesbloquear.hacer(act) {
                try {
                    pi.send(act, 0, datos, null, null, null, opciones)
                } catch (_: Exception) {
                }
            }
        } else {
            pi.send(act, 0, datos, null, null, null, opciones)
        }
        if (cerrar) postDelayed({ refrescar() }, 400)
        true
    } catch (_: Exception) {
        false
    }

    // ------------------------------------------------------------------ música

    @Suppress("DEPRECATION")
    private fun token(s: StatusBarNotification): MediaSession.Token? =
        s.notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token

    /** Lo que está sonando: carátula, título, artista y anterior / reproducir-pausa / siguiente. */
    private fun tarjetaMusica(sbn: StatusBarNotification): View {
        val mc = try {
            MediaController(act, token(sbn)!!)
        } catch (_: Exception) {
            return tarjeta(sbn)
        }
        val md = mc.metadata
        val titulo = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: titulo(sbn)
        val artista = (md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))
            ?.takeIf { it.isNotBlank() } ?: texto(sbn)
        val portada: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val sonando = mc.playbackState?.state == PlaybackState.STATE_PLAYING ||
            mc.playbackState?.state == PlaybackState.STATE_BUFFERING

        val caja = Tarjeta(sbn).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(act.dp(16), act.dp(14), act.dp(16), act.dp(10))
            background = RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF),
                GradientDrawable().apply { setColor(col.mosaicoOff); cornerRadius = act.dpf(24f) },
                null,
            )
            isClickable = true
            setOnClickListener { abrirNotificacion(sbn) }
        }
        val arriba = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        arriba.addView(ImageView(act).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { setColor(col.campo); cornerRadius = act.dpf(14f) }
            clipToOutline = true
            when {
                portada != null -> setImageBitmap(portada)
                sbn.notification.getLargeIcon() != null -> setImageIcon(sbn.notification.getLargeIcon())
                else -> {
                    setImageDrawable(icono(sbn.packageName))
                    setPadding(act.dp(12), act.dp(12), act.dp(12), act.dp(12))
                }
            }
        }, LinearLayout.LayoutParams(act.dp(64), act.dp(64)).apply { marginEnd = act.dp(14) })
        val textos = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        textos.addView(TextView(act).apply {
            text = nombreApp(sbn.packageName)
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
        })
        textos.addView(TextView(act).apply {
            text = titulo
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (artista.isNotEmpty()) textos.addView(TextView(act).apply {
            text = artista
            setTextColor(col.textoSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        arriba.addView(textos, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        caja.addView(arriba)

        val botones = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, act.dp(8), 0, 0)
        }
        val tc = mc.transportControls
        fun boton(icono: Int, descripcion: String, grande: Boolean, accion: () -> Unit) = ImageView(act).apply {
            setImageResource(icono)
            setColorFilter(if (grande) col.textoOn else col.texto)
            contentDescription = descripcion
            val p = act.dp(if (grande) 14 else 12)
            setPadding(p, p, p, p)
            background = if (grande) GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col.mosaicoOn) } else null
            setOnClickListener {
                accion()
                postDelayed({ refrescar() }, 350)
            }
        }
        botones.addView(boton(R.drawable.ic_anterior, "Anterior", false) { tc.skipToPrevious() }, LinearLayout.LayoutParams(act.dp(52), act.dp(52)))
        botones.addView(
            boton(if (sonando) R.drawable.ic_pausa else R.drawable.ic_play, if (sonando) "Pausa" else "Reproducir", true) {
                if (sonando) tc.pause() else tc.play()
            },
            LinearLayout.LayoutParams(act.dp(56), act.dp(56)).apply { marginStart = act.dp(24); marginEnd = act.dp(24) },
        )
        botones.addView(boton(R.drawable.ic_siguiente, "Siguiente", false) { tc.skipToNext() }, LinearLayout.LayoutParams(act.dp(52), act.dp(52)))
        caja.addView(botones)
        return caja
    }

    private fun abrirNotificacion(sbn: StatusBarNotification) {
        val pi = sbn.notification.contentIntent
        if (pi != null) {
            lanzar(pi, null, cerrar = false)
        } else {
            act.packageManager.getLaunchIntentForPackage(sbn.packageName)?.let { abrir(it) }
        }
        if (sbn.notification.flags and Notification.FLAG_AUTO_CANCEL != 0) FiltroNotificacionesService.descartar(sbn.key)
        des().cerrar(false)
    }

    private fun abrir(i: Intent) {
        try {
            act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            des().cerrar(false)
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

    /** Deslizar a la izquierda pasa al centro de control (está a la derecha, como en HyperOS). */
    val lateral = CambioLateral(this, izquierda = true, des)

    override fun onInterceptTouchEvent(ev: MotionEvent) = lateral.interceptar(ev) or arrastre.interceptar(ev)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent) = lateral.tocar(ev) or arrastre.tocar(ev)

    /** Una tarjeta que se quita deslizándola a un lado (si la notificación se puede quitar). */
    @SuppressLint("ViewConstructor")
    private inner class Tarjeta(private val sbn: StatusBarNotification) : LinearLayout(act) {
        init {
            // Deslizarla a un lado la quita: ahí no se cambia de panel.
            if (sbn.isClearable) tag = SIN_LATERAL
        }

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
