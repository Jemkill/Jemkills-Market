package com.catapult.dexteca.descarga

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.catapult.dexteca.R
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Seccion
import com.catapult.dexteca.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Qué se quiere descargar (se guarda en el móvil). */
object Ajustes {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("descarga", Context.MODE_PRIVATE)

    fun secciones(ctx: Context): Set<Seccion> =
        prefs(ctx).getStringSet("secciones", null)?.mapNotNull { runCatching { Seccion.valueOf(it) }.getOrNull() }?.toSet()
            ?: Seccion.descargables.toSet()

    fun guardarSecciones(ctx: Context, s: Set<Seccion>) = prefs(ctx).edit().putStringSet("secciones", s.map { it.name }.toSet()).apply()

    fun soloWifi(ctx: Context) = prefs(ctx).getBoolean("solo_wifi", true)
    fun guardarSoloWifi(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("solo_wifi", v).apply()
}

/** Empezar, parar y seguir la descarga. */
object Control {
    private const val NOMBRE = "descarga_wikidex"

    fun empezar(ctx: Context) {
        val peticion = OneTimeWorkRequestBuilder<Descargador>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (Ajustes.soloWifi(ctx)) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.REPLACE, peticion)
    }

    fun parar(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(NOMBRE)
    }

    fun estado(ctx: Context): Flow<WorkInfo?> =
        WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(NOMBRE).map { l -> l.firstOrNull { !it.state.isFinished } ?: l.firstOrNull() }
}

/**
 * La descarga entera, en segundo plano y con notificación: primero la lista de páginas de cada sección,
 * luego cada página (una por segundo, el ritmo que aguanta WikiDex) y a la vez sus imágenes.
 * Se puede parar en cualquier momento: lo ya bajado se queda y al reanudar sigue donde iba.
 */
class Descargador(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    private val almacen = Almacen.de(ctx)
    private var texto = "Preparando…"
    private var paginasHechas = 0
    private var imagenesHechas = 0
    @Volatile private var paginasTerminadas = false

    override suspend fun doWork(): Result {
        val secciones = Ajustes.secciones(applicationContext)
        primerPlano()
        return try {
            // 1. Índice: qué páginas hay y su última revisión (así «Actualizar» solo baja lo que ha cambiado).
            for (s in Seccion.descargables.filter { it in secciones }) {
                avisar("Leyendo la lista de ${s.titulo.lowercase()}…")
                Indice.cargar(almacen, s)
                almacen.avisar()
            }
            almacen.reintentarImagenes()

            // 2. Páginas e imágenes a la vez.
            coroutineScope {
                val imagenes = launch(Dispatchers.IO) { bucleImagenes() }
                try {
                    buclePaginas(secciones + Seccion.OTRAS)
                } finally {
                    paginasTerminadas = true
                }
                imagenes.join()
            }
            almacen.avisar()
            Result.success()
        } catch (e: IOException) {
            almacen.avisar()
            Result.retry()
        }
    }

    private suspend fun buclePaginas(secciones: Set<Seccion>) {
        while (!isStopped) {
            val lote = almacen.pendientes(secciones, 20)
            if (lote.isEmpty()) return
            for (p in lote) {
                if (isStopped) return
                avisar("${p.seccion.titulo}: ${p.titulo}")
                try {
                    val w = Wiki.pagina(id = p.id)
                    val l = Limpieza.limpiar(w.html, w.categorias)
                    almacen.guardarPagina(p.id, maxOf(w.revision, p.revision), l.html, l.tipos, l.generacion, l.clase, l.miniatura)
                    almacen.anotarImagenes(l.imagenes)
                    paginasHechas++
                } catch (e: Wiki.PaginaInexistente) {
                    almacen.fallo(p.id); almacen.fallo(p.id); almacen.fallo(p.id)
                } catch (e: IOException) {
                    throw e
                } catch (e: Exception) {
                    // Una página rara no para la descarga: se apunta el fallo y se sigue (tras 3 fallos se deja).
                    almacen.fallo(p.id)
                }
                if (paginasHechas % 10 == 0) almacen.avisar()
            }
        }
    }

    private suspend fun bucleImagenes() {
        while (!isStopped) {
            val lote = almacen.imagenesPendientes(64)
            if (lote.isEmpty()) {
                if (paginasTerminadas) return
                delay(2_000)
                continue
            }
            // Las imágenes vienen de su propio servidor, que aguanta varias a la vez.
            lote.chunked(16).forEach { grupo ->
                if (isStopped) return
                coroutineScope {
                    grupo.map { url ->
                        async {
                            val estado = try {
                                val f = almacen.archivoImagen(url)
                                if (f.exists() || Wiki.bajarImagen(url, f)) 1 else 2
                            } catch (e: IOException) { 3 }
                            almacen.marcarImagen(url, estado)
                            if (estado == 1) imagenesHechas++
                        }
                    }.awaitAll()
                }
            }
        }
    }

    private suspend fun avisar(t: String) {
        texto = t
        setProgress(workDataOf("texto" to t, "paginas" to paginasHechas, "imagenes" to imagenesHechas))
        if (paginasHechas % 5 == 0) primerPlano()
    }

    private suspend fun primerPlano() {
        // Si el sistema no deja pasar a primer plano (p. ej. al reanudarse sola sin la app abierta) se sigue igual.
        runCatching { setForeground(infoPrimerPlano()) }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = infoPrimerPlano()

    private fun infoPrimerPlano(): ForegroundInfo {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(NotificationChannel(CANAL, "Descarga de WikiDex", NotificationManager.IMPORTANCE_LOW))
        }
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val parar = WorkManager.getInstance(ctx).createCancelPendingIntent(id)
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle("Descargando WikiDex · $paginasHechas páginas, $imagenesHechas imágenes")
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(abrir)
            .setProgress(0, 0, true)
            .addAction(0, "Pausar", parar)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(ID_NOTIFICACION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(ID_NOTIFICACION, n)
    }

    companion object {
        private const val CANAL = "descarga"
        private const val ID_NOTIFICACION = 7_001
    }
}

/** Baja una página suelta al momento (al pulsar un enlace a algo que todavía no está descargado). */
suspend fun bajarAhora(ctx: Context, id: Long? = null, titulo: String? = null): Long? = withContext(Dispatchers.IO) {
    val a = Almacen.de(ctx)
    try {
        val w = Wiki.pagina(id = id, titulo = titulo)
        val existente = a.pagina(w.id)
        if (titulo != null && Almacen.clave(titulo) != Almacen.clave(w.titulo)) a.guardarRedireccion(titulo, w.titulo)
        if (existente == null) a.registrar(w.id, w.titulo, Seccion.OTRAS, w.revision, Indice.ordenNatural(w.titulo))
        val l = Limpieza.limpiar(w.html, w.categorias)
        a.guardarPagina(w.id, w.revision, l.html, l.tipos, l.generacion, l.clase, l.miniatura)
        a.anotarImagenes(l.imagenes)
        a.avisar()
        w.id
    } catch (e: Exception) {
        null
    }
}
