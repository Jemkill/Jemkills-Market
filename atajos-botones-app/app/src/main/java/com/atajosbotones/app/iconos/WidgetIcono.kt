package com.atajosbotones.app.iconos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.atajosbotones.app.R

/** Widget 1×1 «Icono»: la imagen que elija el usuario, que abre una app o un atajo. */
class WidgetIcono : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) {
        ids.forEach { actualizar(contexto, gestor, it) }
    }

    override fun onDeleted(contexto: Context, ids: IntArray) {
        ids.forEach { Iconos.desvincularWidget(contexto, it) }
    }

    companion object {
        fun actualizar(c: Context, gestor: AppWidgetManager, widgetId: Int) {
            val icono = Iconos.porWidget(c, widgetId)
            val vistas = RemoteViews(c.packageName, R.layout.widget_icono)
            val intent: Intent
            if (icono == null) {
                vistas.setImageViewResource(R.id.icono_imagen, R.mipmap.ic_launcher)
                vistas.setTextViewText(R.id.icono_nombre, "Toca para elegir")
                vistas.setViewVisibility(R.id.icono_nombre, View.VISIBLE)
                intent = Intent(c, EditorIconoActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } else {
                val imagen = Iconos.imagenFinal(c, icono.id)
                if (imagen != null) vistas.setImageViewBitmap(R.id.icono_imagen, imagen)
                else vistas.setImageViewResource(R.id.icono_imagen, R.mipmap.ic_launcher)
                vistas.setTextViewText(R.id.icono_nombre, icono.etiqueta)
                vistas.setViewVisibility(R.id.icono_nombre, if (icono.mostrarNombre) View.VISIBLE else View.GONE)
                vistas.setContentDescription(R.id.icono_raiz, icono.etiqueta)
                intent = Iconos.intent(c, icono)
            }
            val pendiente = PendingIntent.getActivity(
                c,
                widgetId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            vistas.setOnClickPendingIntent(R.id.icono_raiz, pendiente)
            gestor.updateAppWidget(widgetId, vistas)
        }

        /** Repinta los widgets que muestran este icono (tras editarlo o borrarlo). */
        fun actualizarIcono(c: Context, iconoId: String) {
            val gestor = AppWidgetManager.getInstance(c) ?: return
            Iconos.widgetsDe(c, iconoId).forEach { actualizar(c, gestor, it) }
        }

        fun actualizarTodos(c: Context) {
            val gestor = AppWidgetManager.getInstance(c) ?: return
            gestor.getAppWidgetIds(ComponentName(c, WidgetIcono::class.java)).forEach { actualizar(c, gestor, it) }
        }
    }
}

/** Avisa cuando el launcher ha colocado el widget que se pidió desde el editor. */
class ReceptorIconoFijado : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val widgetId = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val icono = i.getStringExtra(Iconos.EXTRA_ICONO) ?: return
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) Iconos.asignarWidget(c, icono, widgetId)
    }
}
