package com.atajosbotones.app.tesela.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.atajosbotones.app.tesela.Tesela
import com.atajosbotones.app.tesela.datos.Paletas
import com.atajosbotones.app.tesela.trabajo.ActividadWorker
import com.atajosbotones.app.tesela.trabajo.CalendarioWorker
import com.atajosbotones.app.tesela.trabajo.TiempoWorker
import com.atajosbotones.app.tesela.widgets.Actualizador
import com.atajosbotones.app.tesela.widgets.TipoWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Se abre al colocar un widget (y al reconfigurarlo en Android 12+):
 * elegir colores con vista previa y, si hace falta, ubicación o permiso de calendario.
 */
class ConfigurarWidgetActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Si se sale sin guardar al colocarlo, el launcher descarta el widget.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val tipo = TipoWidget.deWidget(this, widgetId)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID || tipo == null) {
            finish()
            return
        }

        setContent {
            TemaTesela {
                EditorWidget(
                    titulo = "Personaliza el widget",
                    tipo = tipo,
                    paletaInicial = Paletas.de(this, widgetId, tipo),
                    textoGuardar = "Colocar",
                    onCancelar = { finish() },
                    onGuardar = { paleta -> guardar(widgetId, tipo, paleta) },
                    extra = {
                        if (tipo.usaTiempo) SeccionUbicacion()
                        if (tipo.usaAgenda) SeccionPermisoCalendario()
                        if (tipo.usaActividad) SeccionActividad()
                    },
                )
            }
        }
    }

    private fun guardar(widgetId: Int, tipo: TipoWidget, paleta: com.atajosbotones.app.tesela.datos.Paleta) {
        val contexto = applicationContext
        Paletas.guardar(contexto, widgetId, paleta)
        Tesela.alcance.launch(Dispatchers.IO) {
            Actualizador.actualizar(contexto, widgetId, tipo)
            Actualizador.programarMedianoche(contexto)
        }
        if (tipo.usaTiempo) {
            TiempoWorker.programar(contexto)
            TiempoWorker.ahora(contexto)
        }
        if (tipo.usaAgenda) CalendarioWorker.programar(contexto)
        if (tipo.usaActividad) {
            ActividadWorker.programar(contexto)
            ActividadWorker.ahora(contexto)
        }
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}
