package com.atajosbotones.app.auriculares

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.atajosbotones.app.R
import com.atajosbotones.app.ui.MainActivity
import kotlin.math.roundToInt

/** Widget «Batería AirPods» al estilo del de iOS. La imagen la dibuja [DibujoAirPods]. */
class WidgetAuriculares : AppWidgetProvider() {
    override fun onUpdate(contexto: Context, gestor: AppWidgetManager, ids: IntArray) {
        ids.forEach { actualizar(contexto, gestor, it) }
    }

    override fun onAppWidgetOptionsChanged(contexto: Context, gestor: AppWidgetManager, id: Int, opciones: Bundle?) {
        actualizar(contexto, gestor, id)
    }

    companion object {
        /** Más de dos minutos sin noticias y sin conexión: se pinta algo apagado. */
        private const val ANTIGUO_MS = 2 * 60_000L

        fun actualizarTodos(contexto: Context) {
            val gestor = AppWidgetManager.getInstance(contexto) ?: return
            gestor.getAppWidgetIds(ComponentName(contexto, WidgetAuriculares::class.java))
                .forEach { actualizar(contexto, gestor, it) }
        }

        fun actualizar(contexto: Context, gestor: AppWidgetManager, id: Int) {
            val o = gestor.getAppWidgetOptions(id)
            val densidad = contexto.resources.displayMetrics.density
            // En vertical, el ancho es el mínimo y el alto el máximo.
            var ancho = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) * densidad).roundToInt()
            var alto = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110) * densidad).roundToInt()
            // Tope de tamaño para no pasar el límite de memoria de los widgets.
            val escala = minOf(1f, 900f / ancho.coerceAtLeast(1), 600f / alto.coerceAtLeast(1))
            ancho = (ancho * escala).roundToInt()
            alto = (alto * escala).roundToInt()

            val estado = Auriculares.estado.value ?: PrefsAuriculares.ultimo(contexto)
            val antiguo = estado == null ||
                (!Auriculares.conectadosFlujo.value && System.currentTimeMillis() - estado.hora > ANTIGUO_MS)
            val imagen = DibujoAirPods.dibujar(ancho, alto, estado, PrefsAuriculares.leer(contexto).paletaWidget, antiguo)

            val vistas = RemoteViews(contexto.packageName, R.layout.widget_auriculares)
            vistas.setImageViewBitmap(R.id.widget_auriculares_imagen, imagen)
            vistas.setContentDescription(
                R.id.widget_auriculares_imagen,
                estado?.let { Auriculares.resumen(it) } ?: "Sin datos de los AirPods",
            )
            val abrir = PendingIntent.getActivity(
                contexto, 931,
                Intent(contexto, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_ABRIR, Auriculares.DESTINO)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            vistas.setOnClickPendingIntent(R.id.widget_auriculares_raiz, abrir)
            try {
                gestor.updateAppWidget(id, vistas)
            } catch (_: Exception) {
            }
        }
    }
}
