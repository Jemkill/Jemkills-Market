package com.atajosbotones.app.escudo

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/** Actualiza las listas de bloqueo una vez al día, cuando hay conexión. */
class Actualizador : JobService() {

    companion object {
        private const val ID = 7001

        fun programar(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java)
            if (js.getPendingJob(ID) != null) return
            js.schedule(
                JobInfo.Builder(ID, ComponentName(c, Actualizador::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(24 * 60 * 60 * 1000L)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            val error = Listas.actualizar(applicationContext)
            // Si no se bajó nada (sin conexión real), reintentar más tarde.
            jobFinished(params, error != null && Prefs.l(this, Prefs.DOMINIOS_EN_LISTAS) == 0L)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
