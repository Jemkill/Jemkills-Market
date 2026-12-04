package com.catapult.marquesina

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.ui.MainActivity
import com.catapult.marquesina.widget.WidgetFavoritos
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Cuenta atrás del transbordo gratis: una notificación fija con el tiempo que queda (la cuenta el propio sistema) y
 * un aviso cuando quedan 5 minutos.
 */
object Transbordo {

    private const val CANAL = "transbordo"
    private const val CANAL_AVISO = "transbordo_aviso"
    const val ID_NOTIFICACION = 940_001
    private const val ID_AVISO = 940_002
    private const val TRABAJO = "aviso_transbordo"

    fun crearCanal(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Cuenta atrás del transbordo", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Tiempo que queda para subir gratis a otro autobús"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_AVISO, "Aviso de fin del transbordo", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avisa cuando quedan pocos minutos de transbordo gratis"
            }
        )
    }

    private fun puedeNotificar(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED ||
            android.os.Build.VERSION.SDK_INT < 33

    private fun abrirApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_PESTANA, "TARJETA")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Pone la notificación y programa el aviso. Llamar después de pagar o empezar el transbordo. */
    suspend fun programar(context: Context) {
        val desde = Preferencias.tarjeta(context).first().transbordoDesde
        val minutos = Preferencias.ajustes(context).first().minutosTransbordo
        val fin = desde + minutos * 60_000L
        val queda = fin - System.currentTimeMillis()
        WidgetFavoritos.actualizarAhora(context)
        if (desde == 0L || queda <= 0) {
            cancelar(context)
            return
        }
        if (puedeNotificar(context)) {
            val n = NotificationCompat.Builder(context, CANAL)
                .setSmallIcon(R.drawable.ic_bus)
                .setContentTitle("Transbordo gratis")
                .setContentText("Hasta las ${com.catapult.marquesina.ui.hora(fin)}")
                .setWhen(fin)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(queda)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(abrirApp(context))
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(ID_NOTIFICACION, n) }
        }
        val aviso = queda - 5 * 60_000L
        val wm = WorkManager.getInstance(context)
        if (aviso > 0) {
            wm.enqueueUniqueWork(
                TRABAJO, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<AvisoTransbordo>().setInitialDelay(aviso, TimeUnit.MILLISECONDS).build(),
            )
        } else {
            wm.cancelUniqueWork(TRABAJO)
        }
    }

    fun cancelar(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_NOTIFICACION)
        WorkManager.getInstance(context).cancelUniqueWork(TRABAJO)
    }

    class AvisoTransbordo(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val ctx = applicationContext
            val desde = Preferencias.tarjeta(ctx).first().transbordoDesde
            val fin = desde + Preferencias.ajustes(ctx).first().minutosTransbordo * 60_000L
            val queda = fin - System.currentTimeMillis()
            if (desde != 0L && queda > 0 && puedeNotificar(ctx)) {
                val n = NotificationCompat.Builder(ctx, CANAL_AVISO)
                    .setSmallIcon(R.drawable.ic_bus)
                    .setContentTitle("Quedan ${(queda + 30_000) / 60_000} min de transbordo gratis")
                    .setContentText("Si vas a coger otro autobús, súbete antes de las ${com.catapult.marquesina.ui.hora(fin)}")
                    .setAutoCancel(true)
                    .setTimeoutAfter(queda)
                    .setContentIntent(abrirApp(ctx))
                    .build()
                runCatching { NotificationManagerCompat.from(ctx).notify(ID_AVISO, n) }
            }
            return Result.success()
        }
    }
}
