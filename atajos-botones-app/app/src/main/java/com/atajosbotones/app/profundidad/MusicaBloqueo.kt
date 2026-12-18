package com.atajosbotones.app.profundidad

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.atajosbotones.app.R
import com.atajosbotones.app.reposo.LectorReposo
import com.atajosbotones.app.reposo.MusicaReposo
import java.util.concurrent.Executors

/**
 * El reproductor en la pantalla de bloqueo, como en iOS: carátula, título, artista, barra de progreso y
 * anterior / reproducir-pausa / siguiente, encima de las notificaciones. Solo sale si algo suena o está en pausa, y
 * solo se mira mientras la pantalla de bloqueo está a la vista (una vez por segundo).
 */
@SuppressLint("ViewConstructor")
class MusicaBloqueo(private val act: Activity) : LinearLayout(act) {
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private val hilo = Executors.newSingleThreadExecutor()
    private var actual: MusicaReposo? = null
    private var vigilando = false

    private val portada = ImageView(act).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(8).toFloat())
        }
        clipToOutline = true
    }
    private val titulo = texto(15f, true)
    private val artista = texto(13f, false).apply { alpha = 0.75f }
    private val progreso = ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000
        progressTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0x55FFFFFF)
    }
    private val anterior = boton(R.drawable.ic_anterior) { actual?.controlador?.transportControls?.skipToPrevious(); pronto() }
    private val reproducir = boton(R.drawable.ic_play) {
        val m = actual ?: return@boton
        if (m.sonando) m.controlador.transportControls.pause() else m.controlador.transportControls.play()
        pronto()
    }
    private val siguiente = boton(R.drawable.ic_siguiente) { actual?.controlador?.transportControls?.skipToNext(); pronto() }

    init {
        orientation = VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(6))
        background = GradientDrawable().apply { setColor(0x66000000); cornerRadius = dp(22).toFloat() }
        visibility = GONE
        val arriba = LinearLayout(act).apply { gravity = Gravity.CENTER_VERTICAL }
        arriba.addView(portada, LayoutParams(dp(48), dp(48)))
        val textos = LinearLayout(act).apply { orientation = VERTICAL }
        textos.addView(titulo)
        textos.addView(artista)
        arriba.addView(textos, LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
        addView(arriba)
        addView(progreso, LayoutParams(-1, dp(14)).apply { topMargin = dp(6) })
        val botones = LinearLayout(act).apply { gravity = Gravity.CENTER }
        for (b in listOf(anterior, reproducir, siguiente)) botones.addView(b, LayoutParams(0, dp(48), 1f))
        addView(botones)
    }

    private fun texto(tam: Float, negrita: Boolean) = TextView(act).apply {
        textSize = tam
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (negrita) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun boton(icono: Int, accion: () -> Unit) = ImageButton(act).apply {
        setImageResource(icono)
        setColorFilter(Color.WHITE)
        background = null
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(10), dp(10), dp(10), dp(10))
        setOnClickListener {
            try {
                accion()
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
        if (hilo.isShutdown) return
        hilo.execute {
            val m = try {
                LectorReposo.musica(act)
            } catch (_: Exception) {
                null
            }
            post { pintar(m) }
        }
    }

    private fun pintar(m: MusicaReposo?) {
        val antes = actual
        actual = m
        if (m == null) {
            visibility = GONE
            return
        }
        visibility = VISIBLE
        if (antes?.titulo != m.titulo || antes.portada !== m.portada) {
            titulo.text = m.titulo
            artista.text = m.artista
            if (m.portada != null) portada.setImageBitmap(m.portada) else portada.setImageResource(R.drawable.bloqueo_musica)
        }
        reproducir.setImageResource(if (m.sonando) R.drawable.ic_pausa else R.drawable.ic_play)
        val duracion = m.controlador.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val estado = m.controlador.playbackState
        if (duracion > 0 && estado != null) {
            var pos = estado.position
            if (estado.state == PlaybackState.STATE_PLAYING && estado.lastPositionUpdateTime > 0) {
                pos += ((SystemClock.elapsedRealtime() - estado.lastPositionUpdateTime) * estado.playbackSpeed).toLong()
            }
            progreso.visibility = VISIBLE
            progreso.progress = (pos.coerceIn(0, duracion) * 1000 / duracion).toInt()
        } else {
            progreso.visibility = GONE
        }
    }
}
