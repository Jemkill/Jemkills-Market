package com.catapult.seeker.trabajo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.catapult.seeker.R
import com.catapult.seeker.buscar.Texto
import com.catapult.seeker.datos.Deseo
import com.catapult.seeker.datos.Tipo
import com.catapult.seeker.ui.MainActivity

object Avisos {

    private const val CANAL = "precios"

    const val CANAL_BUSQUEDA = "busqueda"

    /** Canal silencioso de la notificación «Buscando precios…» mientras se revisa. */
    fun crearCanalBusqueda(contexto: Context) {
        val canal = NotificationChannel(CANAL_BUSQUEDA, "Búsqueda en curso", NotificationManager.IMPORTANCE_MIN)
        contexto.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    fun crearCanal(contexto: Context) {
        val canal = NotificationChannel(CANAL, "Bajadas de precio", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Avisos cuando algo de tu lista está mejor de precio"
        }
        contexto.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    fun precio(contexto: Context, d: Deseo, motivo: String) {
        if (!NotificationManagerCompat.from(contexto).areNotificationsEnabled()) return
        val mejor = d.mejor ?: return
        val id = d.id.hashCode()
        val abrirApp = PendingIntent.getActivity(
            contexto, id,
            Intent(contexto, MainActivity::class.java).putExtra(MainActivity.EXTRA_DESEO, d.id)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val emoji = if (d.tipo == Tipo.VUELO) "✈️" else "🛒"
        val n = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle("$emoji ${d.nombre}: ${Texto.euros(mejor.precio)} en ${mejor.tienda}")
            .setContentText(motivo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(motivo + if (mejor.detalle.isNotBlank()) "\n${mejor.detalle}" else ""))
            .setContentIntent(abrirApp)
            .setAutoCancel(true)
            .setColor(0xFF0F766E.toInt())
        if (mejor.url.startsWith("http")) {
            val web = PendingIntent.getActivity(
                contexto, id + 1, Intent(Intent.ACTION_VIEW, Uri.parse(mejor.url)),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            n.addAction(0, "Ver en ${mejor.tienda}", web)
        }
        runCatching { NotificationManagerCompat.from(contexto).notify(id, n.build()) }
    }
}
