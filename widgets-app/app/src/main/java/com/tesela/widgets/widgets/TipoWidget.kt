package com.tesela.widgets.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import com.tesela.widgets.R

enum class Familia(val titulo: String) {
    CALENDARIO("Calendario"),
    RELOJ("Reloj"),
}

/** Cada estilo/tamaño es un proveedor distinto: así aparece por separado en el selector de widgets. */
enum class TipoWidget(
    val nombreRes: Int,
    val descripcionRes: Int,
    val familia: Familia,
    val layout: Int,
    val celdasAncho: Int,
    val celdasAlto: Int,
    val clase: Class<out AppWidgetProvider>,
    val usaTiempo: Boolean = false,
    val usaAgenda: Boolean = false,
) {
    CAL_MES(R.string.w_cal_mes_nombre, R.string.w_cal_mes_descripcion, Familia.CALENDARIO,
        R.layout.widget_cal_mes, 2, 2, WidgetCalMes::class.java),
    CAL_MES_GRANDE(R.string.w_cal_mes_grande_nombre, R.string.w_cal_mes_grande_descripcion, Familia.CALENDARIO,
        R.layout.widget_cal_mes, 4, 3, WidgetCalMesGrande::class.java),
    CAL_HOJA(R.string.w_cal_hoja_nombre, R.string.w_cal_hoja_descripcion, Familia.CALENDARIO,
        R.layout.widget_cal_hoja, 2, 2, WidgetCalHoja::class.java),
    CAL_LINEA(R.string.w_cal_linea_nombre, R.string.w_cal_linea_descripcion, Familia.CALENDARIO,
        R.layout.widget_cal_linea, 4, 1, WidgetCalLinea::class.java),
    CAL_AGENDA(R.string.w_cal_agenda_nombre, R.string.w_cal_agenda_descripcion, Familia.CALENDARIO,
        R.layout.widget_cal_agenda, 4, 2, WidgetCalAgenda::class.java, usaAgenda = true),

    RELOJ_DIGITAL(R.string.w_reloj_digital_nombre, R.string.w_reloj_digital_descripcion, Familia.RELOJ,
        R.layout.widget_reloj_digital, 2, 1, WidgetRelojDigital::class.java),
    RELOJ_FECHA(R.string.w_reloj_fecha_nombre, R.string.w_reloj_fecha_descripcion, Familia.RELOJ,
        R.layout.widget_reloj_fecha, 4, 1, WidgetRelojFecha::class.java),
    RELOJ_TIEMPO(R.string.w_reloj_tiempo_nombre, R.string.w_reloj_tiempo_descripcion, Familia.RELOJ,
        R.layout.widget_reloj_tiempo, 2, 2, WidgetRelojTiempo::class.java, usaTiempo = true),
    RELOJ_TIEMPO_ANCHO(R.string.w_reloj_tiempo_ancho_nombre, R.string.w_reloj_tiempo_ancho_descripcion, Familia.RELOJ,
        R.layout.widget_reloj_tiempo_ancho, 4, 2, WidgetRelojTiempoAncho::class.java, usaTiempo = true),
    RELOJ_ANALOGICO(R.string.w_reloj_analogico_nombre, R.string.w_reloj_analogico_descripcion, Familia.RELOJ,
        R.layout.widget_reloj_analogico, 2, 2, WidgetRelojAnalogico::class.java),
    RELOJ_ANALOGICO_TIEMPO(R.string.w_reloj_analogico_tiempo_nombre, R.string.w_reloj_analogico_tiempo_descripcion, Familia.RELOJ,
        R.layout.widget_reloj_analogico_tiempo, 2, 2, WidgetRelojAnalogicoTiempo::class.java, usaTiempo = true);

    fun nombre(contexto: Context): String = contexto.getString(nombreRes)
    fun descripcion(contexto: Context): String = contexto.getString(descripcionRes)

    /** Tamaño aproximado en dp para la vista previa dentro de la app. */
    val anchoVistaPrevia: Int get() = celdasAncho * 70 + (celdasAncho - 1) * 8
    val altoVistaPrevia: Int get() = celdasAlto * 70 + (celdasAlto - 1) * 8

    companion object {
        fun deClase(nombreClase: String): TipoWidget? = entries.firstOrNull { it.clase.name == nombreClase }

        fun deWidget(contexto: Context, widgetId: Int): TipoWidget? {
            val info = AppWidgetManager.getInstance(contexto)?.getAppWidgetInfo(widgetId) ?: return null
            return deClase(info.provider.className)
        }
    }
}
