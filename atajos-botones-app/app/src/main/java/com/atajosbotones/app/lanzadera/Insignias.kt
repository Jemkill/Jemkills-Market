package com.atajosbotones.app.lanzadera

import android.app.Notification
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.atajosbotones.app.shh.servicio.FiltroNotificacionesService

/**
 * Los globos con el número de notificaciones pendientes encima de los iconos (Ajustes › «Globos de
 * notificaciones»). Cuenta las del lector de Shh por app, sin las fijas ni los resúmenes de grupo; un chat
 * cuenta sus mensajes. Cuando cambian, repinta los iconos de la pantalla de inicio.
 */
object Insignias {

    @Volatile
    private var cuentas: Map<String, Int> = emptyMap()
    private val principal = Handler(Looper.getMainLooper())
    private var raiz: View? = null
    private var activas = true

    /** Suma de cada carpeta (se rehace al recontar, que también pasa al volver a la pantalla de inicio). */
    private val carpetas = HashMap<String, Int>()

    private val recontar = Runnable {
        cuentas = if (activas) contar() else emptyMap()
        carpetas.clear()
        raiz?.let { repintar(it) }
    }

    private val oyente: () -> Unit = {
        principal.removeCallbacks(recontar)
        principal.postDelayed(recontar, 150)
    }

    /** Lo llama la pantalla de inicio al crearse (y al cambiar los ajustes). */
    fun iniciar(c: Context, vista: View) {
        raiz = vista
        activas = Ajustes.b(c, Ajustes.INSIGNIAS)
        if (oyente !in FiltroNotificacionesService.oyentes) FiltroNotificacionesService.oyentes.add(oyente)
        oyente()
    }

    fun parar() {
        FiltroNotificacionesService.oyentes.remove(oyente)
        raiz = null
    }

    fun de(paquete: String): Int = cuentas[paquete] ?: 0

    /** Lo que hay que pintar en un icono: su app, o la suma de las apps de una carpeta. */
    fun de(c: Context, e: Elemento?): Int = when (e) {
        is Elemento.App -> de(e.cn.packageName)
        is Elemento.Atajo -> 0
        is Elemento.Carpeta -> if (cuentas.isEmpty()) 0 else carpetas.getOrPut(e.id) {
            Carpetas.apps(c, e.id).sumOf { (it as? Elemento.App)?.let { a -> de(a.cn.packageName) } ?: 0 }
        }
        else -> 0
    }

    @Suppress("DEPRECATION")
    private fun contar(): Map<String, Int> {
        val m = HashMap<String, Int>()
        for (s in FiltroNotificacionesService.activas()) {
            val n = s.notification
            if (s.isOngoing || !s.isClearable || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) continue
            val mensajes = n.extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.size ?: 0
            val cuanto = when {
                n.number > 0 -> n.number
                mensajes > 0 -> mensajes
                else -> 1
            }
            m[s.packageName] = (m[s.packageName] ?: 0) + cuanto
        }
        return m
    }

    private val globo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF57C00.toInt() }
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val cifra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
    }
    private val caja = RectF()

    /** Pinta el globo con [n] en la esquina de arriba a la derecha de un icono de [lado] en ([x], [y]). */
    fun dibujar(canvas: Canvas, n: Int, x: Float, y: Float, lado: Float) {
        if (n <= 0) return
        val texto = if (n > 99) "99+" else n.toString()
        val r = lado * 0.2f
        cifra.textSize = r * (if (texto.length > 2) 0.9f else 1.15f)
        val ancho = maxOf(r * 2, cifra.measureText(texto) + r)
        val cx = x + lado - r * 0.55f
        val cy = y + r * 0.55f
        caja.set(cx - ancho / 2, cy - r, cx + ancho / 2, cy + r)
        borde.strokeWidth = r * 0.22f
        canvas.drawRoundRect(caja, r, r, globo)
        canvas.drawRoundRect(caja, r, r, borde)
        canvas.drawText(texto, cx, cy - (cifra.ascent() + cifra.descent()) / 2, cifra)
    }

    private fun repintar(v: View) {
        if (v is IconoVista || v is CarpetaVista) v.invalidate()
        if (v is ViewGroup) for (i in 0 until v.childCount) repintar(v.getChildAt(i))
    }
}
