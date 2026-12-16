package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Process
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Widgets de otras apps en la pantalla de inicio. Lanzadera hace de «anfitrión» (AppWidgetHost). Para
 * ponerlos sin que Android pregunte cada vez, con Shizuku se da a sí misma el permiso
 * (`appwidget grantbind`); sin él, el sistema enseña su diálogo «¿Permitir crear widgets?» una vez.
 * Solo escuchan actualizaciones mientras se ve la pantalla de inicio (no gastan nada en segundo plano).
 */
/** La barra de búsqueda de Google de abajo, la misma que pone HyperOS (es un widget de la app de Google). */
object BarraGoogle {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"
    private val PROVEEDORES = listOf(
        ComponentName(GOOGLE, "$GOOGLE.SearchWidgetProvider"),
        ComponentName(GOOGLE, "com.google.android.apps.gsa.staticplugins.searchwidget.GoogleSearchWidgetProvider"),
    )

    /** El id del widget, ya vinculado; -1 si no hay app de Google o no se puede poner sin preguntar. */
    fun id(c: Context): Int {
        val sp = Ajustes.sp(c)
        val guardado = sp.getInt(Ajustes.BARRA_WIDGET, -1)
        if (guardado > 0) {
            if (Widgets.info(c, guardado)?.provider in PROVEEDORES) return guardado
            Widgets.borrar(c, guardado)
            sp.edit().remove(Ajustes.BARRA_WIDGET).apply()
        }
        val instalados = try {
            Widgets.gestor(c).getInstalledProvidersForProfile(Process.myUserHandle())
        } catch (_: Exception) {
            return -1
        }
        val info = PROVEEDORES.firstNotNullOfOrNull { cn -> instalados.firstOrNull { it.provider == cn } } ?: return -1
        val id = try {
            Widgets.reservar(c)
        } catch (_: Exception) {
            return -1
        }
        if (!Widgets.vincular(c, id, info)) {
            Widgets.borrar(c, id)
            return -1
        }
        sp.edit().putInt(Ajustes.BARRA_WIDGET, id).apply()
        return id
    }
}

object Widgets {
    private const val ANFITRION = 4_711
    private var host: AppWidgetHost? = null

    fun host(c: Context): AppWidgetHost = host ?: AppWidgetHost(c.applicationContext, ANFITRION).also { host = it }

    fun gestor(c: Context): AppWidgetManager = AppWidgetManager.getInstance(c)

    fun escuchar(c: Context) {
        try {
            host(c).startListening()
        } catch (_: Exception) {
        }
    }

    fun dejarDeEscuchar(c: Context) {
        try {
            host(c).stopListening()
        } catch (_: Exception) {
        }
    }

    fun info(c: Context, id: Int): AppWidgetProviderInfo? = try {
        gestor(c).getAppWidgetInfo(id)
    } catch (_: Exception) {
        null
    }

    fun reservar(c: Context): Int = host(c).allocateAppWidgetId()

    /** Vincula sin preguntar (si Lanzadera tiene el permiso). false: hay que pedirlo con el diálogo del sistema. */
    fun vincular(c: Context, id: Int, info: AppWidgetProviderInfo): Boolean = try {
        gestor(c).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)
    } catch (_: Exception) {
        false
    }

    fun borrar(c: Context, id: Int) {
        try {
            host(c).deleteAppWidgetId(id)
        } catch (_: Exception) {
        }
    }

    fun vista(c: Context, id: Int): AppWidgetHostView? {
        val info = info(c, id) ?: return null
        return try {
            host(c).createView(c, id, info)
        } catch (_: Exception) {
            null
        }
    }

    /** Casillas que ocupa al ponerlo (Android 12+ lo dice el propio widget; si no, por su tamaño mínimo). */
    fun casillas(info: AppWidgetProviderInfo, anchoCelda: Int, altoCelda: Int, cols: Int, filas: Int): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0) {
            return info.targetCellWidth.coerceIn(1, cols) to info.targetCellHeight.coerceIn(1, filas)
        }
        return aCasillas(info.minWidth, anchoCelda, cols) to aCasillas(info.minHeight, altoCelda, filas)
    }

    /** Lo más pequeño a lo que se puede encoger. */
    fun minimas(info: AppWidgetProviderInfo?, anchoCelda: Int, altoCelda: Int): Pair<Int, Int> {
        if (info == null) return 1 to 1
        val horizontal = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0
        val vertical = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0
        val w = if (horizontal && info.minResizeWidth > 0) info.minResizeWidth else info.minWidth
        val h = if (vertical && info.minResizeHeight > 0) info.minResizeHeight else info.minHeight
        return aCasillas(w, anchoCelda, 99) to aCasillas(h, altoCelda, 99)
    }

    private fun aCasillas(px: Int, celda: Int, maximo: Int): Int =
        if (celda <= 0) 1 else ceil(px / (celda * 1.1f)).toInt().coerceIn(1, maximo)

    /** Le dice al widget cuánto mide (para que se adapte, como en un Pixel). */
    fun tamano(v: AppWidgetHostView, ancho: Int, alto: Int) {
        if (ancho <= 0 || alto <= 0) return
        val d = v.resources.displayMetrics.density
        val w = ancho / d
        val h = alto / d
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                v.updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
            } else {
                @Suppress("DEPRECATION")
                v.updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
            }
        } catch (_: Exception) {
        }
    }
}

/**
 * Marco de un widget en la rejilla. Los widgets se quedan con los toques (tienen sus propios botones), así
 * que aquí se cuenta el tiempo: si el dedo se queda quieto, es «mantener pulsado» (menú y arrastrar).
 */
@SuppressLint("ViewConstructor")
class WidgetMarco(c: Context, val widget: View?) : FrameLayout(c) {

    private val umbral = ViewConfiguration.get(c).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var largo = false
    private val mantener = Runnable {
        largo = true
        performLongClick()
    }

    init {
        if (widget != null) {
            addView(widget, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else {
            addView(TextView(c).apply {
                text = "Widget no disponible\n(mantén pulsado para quitarlo)"
                gravity = Gravity.CENTER
                setTextColor(0xFFFFFFFF.toInt())
                setShadowLayer(c.dpf(3f), 0f, c.dpf(1f), 0x88000000.toInt())
            }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        (widget as? AppWidgetHostView)?.let { Widgets.tamano(it, w, h) }
    }

    private fun seguir(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = ev.x
                y0 = ev.y
                largo = false
                removeCallbacks(mantener)
                postDelayed(mantener, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> if (abs(ev.x - x0) > umbral || abs(ev.y - y0) > umbral) removeCallbacks(mantener)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(mantener)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        seguir(ev)
        return largo
    }

    /**
     * Aquí llegan los toques que el widget no quiere (sus zonas sin botones) y, tras mantener pulsado, todos:
     * se aceptan para poder seguir contando el tiempo hasta que se levante el dedo.
     */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        // El DOWN ya pasó por onInterceptTouchEvent (siempre pasa por ahí antes).
        if (ev.actionMasked != MotionEvent.ACTION_DOWN) seguir(ev)
        return true
    }
}
