package com.tesela.widgets.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tesela.widgets.app
import com.tesela.widgets.datos.Paletas
import com.tesela.widgets.trabajo.CalendarioWorker
import com.tesela.widgets.trabajo.TiempoWorker
import com.tesela.widgets.widgets.Actualizador
import com.tesela.widgets.widgets.TipoWidget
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
                    paletaInicial = Paletas.de(this, widgetId),
                    textoGuardar = "Colocar",
                    onCancelar = { finish() },
                    onGuardar = { paleta -> guardar(widgetId, tipo, paleta) },
                    extra = {
                        if (tipo.usaTiempo) SeccionUbicacion()
                        if (tipo.usaAgenda) SeccionPermisoCalendario()
                    },
                )
            }
        }
    }

    private fun guardar(widgetId: Int, tipo: TipoWidget, paleta: com.tesela.widgets.datos.Paleta) {
        val contexto = applicationContext
        Paletas.guardar(contexto, widgetId, paleta)
        contexto.app.alcance.launch(Dispatchers.IO) {
            Actualizador.actualizar(contexto, widgetId, tipo)
            Actualizador.programarMedianoche(contexto)
        }
        if (tipo.usaTiempo) {
            TiempoWorker.programar(contexto)
            TiempoWorker.ahora(contexto)
        }
        if (tipo.usaAgenda) CalendarioWorker.programar(contexto)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}
