package com.catapult.seeker.trabajo

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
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
        Almacen.iniciar(applicationContext)
        val id = inputData.getString(Programador.ID)
        if (id != null) Revisor.revisar(applicationContext, id) else Revisor.revisarTodo(applicationContext)
        return Result.success()
    }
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
