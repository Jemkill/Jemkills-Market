package com.atajosbotones.app.lanzadera

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs

/** Una tarea con su icono y su nombre, que cuesta leer. */
private class Ficha(val tarea: Recientes.Tarea, val icono: Drawable?, val nombre: String)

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
    @Volatile
    private var cerrando = false
    private var todas = listOf<Int>()
    private val quitadas = mutableSetOf<Int>()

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
        // El fondo entra con un fundido corto, no de golpe.
        raiz.alpha = 0f
        raiz.animate().alpha(1f).setDuration(120).start()
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        cargar()
    }

    private fun cargar() {
        Thread {
            // Lo normal es que ya esté pedida desde que el dedo empezó a frenar ([preparar]).
            val lista = try {
                (adelanto ?: pedir(this)).also { adelanto = null }.get()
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
                todas = lista.map { it.id }
                medir()
                if (lista.isEmpty()) vacio.visibility = View.VISIBLE
                montar(lista.take(PRIMERAS).map { ficha(this, it) }, true)
                android.util.Log.i("Recientes", "tarjetas a los ${SystemClock.uptimeMillis() - pedidaEn} ms del gesto")
                Thread { completar(lista) }.start()
            }
        }.start()
    }

    /** En segundo plano: las capturas de las primeras y luego el resto de tarjetas, que quedan fuera de la vista. */
    private fun completar(lista: List<Recientes.Tarea>) {
        fun traer(ts: List<Recientes.Tarea>) {
            for (t in ts) {
                if (isFinishing) return
                val bmp = capturas.remove(t.id) ?: capturar(t.id) ?: continue
                runOnUiThread {
                    tarjetas.firstOrNull { it.first.id == t.id }?.let { ponerCaptura(it.second, bmp, true) }
                }
            }
        }
        val (antes, despues) = lista.take(PRIMERAS) to lista.drop(PRIMERAS)
        traer(antes)
        val resto = despues.map { ficha(this, it) }
        runOnUiThread { if (!isFinishing && !cerrando) montar(resto, false) }
        traer(despues)
    }

    private fun ponerCaptura(v: View, bmp: Bitmap, animada: Boolean) {
        val img = v.findViewWithTag<ImageView>("captura") ?: return
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        img.setPadding(0, 0, 0, 0)
        img.setImageBitmap(bmp)
        if (animada) {
            img.alpha = 0f
            img.animate().alpha(1f).setDuration(120).start()
        }
    }

    private var ancho = 0
    private var alto = 0

    private fun medir() {
        val dm = resources.displayMetrics
        ancho = (dm.widthPixels * 0.62f).toInt()
        alto = (ancho * dm.heightPixels.toFloat() / dm.widthPixels).toInt().coerceAtMost((dm.heightPixels * 0.66f).toInt())
        // Relleno para que la primera y la última tarjeta queden centradas.
        val lado = (dm.widthPixels - ancho) / 2 - dp(14)
        fila.setPadding(lado, 0, lado, 0)
    }

    private fun montar(lista: List<Ficha>, animadas: Boolean) {
        val col = Colores(this)
        val margen = dp(14)
        for (f in lista) {
            val v = tarjeta(f, col)
            fila.addView(v, LinearLayout.LayoutParams(ancho, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = margen
                rightMargin = margen
            })
            tarjetas += f.tarea to v
            if (!animadas) continue
            capturas.remove(f.tarea.id)?.let { ponerCaptura(v, it, false) }
            // Todas a la vez y subiendo con el dedo, para que parezcan salir del gesto.
            v.translationY = dp(48).toFloat()
            v.scaleX = 0.92f
            v.scaleY = 0.92f
            v.alpha = 0f
            v.animate().translationY(0f).scaleX(1f).scaleY(1f).alpha(1f).setDuration(190).setInterpolator(DecelerateInterpolator(1.8f)).start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun tarjeta(f: Ficha, col: Colores): View {
        val t = f.tarea
        val icono = f.icono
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
            text = f.nombre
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
        quitadas += t.id
        Thread { Recientes.quitar(listOf(t.id)) }.start()
    }

    private fun quitarTodas() {
        // Todas las que siguen abiertas, también las que aún no tienen tarjeta.
        val ids = todas.filterNot { it in quitadas }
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

        /** Las tarjetas que se ven al abrir (la centrada y la de al lado, y una más): salen con todo ya preparado. */
        private const val PRIMERAS = 3

        private val hilo = Executors.newSingleThreadExecutor()

        @Volatile
        private var adelanto: Future<List<Recientes.Tarea>?>? = null
        private var preparadaEn = 0L
        private var pedidaEn = 0L
        private val capturas = ConcurrentHashMap<Int, Bitmap>()
        private val fichas = ConcurrentHashMap<Int, Ficha>()

        /**
         * Pide ya la lista, los iconos y las primeras capturas: lo llama [GestosNavegacion] en cuanto el gesto parece que va a
         * ser «recientes», y así al abrirse está todo. Lo preparado vale un par de segundos.
         */
        fun preparar(c: Context) {
            val ahora = SystemClock.uptimeMillis()
            if (abierta || adelanto != null && ahora - preparadaEn < 2_000) return
            preparadaEn = ahora
            adelanto = pedir(c.applicationContext)
        }

        private fun pedir(c: Context): Future<List<Recientes.Tarea>?> {
            capturas.clear()
            fichas.clear()
            val f = hilo.submit(Callable<List<Recientes.Tarea>?> {
                try {
                    if (!com.atajosbotones.app.diablo.Consola.listo(c)) return@Callable null
                    Recientes.lista(c).also { l -> l.take(PRIMERAS).forEach { t -> fichas[t.id] = leerFicha(c, t) } }
                } catch (_: Throwable) {
                    null
                }
            })
            // Las capturas, después: la lista no tiene que esperarlas.
            hilo.execute {
                try {
                    f.get()?.take(2)?.forEach { t -> capturar(t.id)?.let { capturas[t.id] = it } }
                } catch (_: Throwable) {
                }
            }
            return f
        }

        private fun capturar(id: Int): Bitmap? = try {
            Recientes.captura(id)
        } catch (_: Throwable) {
            null
        }

        private fun ficha(c: Context, t: Recientes.Tarea) = fichas.remove(t.id) ?: leerFicha(c, t)

        private fun leerFicha(c: Context, t: Recientes.Tarea): Ficha {
            val pm = c.packageManager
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
            return Ficha(t, icono, nombre)
        }

        fun abrir(c: Context) {
            pedidaEn = SystemClock.uptimeMillis()
            // Lo preparado hace rato ya no vale: puede haber cambiado la app de delante.
            if (pedidaEn - preparadaEn > 2_000) adelanto = null
            preparar(c)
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
