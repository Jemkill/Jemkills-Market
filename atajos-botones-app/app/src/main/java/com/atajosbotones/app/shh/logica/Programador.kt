package com.atajosbotones.app.shh.logica

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.atajosbotones.app.shh.datos.Horario
import com.atajosbotones.app.shh.repo
import com.atajosbotones.app.shh.servicio.ReceptorModo
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** Programación horaria con AlarmManager (sin internet). Solo hay una alarma pendiente: el próximo cambio. */
object Programador {
    const val EXTRA_INICIO = "inicio"
    const val EXTRA_PERFIL = "perfil"
    private const val CODIGO = 100

    val NOMBRES_DIAS = listOf("L", "M", "X", "J", "V", "S", "D")

    data class Cambio(val hora: Long, val inicio: Boolean, val perfilId: Long)

    fun incluye(horario: Horario, dia: DayOfWeek) = horario.dias and (1 shl (dia.value - 1)) != 0

    private fun hora(minutos: Int): LocalTime = LocalTime.of((minutos / 60) % 24, minutos % 60)

    /** Próximo inicio o fin de cualquier horario habilitado después de [ahora]. */
    fun siguiente(horarios: List<Horario>, ahora: ZonedDateTime): Cambio? {
        val hoy = ahora.toLocalDate()
        val candidatos = mutableListOf<Cambio>()
        for (desplazamiento in -1L..7L) {
            val fecha = hoy.plusDays(desplazamiento)
            for (h in horarios) {
                if (!h.habilitado || !incluye(h, fecha.dayOfWeek)) continue
                val inicio = fecha.atTime(hora(h.inicio)).atZone(ahora.zone)
                val fechaFin = if (h.fin > h.inicio) fecha else fecha.plusDays(1)
                val fin = fechaFin.atTime(hora(h.fin)).atZone(ahora.zone)
                if (inicio.isAfter(ahora)) candidatos += Cambio(inicio.toInstant().toEpochMilli(), true, h.perfilId)
                if (fin.isAfter(ahora)) candidatos += Cambio(fin.toInstant().toEpochMilli(), false, h.perfilId)
            }
        }
        // Si coinciden fin e inicio a la misma hora, primero el fin.
        return candidatos.minWithOrNull(compareBy<Cambio> { it.hora }.thenBy { it.inicio })
    }

    private fun intentAlarma(contexto: Context, cambio: Cambio?): PendingIntent {
        val intent = Intent(contexto, ReceptorModo::class.java).setAction(ReceptorModo.ACCION_HORARIO)
        if (cambio != null) {
            intent.putExtra(EXTRA_INICIO, cambio.inicio).putExtra(EXTRA_PERFIL, cambio.perfilId)
        }
        return PendingIntent.getBroadcast(
            contexto, CODIGO, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun puedeAlarmasExactas(contexto: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return contexto.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }

    suspend fun reprogramar(contexto: Context) {
        val app = contexto.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val horarios = app.repo.db.horarios().lista().filter { it.habilitado && it.dias != 0 }
        val cambio = siguiente(horarios, ZonedDateTime.now())
        if (cambio == null) {
            am.cancel(intentAlarma(app, null))
            return
        }
        val pi = intentAlarma(app, cambio)
        try {
            if (puedeAlarmasExactas(app)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cambio.hora, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cambio.hora, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cambio.hora, pi)
        }
    }

    /** Se llama cuando salta la alarma. */
    suspend fun ejecutar(contexto: Context, inicio: Boolean, perfilId: Long) {
        val repo = contexto.repo
        val estado = repo.estado.first()
        if (inicio) {
            if (!estado.activo) ControlModo.activar(contexto, porHorario = true, perfilId = perfilId)
        } else {
            // Solo se desactiva si lo activó el horario: respeta lo que haya hecho el usuario a mano.
            if (estado.activo && estado.porHorario && estado.perfilId == perfilId) ControlModo.desactivar(contexto)
        }
    }

    fun describir(horario: Horario): String {
        val dias = NOMBRES_DIAS.filterIndexed { i, _ -> horario.dias and (1 shl i) != 0 }.joinToString(" ")
        return "%s · %02d:%02d – %02d:%02d".format(
            dias.ifEmpty { "Sin días" },
            horario.inicio / 60, horario.inicio % 60, horario.fin / 60, horario.fin % 60,
        )
    }
}
