package com.catapult.seeker.trabajo

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.catapult.seeker.R
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.catapult.seeker.buscar.Revisor
import com.catapult.seeker.datos.Ajustes
import com.catapult.seeker.datos.Almacen
import java.util.concurrent.TimeUnit

/** Revisión de toda la lista en segundo plano (WorkManager sigue aunque se cierre la app o se reinicie el móvil). */
class TrabajoRevision(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result {
        Ajustes.iniciar(applicationContext)
        com.catapult.seeker.buscar.Cupo.iniciar(applicationContext)
        Almacen.iniciar(applicationContext)
        // En primer plano (con su notificación): si no, HyperOS mata la búsqueda en cuanto se sale de la app.
        runCatching { setForeground(enPrimerPlano()) }
        val id = inputData.getString(Programador.ID)
        if (id != null) Revisor.revisar(applicationContext, id) else Revisor.revisarTodo(applicationContext)
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = enPrimerPlano()

    private fun enPrimerPlano(): ForegroundInfo {
        Avisos.crearCanalBusqueda(applicationContext)
        val n = NotificationCompat.Builder(applicationContext, Avisos.CANAL_BUSQUEDA)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle("Buscando precios…")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIF_BUSQUEDA, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIF_BUSQUEDA, n)
    }

    private companion object { const val NOTIF_BUSQUEDA = 7_001 }
}

object Programador {

    private const val PERIODICO = "revision_periodica"
    private const val AHORA = "revision_ahora"

    private fun condiciones() = Constraints.Builder()
        .setRequiredNetworkType(if (Ajustes.actual.soloConWifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .build()

    /** (Re)programa la revisión cada X horas según los ajustes. */
    fun programar(contexto: Context, reiniciar: Boolean = false) {
        val horas = Ajustes.actual.intervaloHoras.toLong().coerceAtLeast(1)
        val pedido = PeriodicWorkRequestBuilder<TrabajoRevision>(horas, TimeUnit.HOURS)
            .setConstraints(condiciones())
            .setInitialDelay(horas, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(
            PERIODICO,
            if (reiniciar) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            pedido,
        )
    }

    /** Revisa toda la lista ya, aunque se salga de la app. */
    fun revisarAhora(contexto: Context) {
        val pedido = OneTimeWorkRequestBuilder<TrabajoRevision>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(contexto).enqueueUniqueWork(AHORA, ExistingWorkPolicy.KEEP, pedido)
    }

    fun trabajando(contexto: Context) = WorkManager.getInstance(contexto).getWorkInfosForUniqueWorkFlow(AHORA)

    const val ID = "id"

    /** Revisa un solo deseo ya (al crearlo o con el botón de su ficha). */
    fun revisarUno(contexto: Context, id: String) {
        val pedido = OneTimeWorkRequestBuilder<TrabajoRevision>()
            .setInputData(workDataOf(ID to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(contexto).enqueueUniqueWork("uno_$id", ExistingWorkPolicy.KEEP, pedido)
    }

    fun trabajandoUno(contexto: Context, id: String) = WorkManager.getInstance(contexto).getWorkInfosForUniqueWorkFlow("uno_$id")
}
