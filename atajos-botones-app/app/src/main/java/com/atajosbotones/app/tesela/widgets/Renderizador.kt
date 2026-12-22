package com.atajosbotones.app.tesela.widgets

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.RemoteViews
import com.atajosbotones.app.R
import com.atajosbotones.app.tesela.datos.Actividad
import com.atajosbotones.app.tesela.datos.Agenda
import com.atajosbotones.app.tesela.datos.AlmacenTiempo
import com.atajosbotones.app.tesela.datos.CodigosTiempo
import com.atajosbotones.app.tesela.datos.DatosActividad
import com.atajosbotones.app.tesela.datos.Paleta
import com.atajosbotones.app.tesela.datos.Pictogramas
import com.atajosbotones.app.tesela.datos.opaco
import com.atajosbotones.app.tesela.ui.MainActivity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Construye los RemoteViews de cada widget con su paleta. Se usa tanto para el widget real
 * como para la vista previa dentro de la app ([vistaPrevia] = true: sin acciones al tocar).
 */
object Renderizador {

    // Zonas tocables: el código de cada PendingIntent es widgetId * 8 + zona (deben ser distintos).
    private const val ZONA_TODO = 0
    private const val ZONA_HORA = 1
    private const val ZONA_FECHA = 2
    private const val ZONA_TIEMPO = 3

    /** Eventos que caben en la mitad derecha de «Mes y hoy» (4×2); el resto se resume en «+N más». */
    private const val MAX_HOY = 3

    /** Columnas de la previsión por horas (5×2). */
    private const val COLUMNAS_HORAS = 6

    fun construir(
        contexto: Context,
        tipo: TipoWidget,
        paleta: Paleta,
        widgetId: Int,
        vistaPrevia: Boolean = false,
    ): RemoteViews {
        val rv = RemoteViews(contexto.packageName, tipo.layout)
        val p = Pintor(contexto, rv, paleta.resuelta(contexto), widgetId, vistaPrevia)
        p.fondo()
        when (tipo) {
            TipoWidget.CAL_MES, TipoWidget.CAL_MES_GRANDE -> p.calendarioMes()
            TipoWidget.CAL_HOJA -> {
                p.texto(R.id.hoja_numero)
                p.acento(R.id.hoja_semana)
                p.secundario(R.id.hoja_mes)
                p.alTocar(R.id.raiz, ZONA_TODO) { Aperturas.calendario(it) }
            }
            TipoWidget.CAL_LINEA -> {
                p.acento(R.id.linea_numero)
                p.texto(R.id.linea_semana)
                p.secundario(R.id.linea_mes)
                p.alTocar(R.id.raiz, ZONA_TODO) { Aperturas.calendario(it) }
            }
            TipoWidget.CAL_AGENDA -> p.agenda()
            TipoWidget.CAL_MES_HOY -> {
                p.calendarioMes()
                p.eventosDeHoy()
            }
            TipoWidget.RELOJ_DIGITAL -> {
                p.texto(R.id.hora)
                p.alTocar(R.id.raiz, ZONA_HORA) { Aperturas.reloj(it) }
            }
            TipoWidget.RELOJ_FECHA -> {
                p.texto(R.id.hora)
                p.acento(R.id.fecha_semana)
                p.secundario(R.id.fecha_dia)
                p.alTocar(R.id.raiz, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.zona_fecha, ZONA_FECHA) { Aperturas.calendario(it) }
            }
            TipoWidget.RELOJ_TIEMPO, TipoWidget.RELOJ_TIEMPO_ANCHO -> {
                p.texto(R.id.hora)
                p.acento(R.id.fecha)
                p.alTocar(R.id.raiz, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.hora, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.fecha, ZONA_FECHA) { Aperturas.calendario(it) }
                p.tiempo(ZONA_TIEMPO)
            }
            TipoWidget.RELOJ_HORAS -> {
                p.texto(R.id.hora)
                p.acento(R.id.fecha)
                p.alTocar(R.id.raiz, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.hora, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.fecha, ZONA_FECHA) { Aperturas.calendario(it) }
                p.tiempo(ZONA_TIEMPO)
                p.previsionPorHoras(ZONA_TIEMPO)
            }
            TipoWidget.RESUMEN -> {
                p.texto(R.id.hora)
                p.acento(R.id.fecha)
                p.alTocar(R.id.raiz, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.zona_hora, ZONA_HORA) { Aperturas.reloj(it) }
                p.tiempo(ZONA_TIEMPO)
                p.proximosConPictograma()
            }
            TipoWidget.ACTIVIDAD, TipoWidget.ACTIVIDAD_LINEA, TipoWidget.ACTIVIDAD_ANILLOS -> p.actividad(tipo)
            TipoWidget.RELOJ_ANALOGICO, TipoWidget.RELOJ_ANALOGICO_TIEMPO -> {
                p.relojAnalogico()
                p.alTocar(R.id.raiz, ZONA_HORA) { Aperturas.reloj(it) }
                p.alTocar(R.id.zona_hora, ZONA_HORA) { Aperturas.reloj(it) }
                if (tipo.usaTiempo) p.tiempo(ZONA_TIEMPO)
            }
        }
        return rv
    }

