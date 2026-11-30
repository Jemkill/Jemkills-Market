package com.atajosbotones.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.atajosbotones.app.R
import com.atajosbotones.app.app
import com.atajosbotones.app.ui.EjecutarActivity
import kotlinx.coroutines.launch

/** Widget de pantalla de inicio: un botón que ejecuta el atajo elegido al colocarlo. */
class WidgetAtajo : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) {
        val pendiente = goAsync()
        contexto.app.alcance.launch {
            try {
                ids.forEach { actualizar(contexto, gestor, it) }
            } finally {
                pendiente.finish()
            }
        }
    }

    override fun onDeleted(contexto: Context, ids: IntArray) {
        val pendiente = goAsync()
        contexto.app.alcance.launch {
            try {
                ids.forEach { contexto.app.preferencias.quitarWidget(it) }
            } finally {
                pendiente.finish()
            }
        }
    }

    companion object {
        suspend fun actualizar(contexto: Context, gestor: AppWidgetManager, widgetId: Int) {
            val app = contexto.app
            val mapeo = app.preferencias.widgetAsignado(widgetId)?.let { app.repo.obtener(it) }
            val vistas = RemoteViews(contexto.packageName, R.layout.widget_atajo)
            vistas.setTextViewText(R.id.widget_nombre, mapeo?.nombre ?: "Toca para elegir atajo")

            val intent = if (mapeo != null) {
                EjecutarActivity.intent(contexto, mapeo.id)
            } else {
                Intent(contexto, ConfigWidgetActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            }
            val pendiente = PendingIntent.getActivity(
                contexto,
                widgetId,
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            vistas.setOnClickPendingIntent(R.id.widget_raiz, pendiente)
            gestor.updateAppWidget(widgetId, vistas)
        }

        /** Refresca todos los widgets (tras editar o borrar un atajo). */
        suspend fun actualizarTodos(contexto: Context) {
            val gestor = AppWidgetManager.getInstance(contexto) ?: return
            gestor.getAppWidgetIds(ComponentName(contexto, WidgetAtajo::class.java))
                .forEach { actualizar(contexto, gestor, it) }
        }
    }
}
