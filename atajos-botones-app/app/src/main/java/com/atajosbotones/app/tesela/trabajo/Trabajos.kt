package com.atajosbotones.app.tesela.trabajo

import android.content.Context
import android.provider.CalendarContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.atajosbotones.app.tesela.datos.Actividad
import com.atajosbotones.app.tesela.datos.Agenda
import com.atajosbotones.app.tesela.widgets.Actualizador
import java.util.concurrent.TimeUnit

/** Consulta el tiempo cada 30 minutos (solo con red) mientras haya widgets que lo muestren. */
class TiempoWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        if (!Actualizador.hayWidgetsDeTiempo(applicationContext)) return Result.success()
        return when (ServicioTiempo.actualizar(applicationContext, buscarUbicacion = false)) {
            ResultadoTiempo.SinRed -> if (runAttemptCount < 3) Result.retry() else Result.success()
            else -> Result.success()
        }
    }

    companion object {
        private const val PERIODICO = "tiempo-periodico"
        private const val INMEDIATO = "tiempo-ahora"

        private val conRed = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun programar(contexto: Context) {
            val peticion = PeriodicWorkRequestBuilder<TiempoWorker>(30, TimeUnit.MINUTES)
                .setConstraints(conRed)
                .build()
            WorkManager.getInstance(contexto)
                .enqueueUniquePeriodicWork(PERIODICO, ExistingPeriodicWorkPolicy.KEEP, peticion)
        }

        fun ahora(contexto: Context) {
            val peticion = OneTimeWorkRequestBuilder<TiempoWorker>().setConstraints(conRed).build()
            WorkManager.getInstance(contexto).enqueueUniqueWork(INMEDIATO, ExistingWorkPolicy.REPLACE, peticion)
        }

        fun cancelar(contexto: Context) {
            WorkManager.getInstance(contexto).cancelUniqueWork(PERIODICO)
        }
    }
}

/**
 * Se dispara cuando cambia algo en el calendario del móvil (evento nuevo, editado o borrado)
 * y redibuja los widgets de agenda. Después se vuelve a programar para el siguiente cambio.
 */
class CalendarioWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        Actualizador.actualizarTodos(applicationContext) { it.usaAgenda }
        if (Actualizador.hayWidgetsDeAgenda(applicationContext)) programar(applicationContext, encadenar = true)
        return Result.success()
    }

    companion object {
        private const val NOMBRE = "calendario-cambios"

        fun programar(contexto: Context, encadenar: Boolean = false) {
            if (!Agenda.tienePermiso(contexto)) return
            val restricciones = Constraints.Builder()
                .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
                .setTriggerContentMaxDelay(60, TimeUnit.SECONDS)
                .build()
            val peticion = OneTimeWorkRequestBuilder<CalendarioWorker>().setConstraints(restricciones).build()
            WorkManager.getInstance(contexto).enqueueUniqueWork(
                NOMBRE,
                // Desde dentro del propio trabajo se encadena el siguiente; desde fuera, no se duplica.
                if (encadenar) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,
                peticion,
            )
        }
    }
}

/** Relee la actividad (Health Connect) cada 15 minutos mientras haya widgets de anillos. */
class ActividadWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        if (!Actualizador.hayWidgetsDeActividad(applicationContext)) return Result.success()
        Actividad.leer(applicationContext)
        Actualizador.actualizarTodos(applicationContext) { it.usaActividad }
        return Result.success()
    }

    companion object {
        private const val PERIODICO = "actividad-periodico"
        private const val INMEDIATO = "actividad-ahora"

        fun programar(contexto: Context) {
            WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(
                PERIODICO,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ActividadWorker>(15, TimeUnit.MINUTES).build(),
            )
        }

        fun ahora(contexto: Context) {
            WorkManager.getInstance(contexto)
                .enqueueUniqueWork(INMEDIATO, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ActividadWorker>().build())
        }

        fun cancelar(contexto: Context) {
            WorkManager.getInstance(contexto).cancelUniqueWork(PERIODICO)
        }
    }
}
