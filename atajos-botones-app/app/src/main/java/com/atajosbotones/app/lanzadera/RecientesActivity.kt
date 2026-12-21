package com.atajosbotones.app.lanzadera

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * Las apps recientes con el estilo de Catapult (las de HyperOS no se pueden cambiar desde otra pantalla de inicio).
 * Se abren al deslizar hacia arriba y mantener con los gestos de Catapult ([GestosNavegacion]), si está el ajuste
 * [Ajustes.RECIENTES_CATAPULT] y Shizuku. Tarjetas en fila con la captura de cada app (Material You, fondo con
 * desenfoque); tocar abre la app, deslizar una tarjeta hacia arriba la quita, «✕» las quita todas y tocar fuera
 * va a la pantalla de inicio. Los datos salen de [Recientes].
 */
class RecientesActivity : Activity() {

    private lateinit var fila: LinearLayout
    private lateinit var desplaza: HorizontalScrollView
    private lateinit var vacio: TextView
    private var tarjetas = mutableListOf<Pair<Recientes.Tarea, View>>()
    private var cerrando = false

    private fun dp(v: Int) = dp(v.toFloat())
    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        abierta = true
        val col = Colores(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        if (Build.VERSION.SDK_INT >= 31) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = dp(28) }
        }
        val raiz = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(if (Build.VERSION.SDK_INT >= 31) 120 else 200, 0, 0, 0))
            setOnClickListener { irAInicio() }
        }
        desplaza = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
        }
        fila = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setOnClickListener { irAInicio() }
        }
        desplaza.addView(fila, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        raiz.addView(desplaza, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        vacio = TextView(this).apply {
            text = "No hay apps recientes"
            setTextColor(Color.WHITE)
            textSize = 16f
            visibility = View.GONE
        }
        raiz.addView(vacio, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        val borrar = TextView(this).apply {
            text = "✕"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(col.textoOn)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(col.mosaicoOn)
            }
            contentDescription = "Quitar todas"
            setOnClickListener { quitarTodas() }
        }
        raiz.addView(borrar, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(56)
        })
        setContentView(raiz)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        cargar()
    }

    private fun cargar() {
        Thread {
            val lista = try {
                Recientes.lista(this)
            } catch (_: Throwable) {
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (lista == null) {
                    // Sin Shizuku: las de HyperOS.
                    com.atajosbotones.app.servicio.ServicioAtajos.instancia
                        ?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)
                    finish()
                    return@runOnUiThread
                }
                montar(lista)
                Thread {
                    for ((t, v) in tarjetas.toList()) {
                        val bmp = try {
                            Recientes.captura(t.id)
                        } catch (_: Throwable) {
                            null
                        } ?: continue
                        runOnUiThread {
                            val img = v.findViewWithTag<ImageView>("captura") ?: return@runOnUiThread
                            img.scaleType = ImageView.ScaleType.CENTER_CROP
                            img.setPadding(0, 0, 0, 0)
                            img.setImageBitmap(bmp)
                            img.alpha = 0f
                            img.animate().alpha(1f).setDuration(120).start()
                        }
                    }
                }.start()
            }
        }.start()
    }

    private fun montar(lista: List<Recientes.Tarea>) {
        val col = Colores(this)
        val dm = resources.displayMetrics
        val ancho = (dm.widthPixels * 0.62f).toInt()
        val alto = (ancho * dm.heightPixels.toFloat() / dm.widthPixels).toInt().coerceAtMost((dm.heightPixels * 0.66f).toInt())
        val margen = dp(14)
        // Relleno para que la primera y la última tarjeta queden centradas.
        val lado = (dm.widthPixels - ancho) / 2 - margen
        fila.setPadding(lado, 0, lado, 0)
        if (lista.isEmpty()) vacio.visibility = View.VISIBLE
        lista.forEachIndexed { i, t ->
            val v = tarjeta(t, ancho, alto, col)
            fila.addView(v, LinearLayout.LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = margen
                rightMargin = margen
            })
            tarjetas += t to v
            v.translationY = dp(60).toFloat()
            v.alpha = 0f
            v.animate().translationY(0f).alpha(1f).setStartDelay(i * 25L).setDuration(200).start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun tarjeta(t: Recientes.Tarea, ancho: Int, alto: Int, col: Colores): View {
        val pm = packageManager
        val pkg = t.componente?.packageName.orEmpty()
        val icono = try {
            t.componente?.let { pm.getActivityIcon(it) } ?: pm.getApplicationIcon(pkg)
        } catch (_: Exception) {
            try {
                pm.getApplicationIcon(pkg)
            } catch (_: Exception) {
                null
            }
        }
        val nombre = t.etiqueta ?: try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val cabecera = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        cabecera.addView(ImageView(this).apply { setImageDrawable(icono) }, LinearLayout.LayoutParams(dp(28), dp(28)))
        cabecera.addView(TextView(this).apply {
            text = nombre
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            setShadowLayer(dp(4).toFloat(), 0f, 0f, Color.argb(120, 0, 0, 0))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(8) })
        caja.addView(cabecera, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        val radio = dp(26).toFloat()
        val img = ImageView(this).apply {
            tag = "captura"
            setBackgroundColor(col.campo)
            // Mientras llega la captura (o si no hay), el icono grande en el centro.
            setImageDrawable(icono)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val p = ancho / 3
            setPadding(p, p, p, p)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radio)
            }
            clipToOutline = true
            elevation = dp(6).toFloat()
        }
        caja.addView(img, LinearLayout.LayoutParams(ancho, alto))
        tocar(caja, t)
        return caja
    }

    /** Tocar abre; deslizar hacia arriba quita la tarjeta; deslizar de lado se lo queda la fila. */
    @SuppressLint("ClickableViewAccessibility")
    private fun tocar(v: View, t: Recientes.Tarea) {
        val umbral = ViewConfiguration.get(this).scaledTouchSlop
        var x0 = 0f
        var y0 = 0f
        var vertical = false
        var movido = false
        v.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = ev.rawX; y0 = ev.rawY; vertical = false; movido = false
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - x0
                    val dy = ev.rawY - y0
                    if (!vertical && !movido && abs(dy) > umbral && abs(dy) > abs(dx)) {
                        vertical = true
                        v.parent.requestDisallowInterceptTouchEvent(true)
                    }
                    if (abs(dx) > umbral || abs(dy) > umbral) movido = true
                    if (vertical) {
                        val y = if (dy < 0) dy else dy / 4 // hacia abajo apenas se mueve
                        v.translationY = y
                        v.alpha = 1f - (abs(y) / (v.height * 0.9f)).coerceIn(0f, 0.8f)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                    when {
                        vertical && ev.rawY - y0 < -v.height * 0.22f -> quitar(t, v)
                        vertical -> v.animate().translationY(0f).alpha(1f).setDuration(180).start()
                        !movido -> abrir(t)
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).translationY(0f).alpha(1f).setDuration(150).start()
                }
            }
            true
        }
    }

    private fun quitar(t: Recientes.Tarea, v: View) {
        v.animate().translationY(-v.height * 1.2f).alpha(0f).setDuration(180).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                // Se encoge el hueco para que las demás se junten.
                val lp = v.layoutParams as LinearLayout.LayoutParams
                val inicio = v.width
                val izq = lp.leftMargin
                val der = lp.rightMargin
                android.animation.ValueAnimator.ofInt(inicio, 0).apply {
                    duration = 160
                    addUpdateListener {
                        val f = 1f - it.animatedFraction
                        lp.width = it.animatedValue as Int
                        lp.leftMargin = (izq * f).toInt()
                        lp.rightMargin = (der * f).toInt()
                        v.layoutParams = lp
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            fila.removeView(v)
                            tarjetas.removeAll { it.second === v }
                            if (tarjetas.isEmpty()) irAInicio()
                        }
                    })
                    start()
                }
            }
        }).start()
        Thread { Recientes.quitar(listOf(t.id)) }.start()
    }

    private fun quitarTodas() {
        val ids = tarjetas.map { it.first.id }
        tarjetas.forEachIndexed { i, (_, v) ->
            v.animate().translationY(-v.height.toFloat()).alpha(0f).setStartDelay(i * 30L).setDuration(200).start()
        }
        Thread { Recientes.quitar(ids) }.start()
        fila.postDelayed({ irAInicio() }, 260L + tarjetas.size * 30L)
    }

    private fun abrir(t: Recientes.Tarea) {
        if (cerrando) return
        cerrando = true
        Thread {
            Recientes.abrir(this, t)
            runOnUiThread { terminar() }
        }.start()
    }

    private fun irAInicio() {
        if (cerrando) return
        cerrando = true
        try {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        terminar()
    }

    private fun terminar() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onPause() {
        super.onPause()
        // Si otra cosa se pone delante (inicio, una notificación…), las recientes no se quedan detrás.
        if (!isFinishing) finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        abierta = false
    }

    companion object {
        @Volatile
        var abierta = false

        fun abrir(c: Context) {
            try {
                c.startActivity(
                    Intent(c, RecientesActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
            } catch (_: Exception) {
            }
        }
    }
}
