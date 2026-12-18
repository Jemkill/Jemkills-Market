package com.atajosbotones.app.profundidad

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.BatteryManager
import android.provider.CalendarContract
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.R
import com.atajosbotones.app.tesela.datos.AlmacenTiempo
import com.atajosbotones.app.tesela.datos.CodigosTiempo

/**
 * Widgets debajo del reloj de la pantalla de bloqueo, como en iOS: pastillas pequeñas con el tiempo, la batería, el
 * próximo evento y la alarma. Se leen en segundo plano al encender la pantalla y cada minuto (nada más).
 */
object WidgetsBloqueo {
    const val TIEMPO = "tiempo"
    const val BATERIA = "bateria"
    const val EVENTO = "evento"
    const val ALARMA = "alarma"
    val TODOS = listOf(TIEMPO to "Tiempo", BATERIA to "Batería", EVENTO to "Próximo evento", ALARMA to "Alarma")

    private fun sp(c: Context) = c.getSharedPreferences("profundidad", Context.MODE_PRIVATE)

    fun elegidos(c: Context): List<String> =
        (sp(c).getString("widgets", "$TIEMPO,$BATERIA,$EVENTO") ?: "").split(',').filter { w -> TODOS.any { it.first == w } }

    fun poner(c: Context, lista: List<String>) = sp(c).edit().putString("widgets", lista.joinToString(",")).apply()

    /** Lo que se dibuja: [icono] (recurso) o, en la batería, [nivel] como anillo. */
    data class Pieza(val tipo: String, val texto: String, val icono: Int = 0, val nivel: Float = -1f)

    fun leer(c: Context, tipos: List<String> = elegidos(c)): List<Pieza> = tipos.mapNotNull { tipo ->
        try {
            when (tipo) {
                TIEMPO -> AlmacenTiempo.lectura(c)?.let { Pieza(tipo, it.temperaturaTexto, CodigosTiempo.icono(it.codigo, it.esDeDia)) }
                BATERIA -> {
                    val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    val nivel = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                    val escala = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                    if (nivel < 0) null else Pieza(tipo, "${nivel * 100 / escala} %", nivel = nivel.toFloat() / escala)
                }
                ALARMA -> c.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime?.let {
                    // Solo si suena en las próximas 24 h, como en iOS.
                    if (it - System.currentTimeMillis() > 24 * 3_600_000L) null
                    else Pieza(tipo, DateFormat.getTimeFormat(c).format(it), R.drawable.ic_alarma)
                }
                EVENTO -> proximoEvento(c)?.let { Pieza(tipo, it) }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun proximoEvento(c: Context): String? {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null
        val ahora = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(ahora.toString()).appendPath((ahora + 24 * 3_600_000L).toString()).build()
        return c.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
            "${CalendarContract.Instances.ALL_DAY} = 0", null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { cur ->
            while (cur.moveToNext()) {
                val inicio = cur.getLong(1)
                if (inicio < ahora - 15 * 60_000L) continue
                val titulo = cur.getString(0)?.takeIf { it.isNotBlank() } ?: "(sin título)"
                return@use DateFormat.getTimeFormat(c).format(inicio) + " " + titulo
            }
            null
        }
    }

    /** Dibuja la fila centrada en [cx], con la parte de arriba en [y]. */
    fun dibujar(c: Context, canvas: Canvas, piezas: List<Pieza>, cx: Float, y: Float, ancho: Float, color: Int, tipo: android.graphics.Typeface) {
        if (piezas.isEmpty()) return
        val alto = ancho * 0.1f
        val hueco = ancho * 0.025f
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tipo
            textSize = alto * 0.42f
            this.color = color
            setShadowLayer(ancho * 0.008f, 0f, 0f, 0x55000000)
        }
        val icono = alto * 0.46f
        val margen = alto * 0.34f
        val maxTexto = ancho * 0.4f
        val textos = piezas.map { TextUtils.ellipsize(it.texto, tp, maxTexto, TextUtils.TruncateAt.END).toString() }
        val anchos = piezas.mapIndexed { i, p ->
            val conIcono = p.icono != 0 || p.nivel >= 0 || p.tipo == EVENTO
            margen * 2 + tp.measureText(textos[i]) + if (conIcono) icono + alto * 0.18f else 0f
        }
        // Si no caben, se quitan las del final.
        var n = piezas.size
        while (n > 1 && anchos.take(n).sum() + hueco * (n - 1) > ancho * 0.92f) n--
        var x = cx - (anchos.take(n).sum() + hueco * (n - 1)) / 2f
        val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x33FFFFFF }
        val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        for (i in 0 until n) {
            val p = piezas[i]
            val r = RectF(x, y, x + anchos[i], y + alto)
            canvas.drawRoundRect(r, alto / 2, alto / 2, fondo)
            var tx = x + margen
            val icy = y + alto / 2
            when {
                p.nivel >= 0 -> {
                    trazo.strokeWidth = icono * 0.16f
                    trazo.color = color and 0x00FFFFFF or 0x55000000
                    val ri = icono / 2 - trazo.strokeWidth / 2
                    canvas.drawCircle(tx + icono / 2, icy, ri, trazo)
                    trazo.color = color
                    canvas.drawArc(RectF(tx + icono / 2 - ri, icy - ri, tx + icono / 2 + ri, icy + ri), -90f, 360f * p.nivel, false, trazo)
                    tx += icono + alto * 0.18f
                }
                p.tipo == EVENTO -> {
                    // Un calendario pequeño.
                    trazo.strokeWidth = icono * 0.12f
                    trazo.color = color
                    val r2 = RectF(tx, icy - icono * 0.42f, tx + icono, icy + icono * 0.46f)
                    canvas.drawRoundRect(r2, icono * 0.18f, icono * 0.18f, trazo)
                    canvas.drawLine(r2.left, r2.top + icono * 0.28f, r2.right, r2.top + icono * 0.28f, trazo)
                    tx += icono + alto * 0.18f
                }
                p.icono != 0 -> {
                    ContextCompat.getDrawable(c, p.icono)?.mutate()?.let { d ->
                        if (p.tipo != TIEMPO) d.setTint(color)
                        d.setBounds(tx.toInt(), (icy - icono / 2).toInt(), (tx + icono).toInt(), (icy + icono / 2).toInt())
                        d.draw(canvas)
                    }
                    tx += icono + alto * 0.18f
                }
            }
            canvas.drawText(textos[i], tx, icy - (tp.ascent() + tp.descent()) / 2, tp)
            x += anchos[i] + hueco
        }
    }
}
