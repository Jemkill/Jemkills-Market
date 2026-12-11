package com.atajosbotones.app.shh.logica

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.atajosbotones.app.diablo.Consola
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shh › «Apps sin notificaciones»: corta del todo las notificaciones de una app durante un horario y se las
 * devuelve después. Con Shizuku: `appops set <app> POST_NOTIFICATION ignore` (Android 13+) y, al terminar,
 * el modo que tenía antes. Una alarma despierta el móvil en cada inicio y fin; el Vigilante y el arranque
 * de Shizuku lo repasan por si alguna se pierde.
 */
object BloqueoApps {
    /** [desde] y [hasta] en minutos del día; [dias] 1 = lunes … 7 = domingo. */
    data class Regla(val paquete: String, val etiqueta: String, val desde: Int, val hasta: Int, val dias: Set<Int>)

    private const val PREFS = "shh_bloqueo_apps"
    private const val K_REGLAS = "reglas"
    private const val K_APLICADO = "aplicado" // paquete=modo anterior
    private const val CODIGO = 911_001
    private val NOMBRE_PAQUETE = Regex("[A-Za-z0-9_.]+")

    val disponible get() = Build.VERSION.SDK_INT >= 33

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun reglas(c: Context): List<Regla> = try {
        val a = JSONArray(prefs(c).getString(K_REGLAS, "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val d = o.getJSONArray("dias")
            Regla(
                o.getString("paquete"), o.optString("etiqueta", o.getString("paquete")),
                o.getInt("desde"), o.getInt("hasta"), (0 until d.length()).map { d.getInt(it) }.toSet(),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun guardar(c: Context, reglas: List<Regla>) {
        val a = JSONArray()
        reglas.forEach { r ->
            a.put(
                JSONObject().put("paquete", r.paquete).put("etiqueta", r.etiqueta).put("desde", r.desde)
                    .put("hasta", r.hasta).put("dias", JSONArray(r.dias.sorted())),
            )
        }
        prefs(c).edit().putString(K_REGLAS, a.toString()).apply()
    }

    /** Si la regla manda ahora. Un horario que cruza la medianoche cuenta para el día en que empieza. */
    fun activa(r: Regla, ahora: LocalDateTime = LocalDateTime.now()): Boolean {
        val min = ahora.hour * 60 + ahora.minute
        val hoy = ahora.dayOfWeek.value
        val ayer = ahora.minusDays(1).dayOfWeek.value
        return if (r.desde == r.hasta) {
            hoy in r.dias
        } else if (r.desde < r.hasta) {
            hoy in r.dias && min >= r.desde && min < r.hasta
        } else {
            (hoy in r.dias && min >= r.desde) || (ayer in r.dias && min < r.hasta)
        }
    }

    private fun aplicados(c: Context): Map<String, String> =
        prefs(c).getStringSet(K_APLICADO, emptySet())!!.mapNotNull {
            val i = it.indexOf('=')
            if (i > 0) it.substring(0, i) to it.substring(i + 1) else null
        }.toMap()

    /** Pone y quita los bloqueos según la hora y programa la próxima alarma. Bloquea (fuera del hilo principal). */
    fun revisar(c: Context) {
        val app = c.applicationContext
        programar(app)
        if (!disponible || !Consola.listo(app)) return
        val deben = reglas(app).filter { activa(it) && it.paquete.matches(NOMBRE_PAQUETE) }.map { it.paquete }.toSet()
        val ya = aplicados(app).toMutableMap()
        val ordenes = StringBuilder()
        for (p in deben - ya.keys) {
            val antes = Regex("POST_NOTIFICATION: (\\w+)")
                .find(Consola.ejecutar("appops get $p POST_NOTIFICATION"))?.groupValues?.get(1) ?: "allow"
            ya[p] = if (antes == "ignore") "allow" else antes
            ordenes.append("appops set $p POST_NOTIFICATION ignore; ")
        }
        for (p in ya.keys - deben) {
            val modo = ya.remove(p) ?: "allow"
            if (p.matches(NOMBRE_PAQUETE)) ordenes.append("appops set $p POST_NOTIFICATION $modo; ")
        }
        if (ordenes.isNotEmpty()) Consola.ejecutar(ordenes.toString())
        prefs(app).edit().putStringSet(K_APLICADO, ya.map { "${it.key}=${it.value}" }.toSet()).apply()
    }

    /** Alarma en el próximo inicio o fin de cualquier regla (dentro de una semana). */
    private fun programar(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            c, CODIGO, Intent(c, ReceptorBloqueoApps::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val reglas = reglas(c)
        if (reglas.isEmpty() && aplicados(c).isEmpty()) {
            am.cancel(pi)
            return
        }
        val ahora = LocalDateTime.now()
        val hoy = LocalDate.now()
        val proximo = (0L..7L).flatMap { d ->
            reglas.flatMap { r -> listOf(r.desde, r.hasta).map { hoy.plusDays(d).atStartOfDay().plusMinutes(it.toLong()) } }
        }.filter { it.isAfter(ahora) }.minOrNull() ?: return
        val ms = proximo.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (Programador.puedeAlarmasExactas(c)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }
}

class ReceptorBloqueoApps : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val pendiente = goAsync()
        Thread {
            try {
                BloqueoApps.revisar(contexto)
            } catch (_: Throwable) {
            } finally {
                pendiente.finish()
            }
        }.start()
    }
}
