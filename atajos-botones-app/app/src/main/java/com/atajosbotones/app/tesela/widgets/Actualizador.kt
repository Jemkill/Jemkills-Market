package com.atajosbotones.app.tesela.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import com.atajosbotones.app.tesela.Tesela
import com.atajosbotones.app.tesela.datos.Paletas
import com.atajosbotones.app.tesela.trabajo.ActividadWorker
import com.atajosbotones.app.tesela.trabajo.CalendarioWorker
import com.atajosbotones.app.tesela.trabajo.TiempoWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class WidgetColocado(val id: Int, val tipo: TipoWidget)

object Actualizador {

    fun colocados(contexto: Context): List<WidgetColocado> {
        val gestor = AppWidgetManager.getInstance(contexto) ?: return emptyList()
        return TipoWidget.entries.flatMap { tipo ->
            gestor.getAppWidgetIds(ComponentName(contexto, tipo.clase)).map { WidgetColocado(it, tipo) }
        }
    }

    fun hayWidgetsDeTiempo(contexto: Context) = colocados(contexto).any { it.tipo.usaTiempo }
    fun hayWidgetsDeAgenda(contexto: Context) = colocados(contexto).any { it.tipo.usaAgenda }
    fun hayWidgetsDeActividad(contexto: Context) = colocados(contexto).any { it.tipo.usaActividad }

    fun actualizar(contexto: Context, widgetId: Int, tipo: TipoWidget) {
        val gestor = AppWidgetManager.getInstance(contexto) ?: return
        val paleta = Paletas.de(contexto, widgetId, tipo)
        val opciones = gestor.getAppWidgetOptions(widgetId)
        fun para(ancho: Float, alto: Float) =
            Renderizador.construir(contexto, tipo.adaptado(ancho, alto), paleta, widgetId)

        // Android 12+: el launcher indica los tamaños reales y elige el diseño adecuado al redimensionar.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val tamanos = BundleCompat.getParcelableArrayList(
                opciones, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java,
            )
            if (!tamanos.isNullOrEmpty()) {
                val porTamano = tamanos.distinct().take(16).associateWith { para(it.width, it.height) }
                gestor.updateAppWidget(widgetId, RemoteViews(porTamano))
                return
            }
        }
        // Resto de launchers: ancho mínimo y alto máximo (en vertical), o el diseño elegido si no hay datos.
        val ancho = opciones.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val alto = opciones.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val vistas = if (ancho > 0 && alto > 0) {
            para(ancho.toFloat(), alto.toFloat())
        } else {
            Renderizador.construir(contexto, tipo, paleta, widgetId)
        }
        gestor.updateAppWidget(widgetId, vistas)
    }

    /** Llamar fuera del hilo principal (lee el calendario). */
    fun actualizarTodos(contexto: Context, filtro: (TipoWidget) -> Boolean = { true }) {
        colocados(contexto).filter { filtro(it.tipo) }.forEach {
            runCatching { actualizar(contexto, it.id, it.tipo) }
                .onFailure { e -> Log.w("Tesela", "Widget ${it.id}", e) }
        }
    }

    fun actualizarTodosEnSegundoPlano(contexto: Context, filtro: (TipoWidget) -> Boolean = { true }) {
        Tesela.alcance.launch(Dispatchers.IO) { actualizarTodos(contexto, filtro) }
    }

    /** Aviso inexacto poco después de medianoche para redibujar el mes y la agenda. */
    fun programarMedianoche(contexto: Context) {
        val alarmas = contexto.getSystemService(AlarmManager::class.java) ?: return
        val zona = ZoneId.systemDefault()
        val manana = LocalDate.now(zona).plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli() + 30_000L
        val pendiente = PendingIntent.getBroadcast(
            contexto,
            0,
            Intent(contexto, ReceptorSistema::class.java).setAction(ReceptorSistema.ACCION_MEDIANOCHE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarmas.set(AlarmManager.RTC, manana, pendiente)
    }

    /** Todo lo que debe estar en marcha según los widgets colocados (al abrir la app, tras reiniciar…). */
    fun ponerAlDia(contexto: Context) {
        programarMedianoche(contexto)
        if (hayWidgetsDeTiempo(contexto)) TiempoWorker.programar(contexto) else TiempoWorker.cancelar(contexto)
        if (hayWidgetsDeAgenda(contexto)) CalendarioWorker.programar(contexto)
        if (hayWidgetsDeActividad(contexto)) ActividadWorker.programar(contexto) else ActividadWorker.cancelar(contexto)
    }
}

/** Cambios de hora, zona horaria, idioma, reinicio y el aviso de medianoche. */
class ReceptorSistema : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val pendiente = goAsync()
        Tesela.alcance.launch(Dispatchers.IO) {
            try {
                Actualizador.ponerAlDia(contexto)
                Actualizador.actualizarTodos(contexto)
            } finally {
                pendiente.finish()
            }
        }
    }

    companion object {
        const val ACCION_MEDIANOCHE = "com.atajosbotones.app.tesela.MEDIANOCHE"
    }
}
