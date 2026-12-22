package com.atajosbotones.app.tesela.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import com.atajosbotones.app.R

enum class Familia(val titulo: String) {
    CALENDARIO("Calendario"),
    RELOJ("Reloj"),
    ACTIVIDAD("Actividad"),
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
    val usaActividad: Boolean = false,
) {
    CAL_MES(R.string.tesela_w_cal_mes_nombre, R.string.tesela_w_cal_mes_descripcion, Familia.CALENDARIO,
        R.layout.tesela_widget_cal_mes, 2, 2, WidgetCalMes::class.java),
    CAL_MES_GRANDE(R.string.tesela_w_cal_mes_grande_nombre, R.string.tesela_w_cal_mes_grande_descripcion, Familia.CALENDARIO,
        R.layout.tesela_widget_cal_mes, 4, 3, WidgetCalMesGrande::class.java),
    CAL_HOJA(R.string.tesela_w_cal_hoja_nombre, R.string.tesela_w_cal_hoja_descripcion, Familia.CALENDARIO,
        R.layout.tesela_widget_cal_hoja, 2, 2, WidgetCalHoja::class.java),
    CAL_LINEA(R.string.tesela_w_cal_linea_nombre, R.string.tesela_w_cal_linea_descripcion, Familia.CALENDARIO,
        R.layout.tesela_widget_cal_linea, 4, 1, WidgetCalLinea::class.java),
    CAL_AGENDA(R.string.tesela_w_cal_agenda_nombre, R.string.tesela_w_cal_agenda_descripcion, Familia.CALENDARIO,
        R.layout.tesela_widget_cal_agenda, 4, 2, WidgetCalAgenda::class.java, usaAgenda = true),
    CAL_MES_HOY(R.string.tesela_w_cal_mes_hoy_nombre, R.string.tesela_w_cal_mes_hoy_descripcion, Familia.CALENDARIO,
        R.layout.tesela_widget_cal_mes_hoy, 4, 2, WidgetCalMesHoy::class.java, usaAgenda = true),

    RELOJ_DIGITAL(R.string.tesela_w_reloj_digital_nombre, R.string.tesela_w_reloj_digital_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_digital, 2, 1, WidgetRelojDigital::class.java),
    RELOJ_FECHA(R.string.tesela_w_reloj_fecha_nombre, R.string.tesela_w_reloj_fecha_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_fecha, 4, 1, WidgetRelojFecha::class.java),
    RELOJ_TIEMPO(R.string.tesela_w_reloj_tiempo_nombre, R.string.tesela_w_reloj_tiempo_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_tiempo, 2, 2, WidgetRelojTiempo::class.java, usaTiempo = true),
    RELOJ_TIEMPO_ANCHO(R.string.tesela_w_reloj_tiempo_ancho_nombre, R.string.tesela_w_reloj_tiempo_ancho_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_tiempo_ancho, 4, 2, WidgetRelojTiempoAncho::class.java, usaTiempo = true),
    RELOJ_HORAS(R.string.tesela_w_reloj_horas_nombre, R.string.tesela_w_reloj_horas_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_horas, 5, 2, WidgetRelojHoras::class.java, usaTiempo = true),
    RELOJ_ANALOGICO(R.string.tesela_w_reloj_analogico_nombre, R.string.tesela_w_reloj_analogico_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_analogico, 2, 2, WidgetRelojAnalogico::class.java),
    RELOJ_ANALOGICO_TIEMPO(R.string.tesela_w_reloj_analogico_tiempo_nombre, R.string.tesela_w_reloj_analogico_tiempo_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_reloj_analogico_tiempo, 2, 2, WidgetRelojAnalogicoTiempo::class.java, usaTiempo = true),
    RESUMEN(R.string.tesela_w_resumen_nombre, R.string.tesela_w_resumen_descripcion, Familia.RELOJ,
        R.layout.tesela_widget_resumen, 4, 2, WidgetResumen::class.java, usaTiempo = true, usaAgenda = true),

    ACTIVIDAD(R.string.tesela_w_actividad_nombre, R.string.tesela_w_actividad_descripcion, Familia.ACTIVIDAD,
        R.layout.tesela_widget_actividad, 4, 2, WidgetActividad::class.java, usaActividad = true),
    ACTIVIDAD_LINEA(R.string.tesela_w_actividad_linea_nombre, R.string.tesela_w_actividad_linea_descripcion, Familia.ACTIVIDAD,
        R.layout.tesela_widget_actividad_linea, 3, 1, WidgetActividadLinea::class.java, usaActividad = true),
    ACTIVIDAD_ANILLOS(R.string.tesela_w_actividad_anillos_nombre, R.string.tesela_w_actividad_anillos_descripcion, Familia.ACTIVIDAD,
        R.layout.tesela_widget_actividad_anillos, 2, 2, WidgetActividadAnillos::class.java, usaActividad = true);

    fun nombre(contexto: Context): String = contexto.getString(nombreRes)
    fun descripcion(contexto: Context): String = contexto.getString(descripcionRes)

    /** Tamaño aproximado en dp para la vista previa dentro de la app. */
    val anchoVistaPrevia: Int get() = celdasAncho * 70 + (celdasAncho - 1) * 8
    val altoVistaPrevia: Int get() = celdasAlto * 70 + (celdasAlto - 1) * 8

    /**
     * Diseño que se dibuja cuando el usuario redimensiona el widget a [ancho]×[alto] dp: si el estilo
     * elegido no cabe, se usa uno de la misma familia que sí quepa; si cabe, se mantiene.
     */
    fun adaptado(ancho: Float, alto: Float): TipoWidget {
        val bajo = alto < 100f // una fila
        val estrecho = ancho < 180f // menos de unas 3 columnas
        return when (this) {
            CAL_MES_HOY -> when {
                bajo -> if (ancho < 150f) CAL_HOJA else CAL_LINEA
                ancho < 120f -> CAL_HOJA
                ancho < 230f -> CAL_MES // sin sitio para las dos mitades: solo el mes
                else -> this
            }
            CAL_MES, CAL_MES_GRANDE, CAL_AGENDA -> when {
                bajo -> if (ancho < 150f) CAL_HOJA else CAL_LINEA
                this == CAL_AGENDA && estrecho -> CAL_MES
                ancho < 120f -> CAL_HOJA
                else -> this
            }
            CAL_HOJA -> if (bajo && ancho >= 150f) CAL_LINEA else this
            CAL_LINEA -> if (!bajo && ancho < 150f) CAL_HOJA else this
            RELOJ_DIGITAL -> if (!estrecho) RELOJ_FECHA else this
            RELOJ_FECHA -> if (estrecho) RELOJ_DIGITAL else this
            RELOJ_TIEMPO, RELOJ_TIEMPO_ANCHO -> when {
                bajo -> if (estrecho) RELOJ_DIGITAL else RELOJ_FECHA
                ancho >= 230f -> RELOJ_TIEMPO_ANCHO
                else -> RELOJ_TIEMPO
            }
            RELOJ_HORAS -> when {
                bajo -> if (estrecho) RELOJ_DIGITAL else RELOJ_FECHA
                ancho < 230f -> RELOJ_TIEMPO
                else -> this
            }
            RESUMEN -> when {
                bajo -> if (estrecho) RELOJ_DIGITAL else RELOJ_FECHA
                ancho < 230f -> RELOJ_TIEMPO
                else -> this
            }
            ACTIVIDAD, ACTIVIDAD_LINEA, ACTIVIDAD_ANILLOS -> when {
                ancho < 150f -> ACTIVIDAD_ANILLOS
                alto < 85f -> ACTIVIDAD_LINEA
                this == ACTIVIDAD_ANILLOS && ancho < 230f -> this
                else -> if (ancho < 190f) ACTIVIDAD_ANILLOS else ACTIVIDAD
            }
            RELOJ_ANALOGICO -> if (bajo) RELOJ_DIGITAL else this
            RELOJ_ANALOGICO_TIEMPO -> when {
                bajo -> if (estrecho) RELOJ_DIGITAL else RELOJ_FECHA
                else -> this
            }
        }
    }

    companion object {
        fun deClase(nombreClase: String): TipoWidget? = entries.firstOrNull { it.clase.name == nombreClase }

        fun deWidget(contexto: Context, widgetId: Int): TipoWidget? {
            val info = AppWidgetManager.getInstance(contexto)?.getAppWidgetInfo(widgetId) ?: return null
            return deClase(info.provider.className)
        }
    }
}
