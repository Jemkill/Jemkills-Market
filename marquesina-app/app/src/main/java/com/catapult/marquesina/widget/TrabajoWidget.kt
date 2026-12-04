package com.catapult.marquesina.widget

import android.content.Context
import android.os.PowerManager
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.catapult.marquesina.datos.ApiSantander
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Repositorio
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Descarga los tiempos de las paradas favoritas y los deja en el widget. Se vuelve a programar sola cada
 * «intervalo» minutos (Ajustes); con la pantalla apagada no descarga nada, solo espera a la siguiente vuelta.
 *
 * Se alternan dos nombres de trabajo para que la siguiente vuelta no cancele a la que está terminando.
 */
class TrabajoWidget(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val ids = GlanceAppWidgetManager(ctx).getGlanceIds(WidgetFavoritos::class.java)
        if (ids.isEmpty()) return Result.success()

        val forzado = inputData.getBoolean(FORZADO, false)
        val encendida = ctx.getSystemService(PowerManager::class.java)?.isInteractive ?: true
        if (forzado || encendida) {
            val json = runCatching { generar(ctx) }.getOrElse { e ->
                JSONObject().put("t", System.currentTimeMillis()).put("error", "Sin conexión (${e.message})")
                    .put("paradas", JSONArray()).toString()
            }
            ids.forEach { id ->
                updateAppWidgetState(ctx, id) { it[WidgetFavoritos.DATOS] = json }
                WidgetFavoritos().update(ctx, id)
            }
        }

        val minutos = Preferencias.ajustes(ctx).first().intervaloWidget.coerceAtLeast(1)
        val siguiente = if (tags.contains(NOMBRE_A)) NOMBRE_B else NOMBRE_A
        programar(ctx, siguiente, minutos * 60_000L, forzado = false)
        return Result.success()
    }

    /** JSON con lo que pinta el widget. Si una parada falla, se deja con lo que haya de las demás. */
    private suspend fun generar(ctx: Context): String = coroutineScope {
        val favoritos = Preferencias.favoritosAhora(ctx).filter { it.enWidget }
        val ajustes = Preferencias.ajustes(ctx).first()
        val tarjeta = Preferencias.tarjeta(ctx).first()
        val red = Repositorio.cargar(ctx)
        val fallos = java.util.concurrent.atomic.AtomicInteger()
        val paradas = favoritos.map { f ->
            async {
                val est = runCatching { ApiSantander.estimacionesDe(f.numero) }.getOrElse { fallos.incrementAndGet(); emptyList() }
                val lineas = est
                    .filter { f.lineas.isEmpty() || it.linea in f.lineas }
                    .filter { it.llegada1 != null }
                    .take(ajustes.lineasPorParadaWidget)
                JSONObject().apply {
                    put("n", f.numero)
                    put("nombre", f.alias.ifBlank { red?.paradas?.get(f.numero)?.nombre ?: "Parada ${f.numero}" })
                    put("lineas", JSONArray().apply {
                        lineas.forEach { e ->
                            put(JSONObject().apply {
                                put("l", e.linea)
                                put("d", e.destino1)
                                put("t1", e.llegada1 ?: 0L)
                                if (ajustes.segundaLlegada) put("t2", e.llegada2 ?: 0L)
                            })
                        }
                    })
                }
            }
        }.awaitAll()
        val finTransbordo = if (tarjeta.transbordoDesde > 0) tarjeta.transbordoDesde + ajustes.minutosTransbordo * 60_000L else 0L
        JSONObject().apply {
            put("t", System.currentTimeMillis())
            put("paradas", JSONArray(paradas))
            if (tarjeta.configurada) put("saldo", tarjeta.saldo)
            put("transbordo", finTransbordo)
            if (fallos.get() > 0 && fallos.get() == favoritos.size) put("error", "No se han podido descargar los tiempos")
        }.toString()
    }

    companion object {
        private const val NOMBRE_A = "widget_tiempos_a"
        private const val NOMBRE_B = "widget_tiempos_b"
        private const val FORZADO = "forzado"

        private fun programar(context: Context, nombre: String, retrasoMs: Long, forzado: Boolean) {
            val peticion = OneTimeWorkRequestBuilder<TrabajoWidget>()
                .setInitialDelay(retrasoMs, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf(FORZADO to forzado))
                .addTag(nombre)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(nombre, ExistingWorkPolicy.REPLACE, peticion)
        }

        /** Arranca (o reinicia) el ciclo de actualización del widget. */
        fun lanzar(context: Context, inmediato: Boolean) {
            if (!WidgetFavoritos.hayWidgets(context)) return
            WorkManager.getInstance(context).cancelUniqueWork(NOMBRE_B)
            programar(context, NOMBRE_A, 0L, forzado = inmediato)
        }

        fun parar(context: Context) {
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(NOMBRE_A)
                cancelUniqueWork(NOMBRE_B)
            }
        }
    }
}
