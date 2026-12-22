package com.atajosbotones.app.tesela.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.atajosbotones.app.tesela.Tesela
import com.atajosbotones.app.tesela.datos.Paletas
import com.atajosbotones.app.tesela.trabajo.ActividadWorker
import com.atajosbotones.app.tesela.trabajo.CalendarioWorker
import com.atajosbotones.app.tesela.trabajo.TiempoWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Lógica común de todos los widgets; cada subclase solo dice qué tipo es. */
abstract class WidgetBase(private val tipo: TipoWidget) : AppWidgetProvider() {

    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) {
        enSegundoPlano(contexto) { ids.forEach { Actualizador.actualizar(contexto, it, tipo) } }
    }

    override fun onAppWidgetOptionsChanged(contexto: Context, gestor: AppWidgetManager, id: Int, opciones: Bundle) {
        enSegundoPlano(contexto) { Actualizador.actualizar(contexto, id, tipo) }
    }

    override fun onEnabled(contexto: Context) {
        Actualizador.programarMedianoche(contexto)
        if (tipo.usaTiempo) {
            TiempoWorker.programar(contexto)
            TiempoWorker.ahora(contexto)
        }
        if (tipo.usaAgenda) CalendarioWorker.programar(contexto)
        if (tipo.usaActividad) {
            ActividadWorker.programar(contexto)
            ActividadWorker.ahora(contexto)
        }
    }

    override fun onDeleted(contexto: Context, ids: IntArray) {
        ids.forEach { Paletas.borrar(contexto, it) }
    }

    override fun onDisabled(contexto: Context) {
        // Era el último widget de este tipo: si ya no queda ninguno con tiempo, se deja de consultar.
        if (tipo.usaTiempo && !Actualizador.hayWidgetsDeTiempo(contexto)) TiempoWorker.cancelar(contexto)
        if (tipo.usaActividad && !Actualizador.hayWidgetsDeActividad(contexto)) ActividadWorker.cancelar(contexto)
    }

    private fun enSegundoPlano(contexto: Context, bloque: suspend () -> Unit) {
        val pendiente = goAsync()
        Tesela.alcance.launch(Dispatchers.IO) {
            try {
                bloque()
            } catch (e: Exception) {
                Log.w("Tesela", "No se pudo actualizar el widget", e)
            } finally {
                pendiente.finish()
            }
        }
    }
}

class WidgetCalMes : WidgetBase(TipoWidget.CAL_MES)
class WidgetCalMesGrande : WidgetBase(TipoWidget.CAL_MES_GRANDE)
class WidgetCalHoja : WidgetBase(TipoWidget.CAL_HOJA)
class WidgetCalLinea : WidgetBase(TipoWidget.CAL_LINEA)
class WidgetCalAgenda : WidgetBase(TipoWidget.CAL_AGENDA)
class WidgetCalMesHoy : WidgetBase(TipoWidget.CAL_MES_HOY)
class WidgetRelojDigital : WidgetBase(TipoWidget.RELOJ_DIGITAL)
class WidgetRelojFecha : WidgetBase(TipoWidget.RELOJ_FECHA)
class WidgetRelojTiempo : WidgetBase(TipoWidget.RELOJ_TIEMPO)
class WidgetRelojTiempoAncho : WidgetBase(TipoWidget.RELOJ_TIEMPO_ANCHO)
class WidgetRelojHoras : WidgetBase(TipoWidget.RELOJ_HORAS)
class WidgetRelojAnalogico : WidgetBase(TipoWidget.RELOJ_ANALOGICO)
class WidgetRelojAnalogicoTiempo : WidgetBase(TipoWidget.RELOJ_ANALOGICO_TIEMPO)
class WidgetResumen : WidgetBase(TipoWidget.RESUMEN)
class WidgetActividad : WidgetBase(TipoWidget.ACTIVIDAD)
class WidgetActividadLinea : WidgetBase(TipoWidget.ACTIVIDAD_LINEA)
class WidgetActividadAnillos : WidgetBase(TipoWidget.ACTIVIDAD_ANILLOS)