    private class Pintor(
        val contexto: Context,
        val rv: RemoteViews,
        val paleta: Paleta,
        val widgetId: Int,
        val vistaPrevia: Boolean,
    ) {
        val paquete: String = contexto.packageName

        fun fondo() {
            rv.setInt(R.id.fondo, "setColorFilter", opaco(paleta.fondo))
            rv.setInt(R.id.fondo, "setImageAlpha", (paleta.opacidad * 255 / 100).coerceIn(0, 255))
        }

        fun texto(id: Int) = rv.setTextColor(id, paleta.texto)
        fun secundario(id: Int) = rv.setTextColor(id, paleta.textoSecundario())
        fun acento(id: Int) = rv.setTextColor(id, paleta.acento)
        fun tenir(id: Int, color: Int) = rv.setInt(id, "setColorFilter", color)

        fun alTocar(id: Int, zona: Int, intent: (Context) -> Intent) {
            if (vistaPrevia) return
            rv.setOnClickPendingIntent(id, Aperturas.pendiente(contexto, widgetId * 8 + zona, intent(contexto)))
        }

        // ---------- Calendario de mes ----------

        fun calendarioMes() {
            val hoy = LocalDate.now()
            val locale = Locale.getDefault()
            val nombreMes = hoy.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                .replaceFirstChar { it.titlecase(locale) }
            rv.setTextViewText(R.id.cal_titulo, "$nombreMes ${hoy.year}")
            acento(R.id.cal_titulo)

            rv.removeAllViews(R.id.cal_cuadricula)

            // Cabecera L M X J V S D (la semana empieza en lunes).
            val cabecera = RemoteViews(paquete, R.layout.tesela_cal_fila)
            DayOfWeek.values().forEach { dia ->
                val celda = RemoteViews(paquete, R.layout.tesela_cal_celda)
                celda.setTextViewText(R.id.celda_texto, dia.getDisplayName(TextStyle.NARROW, locale).uppercase(locale))
                celda.setTextColor(R.id.celda_texto, paleta.textoSecundario(0.6f))
                cabecera.addView(R.id.cal_fila, celda)
            }
            rv.addView(R.id.cal_cuadricula, cabecera)

            val primero = hoy.withDayOfMonth(1)
            val hueco = primero.dayOfWeek.value - 1
            val semanas = (hueco + hoy.lengthOfMonth() + 6) / 7
            val inicio = primero.minusDays(hueco.toLong())
            for (s in 0 until semanas) {
                val fila = RemoteViews(paquete, R.layout.tesela_cal_fila)
                for (d in 0 until 7) {
                    val fecha = inicio.plusDays((s * 7 + d).toLong())
                    val celda: RemoteViews
                    if (fecha == hoy) {
                        celda = RemoteViews(paquete, R.layout.tesela_cal_celda_hoy)
                        celda.setInt(R.id.celda_circulo, "setColorFilter", paleta.acento)
                        celda.setTextColor(R.id.celda_texto, paleta.sobreAcento())
                    } else {
                        celda = RemoteViews(paquete, R.layout.tesela_cal_celda)
                        val delMes = fecha.month == hoy.month
                        celda.setTextColor(
                            R.id.celda_texto,
                            if (delMes) paleta.texto else paleta.textoSecundario(0.3f),
                        )
                    }
                    celda.setTextViewText(R.id.celda_texto, fecha.dayOfMonth.toString())
                    fila.addView(R.id.cal_fila, celda)
                }
                rv.addView(R.id.cal_cuadricula, fila)
            }
            alTocar(R.id.raiz, ZONA_TODO) { Aperturas.calendario(it) }
        }

        // ---------- Agenda ----------

        fun agenda() {
            acento(R.id.agenda_numero)
            texto(R.id.agenda_semana)
            secundario(R.id.agenda_mes)
            secundario(R.id.agenda_vacio)
            rv.removeAllViews(R.id.agenda_lista)

            if (!Agenda.tienePermiso(contexto)) {
                rv.setViewVisibility(R.id.agenda_vacio, View.VISIBLE)
                rv.setTextViewText(R.id.agenda_vacio, "Toca aquí para permitir que Catapult lea tu calendario")
                alTocar(R.id.raiz, ZONA_TODO) { Aperturas.app(it, MainActivity.SECCION_AJUSTES) }
                return
            }

            val eventos = Agenda.proximos(contexto)
            if (eventos.isEmpty()) {
                rv.setViewVisibility(R.id.agenda_vacio, View.VISIBLE)
                rv.setTextViewText(R.id.agenda_vacio, "Sin eventos en los próximos 14 días")
            } else {
                rv.setViewVisibility(R.id.agenda_vacio, View.GONE)
                eventos.forEach { e -> rv.addView(R.id.agenda_lista, filaEvento(e.titulo, Agenda.cuando(contexto, e))) }
            }
            alTocar(R.id.raiz, ZONA_TODO) { Aperturas.calendario(it) }
        }

        private fun filaEvento(titulo: String, cuando: String): RemoteViews =
            RemoteViews(paquete, R.layout.tesela_agenda_evento).apply {
                setInt(R.id.evento_barra, "setColorFilter", paleta.acento)
                setTextViewText(R.id.evento_titulo, titulo)
                setTextColor(R.id.evento_titulo, paleta.texto)
                setTextViewText(R.id.evento_cuando, cuando)
                setTextColor(R.id.evento_cuando, paleta.textoSecundario())
            }

        // ---------- Mes y hoy: mitad derecha ----------

        fun eventosDeHoy() {
            tenir(R.id.hoy_separador, paleta.textoSecundario(0.25f))
            acento(R.id.hoy_titulo)
            secundario(R.id.hoy_vacio)
            secundario(R.id.hoy_mas)
            rv.removeAllViews(R.id.hoy_lista)
            rv.setViewVisibility(R.id.hoy_mas, View.GONE)

            val hoy = LocalDate.now()
            val locale = Locale.getDefault()
            val semana = hoy.dayOfWeek.getDisplayName(TextStyle.FULL, locale).replaceFirstChar { it.titlecase(locale) }
            rv.setTextViewText(R.id.hoy_titulo, "Hoy · $semana ${hoy.dayOfMonth}")

            if (vistaPrevia) {
                // En la vista previa de la app no se leen eventos reales: se muestran dos de ejemplo.
                rv.setViewVisibility(R.id.hoy_vacio, View.GONE)
                rv.addView(R.id.hoy_lista, filaEvento("Reunión de equipo", "10:00"))
                rv.addView(R.id.hoy_lista, filaEvento("Gimnasio", "19:30"))
                return
            }

            if (!Agenda.tienePermiso(contexto)) {
                rv.setViewVisibility(R.id.hoy_vacio, View.VISIBLE)
                rv.setTextViewText(R.id.hoy_vacio, "Toca aquí para permitir que Catapult lea tu calendario")
                alTocar(R.id.raiz, ZONA_TODO) { Aperturas.app(it, MainActivity.SECCION_AJUSTES) }
                return
            }

            val eventos = Agenda.deHoy(contexto)
            if (eventos.isEmpty()) {
                rv.setViewVisibility(R.id.hoy_vacio, View.VISIBLE)
                rv.setTextViewText(R.id.hoy_vacio, "Nada programado para hoy")
                return
            }
            rv.setViewVisibility(R.id.hoy_vacio, View.GONE)
            val visibles = eventos.take(MAX_HOY)
            visibles.forEach { e -> rv.addView(R.id.hoy_lista, filaEvento(e.titulo, Agenda.horaDeHoy(contexto, e))) }
            val resto = eventos.size - visibles.size
            if (resto > 0) {
                rv.setViewVisibility(R.id.hoy_mas, View.VISIBLE)
                rv.setTextViewText(R.id.hoy_mas, if (resto == 1) "+1 evento más" else "+$resto eventos más")
            }
        }

        // ---------- Resumen: los 3 próximos eventos, sean del día que sean, con su pictograma ----------

        fun proximosConPictograma() {
            tenir(R.id.res_separador, paleta.textoSecundario(0.25f))
            secundario(R.id.res_vacio)
            rv.removeAllViews(R.id.res_lista)

            fun fila(titulo: String, cuando: String) = RemoteViews(paquete, R.layout.tesela_evento_icono).apply {
                setInt(R.id.evento_circulo, "setColorFilter", paleta.acento)
                setImageViewResource(R.id.evento_icono, Pictogramas.de(titulo))
                setInt(R.id.evento_icono, "setColorFilter", paleta.sobreAcento())
                setTextViewText(R.id.evento_titulo, titulo)
                setTextColor(R.id.evento_titulo, paleta.texto)
                setTextViewText(R.id.evento_cuando, cuando)
                setTextColor(R.id.evento_cuando, paleta.textoSecundario())
            }

            if (vistaPrevia) {
                rv.setViewVisibility(R.id.res_vacio, View.GONE)
                rv.addView(R.id.res_lista, fila("Cumpleaños de Ana", "Mañana · Todo el día"))
                rv.addView(R.id.res_lista, fila("Reunión con el cliente", "vie 10:00"))
                rv.addView(R.id.res_lista, fila("Partido de fútbol", "sáb 18:30"))
                return
            }
            if (!Agenda.tienePermiso(contexto)) {
                rv.setViewVisibility(R.id.res_vacio, View.VISIBLE)
                rv.setTextViewText(R.id.res_vacio, "Toca aquí para permitir que Catapult lea tu calendario")
                alTocar(R.id.zona_eventos, ZONA_FECHA) { Aperturas.app(it, MainActivity.SECCION_AJUSTES) }
                return
            }
            val eventos = Agenda.proximos(contexto, maximo = 3, dias = 366)
            if (eventos.isEmpty()) {
                rv.setViewVisibility(R.id.res_vacio, View.VISIBLE)
                rv.setTextViewText(R.id.res_vacio, "Sin eventos próximos")
            } else {
                rv.setViewVisibility(R.id.res_vacio, View.GONE)
                eventos.forEach { e -> rv.addView(R.id.res_lista, fila(e.titulo, Agenda.cuando(contexto, e))) }
            }
            alTocar(R.id.zona_eventos, ZONA_FECHA) { Aperturas.calendario(it) }
        }

        // ---------- Actividad: anillos de calorías, ejercicio y pasos ----------

        fun actividad(tipo: TipoWidget) {
            val permiso = vistaPrevia || Actividad.tienePermiso(contexto)
            val d = if (vistaPrevia) DatosActividad.EJEMPLO else Actividad.datos(contexto)
            val o = Actividad.objetivos(contexto)
            val colores = Anillos.colores(contexto, paleta)
            val partes = listOf(
                d.kcal.toFloat() / o.kcal.coerceAtLeast(1),
                d.minutos.toFloat() / o.minutos.coerceAtLeast(1),
                d.pasos.toFloat() / o.pasos.coerceAtLeast(1),
            )
            rv.setImageViewBitmap(R.id.act_anillos, Anillos.dibujar(partes, colores))
            rv.setContentDescription(
                R.id.act_anillos,
                "${d.kcal} de ${o.kcal} kilocalorías, ${d.minutos} de ${o.minutos} minutos de ejercicio, ${d.pasos} de ${o.pasos} pasos",
            )
            // Sin permiso: al tocar, a los ajustes de los widgets, donde se da.
            alTocar(R.id.raiz, ZONA_TODO) {
                if (permiso) Aperturas.fit(it) else Aperturas.app(it, MainActivity.SECCION_AJUSTES)
            }
            if (tipo == TipoWidget.ACTIVIDAD_ANILLOS) return

            fun num(n: Int) = String.format(Locale("es", "ES"), "%,d", n)
            val valores = listOf(R.id.act_kcal, R.id.act_minutos, R.id.act_pasos)
            valores.forEachIndexed { i, id -> rv.setTextColor(id, colores[i].fin) }
            if (tipo == TipoWidget.ACTIVIDAD_LINEA) {
                rv.setTextViewText(R.id.act_kcal, if (permiso) num(d.kcal) else "–")
                rv.setTextViewText(R.id.act_minutos, if (permiso) num(d.minutos) else "–")
                rv.setTextViewText(R.id.act_pasos, if (permiso) num(d.pasos) else "–")
            } else {
                fun valor(n: Int, meta: Int, unidad: String) = SpannableStringBuilder(if (permiso) num(n) else "–").apply {
                    val i = length
                    append("/${num(meta)} $unidad")
                    setSpan(RelativeSizeSpan(0.68f), i, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                rv.setTextViewText(R.id.act_kcal, valor(d.kcal, o.kcal, "KCAL"))
                rv.setTextViewText(R.id.act_minutos, valor(d.minutos, o.minutos, "MIN"))
                rv.setTextViewText(R.id.act_pasos, valor(d.pasos, o.pasos, ""))
                texto(R.id.act_t_kcal)
                texto(R.id.act_t_minutos)
                texto(R.id.act_t_pasos)
                rv.setTextViewText(
                    R.id.act_t_pasos,
                    when {
                        !permiso -> "Pasos · toca para conectar"
                        d.metros > 0 -> String.format(Locale("es", "ES"), "Pasos · %.1f km", d.metros / 1000f)
                        else -> "Pasos"
                    },
                )
            }
            if (tipo == TipoWidget.ACTIVIDAD_LINEA) {
                secundario(R.id.act_t_kcal)
                secundario(R.id.act_t_minutos)
                secundario(R.id.act_t_pasos)
            }
        }

        // ---------- Reloj analógico ----------

        fun relojAnalogico() {
            tenir(R.id.esfera, paleta.textoSecundario(0.85f))
            if (Build.VERSION.SDK_INT >= 31) {
                // Android 12+: las agujas se pueden teñir. En Android 10–11 quedan blancas.
                rv.setColorStateList(R.id.reloj_analogico, "setHourHandTintList", ColorStateList.valueOf(paleta.texto))
                rv.setColorStateList(R.id.reloj_analogico, "setMinuteHandTintList", ColorStateList.valueOf(paleta.acento))
            }
        }

        // ---------- Previsión por horas ----------

        fun previsionPorHoras(zona: Int) {
            rv.removeAllViews(R.id.horas_lista)
            secundario(R.id.horas_vacio)
            val lugar = AlmacenTiempo.lugar(contexto)
            val horas = AlmacenTiempo.lectura(contexto)?.horasDesde(System.currentTimeMillis()).orEmpty().take(COLUMNAS_HORAS)

            if (horas.isEmpty()) {
                rv.setViewVisibility(R.id.horas_lista, View.GONE)
                rv.setViewVisibility(R.id.horas_vacio, View.VISIBLE)
                rv.setTextViewText(
                    R.id.horas_vacio,
                    if (lugar == null) "Toca para elegir ubicación" else "La previsión por horas aparecerá al actualizar el tiempo",
                )
            } else {
                rv.setViewVisibility(R.id.horas_vacio, View.GONE)
                rv.setViewVisibility(R.id.horas_lista, View.VISIBLE)
                val formato = DateTimeFormatter.ofPattern(
                    "H:mm", // siempre 24 h (el usuario no quiere 12 h aunque el móvil esté en «automático»)
                    Locale.getDefault(),
                )
                val zonaHoraria = ZoneId.systemDefault()
                // Si ninguna hora trae lluvia apreciable, sin esa fila: más sitio para lo demás.
                val conLluvia = horas.any { (it.probLluvia ?: 0) >= 10 }
                horas.forEach { h ->
                    val columna = RemoteViews(paquete, R.layout.tesela_hora_columna)
                    columna.setTextViewText(
                        R.id.columna_hora,
                        Instant.ofEpochMilli(h.instante).atZone(zonaHoraria).format(formato),
                    )
                    columna.setTextColor(R.id.columna_hora, paleta.textoSecundario())
                    columna.setImageViewResource(R.id.columna_icono, CodigosTiempo.icono(h.codigo, h.esDeDia))
                    columna.setInt(R.id.columna_icono, "setColorFilter", paleta.acento)
                    columna.setTextViewText(R.id.columna_temp, h.temperaturaTexto)
                    columna.setTextColor(R.id.columna_temp, paleta.texto)
                    // Probabilidad de lluvia solo si es apreciable; si no, la fila queda vacía y alineada.
                    val lluvia = h.probLluvia?.takeIf { it >= 10 }
                    columna.setTextViewText(R.id.columna_lluvia, lluvia?.let { "$it %" } ?: " ")
                    columna.setTextColor(R.id.columna_lluvia, paleta.acento)
                    if (!conLluvia) columna.setViewVisibility(R.id.columna_lluvia, View.GONE)
                    rv.addView(R.id.horas_lista, columna)
                }
            }

            alTocar(R.id.zona_horas, zona) {
                if (lugar == null) Aperturas.app(it, MainActivity.SECCION_TIEMPO) else Aperturas.tiempo(it)
            }
        }

        // ---------- Tiempo ----------

        fun tiempo(zona: Int) {
            val lectura = AlmacenTiempo.lectura(contexto)
            val lugar = AlmacenTiempo.lugar(contexto)

            if (lectura != null) {
                rv.setImageViewResource(R.id.tiempo_icono, CodigosTiempo.icono(lectura.codigo, lectura.esDeDia))
                rv.setTextViewText(R.id.tiempo_temp, lectura.temperaturaTexto)
                rv.setTextViewText(R.id.tiempo_descripcion, CodigosTiempo.descripcion(lectura.codigo))
                rv.setTextViewText(R.id.tiempo_minmax, lectura.minMaxTexto ?: "")
            } else {
                rv.setImageViewResource(R.id.tiempo_icono, R.drawable.tesela_ic_t_nube)
                rv.setTextViewText(R.id.tiempo_temp, "--°")
                rv.setTextViewText(
                    R.id.tiempo_descripcion,
                    if (lugar == null) "Toca para elegir ubicación" else "Actualizando…",
                )
                rv.setTextViewText(R.id.tiempo_minmax, "")
            }
            rv.setTextViewText(R.id.tiempo_lugar, lugar?.nombreCorto ?: "")

            tenir(R.id.tiempo_icono, paleta.acento)
            texto(R.id.tiempo_temp)
            texto(R.id.tiempo_descripcion)
            secundario(R.id.tiempo_minmax)
            secundario(R.id.tiempo_lugar)

            alTocar(R.id.zona_tiempo, zona) {
                if (lugar == null) Aperturas.app(it, MainActivity.SECCION_TIEMPO) else Aperturas.tiempo(it)
            }
        }
    }
}
