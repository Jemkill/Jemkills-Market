package com.atajosbotones.app.tesela.datos

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

data class Evento(
    val titulo: String,
    val inicio: Long,
    val fin: Long,
    val todoElDia: Boolean,
)

/** Próximos eventos del calendario del móvil (solo lectura; nada sale del teléfono). */
object Agenda {
    fun tienePermiso(contexto: Context): Boolean =
        contexto.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun proximos(contexto: Context, maximo: Int = 6, dias: Long = 14): List<Evento> {
        if (!tienePermiso(contexto)) return emptyList()
        val zona = ZoneId.systemDefault()
        val ahora = System.currentTimeMillis()
        val hoy = LocalDate.now(zona)
        // Desde ayer: los eventos de «todo el día» se guardan en UTC y podrían empezar antes de la medianoche local.
        val desde = hoy.minusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()
        val hasta = hoy.plusDays(dias + 1).atStartOfDay(zona).toInstant().toEpochMilli()

        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, desde)
            ContentUris.appendId(it, hasta)
        }.build()
        val columnas = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val eventos = mutableListOf<Evento>()
        runCatching {
            contexto.contentResolver.query(
                uri,
                columnas,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val titulo = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "(Sin título)"
                    val inicio = cursor.getLong(1)
                    val fin = cursor.getLong(2)
                    val todoElDia = cursor.getInt(3) == 1
                    val sigueVigente = if (todoElDia) {
                        diaUtc(fin) > hoy // el fin de un evento de todo el día es exclusivo
                    } else {
                        fin > ahora
                    }
                    if (sigueVigente) eventos += Evento(titulo, inicio, fin, todoElDia)
                }
            }
        }
        return eventos
            .sortedBy { if (it.todoElDia) diaUtc(it.inicio).atStartOfDay(zona).toInstant().toEpochMilli() else it.inicio }
            .take(maximo)
    }

    /** Eventos que quedan hoy: los de todo el día y los que empiezan antes de medianoche y aún no han acabado. */
    fun deHoy(contexto: Context): List<Evento> {
        val zona = ZoneId.systemDefault()
        val hoy = LocalDate.now(zona)
        val manana = hoy.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()
        return proximos(contexto, maximo = 50, dias = 1).filter {
            if (it.todoElDia) diaUtc(it.inicio) <= hoy else it.inicio < manana
        }
    }

    /** Solo la hora, para la lista de hoy: «10:30», «Todo el día», «Ahora · hasta 12:00». */
    fun horaDeHoy(contexto: Context, e: Evento): String = cuando(contexto, e).removePrefix("Hoy · ")

    /** «Hoy · 10:30», «Mañana · Todo el día», «jue 3 dic · 18:00», «Ahora · hasta 12:00». */
    fun cuando(contexto: Context, e: Evento): String {
        val zona = ZoneId.systemDefault()
        val hoy = LocalDate.now(zona)
        // Siempre 24 h, aunque el móvil tenga el formato en «automático».
        val formatoHora = java.text.SimpleDateFormat("H:mm", java.util.Locale.getDefault())
        val dia = if (e.todoElDia) diaUtc(e.inicio).let { if (it < hoy) hoy else it }
        else Instant.ofEpochMilli(e.inicio).atZone(zona).toLocalDate()
        val ahora = System.currentTimeMillis()

        if (!e.todoElDia && e.inicio <= ahora) return "Ahora · hasta ${formatoHora.format(Date(e.fin))}"

        val nombreDia = when (dia) {
            hoy -> "Hoy"
            hoy.plusDays(1) -> "Mañana"
            else -> dia.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
        }
        val hora = if (e.todoElDia) "Todo el día" else formatoHora.format(Date(e.inicio))
        return "$nombreDia · $hora"
    }

    private fun diaUtc(milis: Long): LocalDate = Instant.ofEpochMilli(milis).atZone(ZoneOffset.UTC).toLocalDate()
}
