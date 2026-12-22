package com.atajosbotones.app.profundidad

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.atajosbotones.app.R
import com.atajosbotones.app.reposo.LectorReposo
import com.atajosbotones.app.reposo.MusicaReposo
import java.util.concurrent.Executors

/**
 * El reproductor de la pantalla de bloqueo, con el mismo aspecto que la tarjeta de música del panel de
 * notificaciones de Catapult: app de la que viene, carátula grande, título y artista, barra que se puede arrastrar
 * con el tiempo pasado y el que queda, y anterior / reproducir-pausa (redondo y relleno) / siguiente. El fondo coge
 * el color de la carátula. Tocar la tarjeta pide desbloquear y abre la app ([abrirTrasDesbloquear]).
 *
 * Solo sale si algo suena o está en pausa, y solo se mira mientras el bloqueo está a la vista (una vez por segundo).
 */
@SuppressLint("ViewConstructor")
class MusicaBloqueo(
    private val act: Activity,
    private val abrirTrasDesbloquear: (() -> Unit) -> Unit = {},
) : LinearLayout(act) {
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private var hilo = Executors.newSingleThreadExecutor()
    private var actual: MusicaReposo? = null
    private var vigilando = false
    private var arrastrando = false
    private var paqueteActual: String? = null

    private val fondo = GradientDrawable().apply { setColor(0x66000000); cornerRadius = dp(24).toFloat() }

    private val iconoApp = ImageView(act)
    private val nombreApp = texto(12f, false).apply { alpha = 0.8f }
    private val portada = ImageView(act).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(14).toFloat())
        }
        clipToOutline = true
    }
    private val titulo = texto(16f, true)
    private val artista = texto(14f, false).apply { alpha = 0.78f }
    private val barra = SeekBar(act).apply {
        max = 1000
        progressTintList = ColorStateList.valueOf(Color.WHITE)
        progressBackgroundTintList = ColorStateList.valueOf(0x55FFFFFF)
        thumbTintList = ColorStateList.valueOf(Color.WHITE)
        splitTrack = false
        setPadding(dp(4), 0, dp(4), 0)
    }
    private val pasado = texto(11f, false).apply { alpha = 0.75f }
    private val queda = texto(11f, false).apply { alpha = 0.75f; gravity = Gravity.END }

    private val anterior = boton(R.drawable.ic_anterior, "Anterior", false) { actual?.controlador?.transportControls?.skipToPrevious() }
    private val reproducir = boton(R.drawable.ic_play, "Reproducir", true) {
        val m = actual ?: return@boton
        if (m.sonando) m.controlador.transportControls.pause() else m.controlador.transportControls.play()
    }
    private val siguiente = boton(R.drawable.ic_siguiente, "Siguiente", false) { actual?.controlador?.transportControls?.skipToNext() }

    init {
        orientation = VERTICAL
        setPadding(dp(16), dp(12), dp(16), dp(10))
        background = fondo
        visibility = GONE
        isClickable = true
        setOnClickListener { abrirApp() }

        val cabecera = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
        cabecera.addView(iconoApp, LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) })
        cabecera.addView(nombreApp, LayoutParams(0, -2, 1f))
        addView(cabecera)

        val arriba = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
        arriba.addView(portada, LayoutParams(dp(64), dp(64)))
        val textos = LinearLayout(act).apply { orientation = VERTICAL }
        textos.addView(titulo)
        textos.addView(artista)
        arriba.addView(textos, LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
        addView(arriba, LayoutParams(-1, -2).apply { topMargin = dp(10) })

        addView(barra, LayoutParams(-1, dp(22)).apply { topMargin = dp(10) })
        val tiempos = LinearLayout(act)
        tiempos.addView(pasado, LayoutParams(0, -2, 1f))
        tiempos.addView(queda, LayoutParams(0, -2, 1f))
        addView(tiempos, LayoutParams(-1, -2).apply { marginStart = dp(4); marginEnd = dp(4) })

        val botones = LinearLayout(act).apply { gravity = Gravity.CENTER }
        botones.addView(anterior, LayoutParams(dp(52), dp(52)))
        botones.addView(reproducir, LayoutParams(dp(58), dp(58)).apply { marginStart = dp(28); marginEnd = dp(28) })
        botones.addView(siguiente, LayoutParams(dp(52), dp(52)))
        addView(botones, LayoutParams(-1, -2).apply { topMargin = dp(2) })

        barra.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, delUsuario: Boolean) {
                if (delUsuario) ponerTiempos(p * duracion() / 1000, duracion())
            }
            override fun onStartTrackingTouch(s: SeekBar) {
                arrastrando = true
            }
            override fun onStopTrackingTouch(s: SeekBar) {
                arrastrando = false
                val d = duracion()
                if (d > 0) try {
                    actual?.controlador?.transportControls?.seekTo(s.progress * d / 1000)
                } catch (_: Exception) {
                }
                pronto()
            }
        })
    }

    private fun texto(tam: Float, negrita: Boolean) = TextView(act).apply {
        textSize = tam
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (negrita) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun boton(icono: Int, descripcion: String, grande: Boolean, accion: () -> Unit) = ImageView(act).apply {
        setImageResource(icono)
        contentDescription = descripcion
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val p = dp(if (grande) 15 else 12)
        setPadding(p, p, p, p)
        if (grande) {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
            setColorFilter(Color.BLACK)
        } else {
            setColorFilter(Color.WHITE)
            background = android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF),
                null,
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) },
            )
        }
        setOnClickListener {
            try {
                accion()
            } catch (_: Exception) {
            }
            pronto()
        }
    }

    private fun abrirApp() {
        val m = actual ?: return
        val pi = m.controlador.sessionActivity
        val paquete = m.controlador.packageName
        abrirTrasDesbloquear {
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
                    act.packageManager.getLaunchIntentForPackage(paquete)?.let {
                        act.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private val tic = object : Runnable {
        override fun run() {
            if (!vigilando) return
            leer()
            postDelayed(this, 1_000)
        }
    }

    /** Tras tocar un botón, se mira enseguida en vez de esperar al siguiente segundo. */
    private fun pronto() = postDelayed({ leer() }, 300)

    fun empezar() {
        if (vigilando) return
        vigilando = true
        post(tic)
    }

    fun parar() {
        vigilando = false
        removeCallbacks(tic)
    }

    override fun onDetachedFromWindow() {
        parar()
        hilo.shutdown()
        super.onDetachedFromWindow()
    }

    private fun leer() {
        // Si la tarjeta se quitó y se volvió a poner (al rehacer la pantalla), el hilo se rehace.
        if (hilo.isShutdown) hilo = Executors.newSingleThreadExecutor()
        hilo.execute {
            val m = try {
                LectorReposo.musica(act)
            } catch (_: Exception) {
                null
            }
            // La app y el color de la carátula se calculan aquí, fuera del hilo principal, solo si cambian.
            val app = m?.controlador?.packageName?.takeIf { it != paqueteActual }?.let { p ->
                try {
                    val pm = act.packageManager
                    val info = pm.getApplicationInfo(p, 0)
                    Triple(p, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info))
                } catch (_: Exception) {
                    Triple(p, "", null)
                }
            }
            val color = if (m != null && (actual?.portada !== m.portada || actual == null)) colorDe(m.portada) else null
            post { pintar(m, app, color) }
        }
    }

    private fun duracion(): Long = actual?.controlador?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L

    private fun pintar(m: MusicaReposo?, app: Triple<String, String, Drawable?>?, color: Int?) {
        val antes = actual
        actual = m
        if (m == null) {
            visibility = GONE
            paqueteActual = null
            return
        }
        visibility = VISIBLE
        if (app != null) {
            paqueteActual = app.first
            nombreApp.text = app.second
            if (app.third != null) iconoApp.setImageDrawable(app.third) else iconoApp.setImageDrawable(null)
        }
        if (antes?.titulo != m.titulo || antes.portada !== m.portada) {
            titulo.text = m.titulo
            artista.text = m.artista
            artista.visibility = if (m.artista.isBlank()) GONE else VISIBLE
            if (m.portada != null) portada.setImageBitmap(m.portada) else portada.setImageResource(R.drawable.bloqueo_musica)
        }
        if (color != null) fondo.setColor(color)
        reproducir.setImageResource(if (m.sonando) R.drawable.ic_pausa else R.drawable.ic_play)
        reproducir.contentDescription = if (m.sonando) "Pausa" else "Reproducir"

        val d = duracion()
        val estado = m.controlador.playbackState
        val puedeSaltar = estado != null && (estado.actions and PlaybackState.ACTION_SEEK_TO) != 0L
        if (d > 0 && estado != null) {
            var pos = estado.position
            if (estado.state == PlaybackState.STATE_PLAYING && estado.lastPositionUpdateTime > 0) {
                pos += ((SystemClock.elapsedRealtime() - estado.lastPositionUpdateTime) * estado.playbackSpeed).toLong()
            }
            pos = pos.coerceIn(0, d)
            barra.visibility = VISIBLE
            barra.isEnabled = puedeSaltar
            barra.thumb?.alpha = if (puedeSaltar) 255 else 0
            if (!arrastrando) {
                barra.progress = (pos * 1000 / d).toInt()
                ponerTiempos(pos, d)
            }
            (pasado.parent as View).visibility = VISIBLE
        } else {
            barra.visibility = GONE
            (pasado.parent as View).visibility = GONE
        }
    }

    private fun ponerTiempos(pos: Long, d: Long) {
        pasado.text = hora(pos)
        queda.text = "-" + hora((d - pos).coerceAtLeast(0))
    }

    private fun hora(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    /** Un color oscuro y algo transparente sacado de la carátula, para el fondo de la tarjeta (como en iOS). */
    private fun colorDe(b: Bitmap?): Int {
        if (b == null || b.isRecycled) return 0x66000000
        return try {
            val peq = Bitmap.createScaledBitmap(b, 12, 12, true)
            var r = 0L
            var g = 0L
            var a = 0L
            var n = 0
            for (x in 0 until 12) for (y in 0 until 12) {
                val c = peq.getPixel(x, y)
                r += Color.red(c); g += Color.green(c); a += Color.blue(c); n++
            }
            if (peq !== b) peq.recycle()
            val hsv = FloatArray(3)
            Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (a / n).toInt(), hsv)
            hsv[1] = (hsv[1] * 1.2f).coerceAtMost(0.75f)
            hsv[2] = hsv[2].coerceIn(0.18f, 0.32f)
            Color.HSVToColor(0xB4, hsv)
        } catch (_: Exception) {
            0x66000000
        }
    }
}
