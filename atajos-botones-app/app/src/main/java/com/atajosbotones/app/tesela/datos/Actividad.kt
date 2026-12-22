package com.atajosbotones.app.tesela.datos

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsGroupedByDurationResponse
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.AggregationType
import android.health.connect.datatypes.DataOrigin
import android.health.connect.datatypes.DistanceRecord
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.StepsRecord
import android.health.connect.datatypes.TotalCaloriesBurnedRecord
import android.os.Build
import android.os.OutcomeReceiver
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import com.atajosbotones.app.tesela.Tesela
import com.atajosbotones.app.tesela.widgets.Actualizador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Lo que llevas hoy. Las calorías son las totales del día (con las de reposo), como en Google Fit. */
data class DatosActividad(
    val kcal: Int = 0,
    val minutos: Int = 0,
    val pasos: Int = 0,
    val metros: Int = 0,
    /** Cuándo se leyeron (0 = nunca). */
    val momento: Long = 0,
    /** true = son los de Google Fit; false = Fit no ha mandado nada hoy y se usan los de las demás apps. */
    val deFit: Boolean = false,
) {
    companion object {
        val EJEMPLO = DatosActividad(1540, 24, 6240, 4300, 1, true)
    }
}

data class ObjetivosActividad(val kcal: Int = 2000, val minutos: Int = 30, val pasos: Int = 8000)

/**
 * Actividad de hoy para los widgets de anillos. Google Fit no deja leer sus datos directamente: los comparte
 * en Health Connect («Conexión Salud»), que en Android 14+ es parte del sistema (sin librerías). Hace falta que
 * Fit esté conectado a Health Connect y que el usuario dé permiso de lectura a Catapult.
 */
object Actividad {
    const val FIT = "com.google.android.apps.fitness"
    const val SEGUNDO_PLANO = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    val PERMISOS = arrayOf(
        "android.permission.health.READ_STEPS",
        "android.permission.health.READ_DISTANCE",
        "android.permission.health.READ_TOTAL_CALORIES_BURNED",
        "android.permission.health.READ_EXERCISE",
    )

    /** Un minuto con al menos estos pasos cuenta como ejercicio (andar normal son unos 100). */
    private const val PASOS_MINUTO_ACTIVO = 60L

    private val turno = Mutex()

    private fun prefs(c: Context) = c.getSharedPreferences("tesela_actividad", Context.MODE_PRIVATE)

    val disponible get() = Build.VERSION.SDK_INT >= 34

    private fun tiene(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun tienePermiso(c: Context) = disponible && tiene(c, PERMISOS[0])
    fun tieneTodos(c: Context) = disponible && PERMISOS.all { tiene(c, it) }
    fun enSegundoPlano(c: Context) = tiene(c, SEGUNDO_PLANO)

    fun objetivos(c: Context): ObjetivosActividad = prefs(c).let {
        val d = ObjetivosActividad()
        ObjetivosActividad(it.getInt("obj_kcal", d.kcal), it.getInt("obj_minutos", d.minutos), it.getInt("obj_pasos", d.pasos))
    }

    fun guardarObjetivos(c: Context, o: ObjetivosActividad) = prefs(c).edit {
        putInt("obj_kcal", o.kcal)
        putInt("obj_minutos", o.minutos)
        putInt("obj_pasos", o.pasos)
    }

    /** Lo último leído hoy; a partir de medianoche, a cero hasta la siguiente lectura. */
    fun datos(c: Context): DatosActividad {
        val p = prefs(c)
        if (p.getString("dia", null) != LocalDate.now().toString()) return DatosActividad()
        return DatosActividad(
            p.getInt("kcal", 0), p.getInt("minutos", 0), p.getInt("pasos", 0), p.getInt("metros", 0),
            p.getLong("momento", 0), p.getBoolean("fit", false),
        )
    }

    /** Lee Health Connect y guarda el resultado. Si falla (o no hay permiso), se queda lo que había. */
    suspend fun leer(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 34 || !tienePermiso(c)) return false
        return turno.withLock {
            try {
                val hoy = LocalDate.now()
                val deFit = leerDe(c, FIT)
                val d = if (deFit.pasos > 0 || deFit.kcal > 0) deFit.copy(deFit = true) else leerDe(c, null)
                prefs(c).edit {
                    putString("dia", hoy.toString())
                    putInt("kcal", d.kcal)
                    putInt("minutos", d.minutos)
                    putInt("pasos", d.pasos)
                    putInt("metros", d.metros)
                    putLong("momento", System.currentTimeMillis())
                    putBoolean("fit", d.deFit)
                }
                true
            } catch (e: Exception) {
                Log.w("Catapult", "actividad: no se ha podido leer Health Connect", e)
                false
            }
        }
    }

    /** Al volver a la pantalla de inicio: con algún widget puesto y más de un minuto desde la última lectura. */
    fun alVolver(contexto: Context) {
        if (!disponible) return
        val c = contexto.applicationContext
        Tesela.alcance.launch(Dispatchers.IO) {
            val hace = System.currentTimeMillis() - prefs(c).getLong("momento", 0)
            if (hace in 0..60_000L || !tienePermiso(c) || !Actualizador.hayWidgetsDeActividad(c)) return@launch
            val antes = datos(c).copy(momento = 0)
            if (leer(c) && datos(c).copy(momento = 0) != antes) Actualizador.actualizarTodos(c) { it.usaActividad }
        }
    }

    // ------------------------------------------------------------------ Health Connect

    @RequiresApi(34)
    private suspend fun leerDe(c: Context, paquete: String?): DatosActividad {
        val hc = c.getSystemService(HealthConnectManager::class.java) ?: error("sin Health Connect")
        val zona = ZoneId.systemDefault()
        val rango = TimeInstantRangeFilter.Builder()
            .setStartTime(LocalDate.now(zona).atStartOfDay(zona).toInstant())
            .setEndTime(Instant.now())
            .build()

        fun <T : Any> peticion(tipo: AggregationType<T>): AggregateRecordsRequest<T> =
            AggregateRecordsRequest.Builder<T>(rango).addAggregationType(tipo).apply {
                if (paquete != null) addDataOriginsFilter(DataOrigin.Builder().setPackageName(paquete).build())
            }.build()

        suspend fun <T : Any> total(permiso: String, tipo: AggregationType<T>): T? =
            if (!tiene(c, permiso)) null
            else esperar<AggregateRecordsResponse<T>> { hc.aggregate(peticion(tipo), DIRECTO, it) }.get(tipo)

        val pasos = total(PERMISOS[0], StepsRecord.STEPS_COUNT_TOTAL) ?: 0L
        val metros = total(PERMISOS[1], DistanceRecord.DISTANCE_TOTAL)?.inMeters ?: 0.0
        val calorias = total(PERMISOS[2], TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inCalories ?: 0.0
        val ejercicio = total(PERMISOS[3], ExerciseSessionRecord.EXERCISE_DURATION_TOTAL) ?: 0L

        val porMinuto = if (pasos == 0L) emptyList() else esperar<List<AggregateRecordsGroupedByDurationResponse<Long>>> {
            hc.aggregateGroupByDuration(peticion(StepsRecord.STEPS_COUNT_TOTAL), Duration.ofMinutes(1), DIRECTO, it)
        }
        val andando = porMinuto.count { (it.get(StepsRecord.STEPS_COUNT_TOTAL) ?: 0L) >= PASOS_MINUTO_ACTIVO }

        return DatosActividad(
            kcal = (calorias / 1000).toInt(),
            minutos = maxOf(andando, (ejercicio / 60_000L).toInt()),
            pasos = pasos.toInt(),
            metros = metros.toInt(),
        )
    }

    private val DIRECTO = java.util.concurrent.Executor { it.run() }

    @RequiresApi(34)
    private suspend fun <R : Any> esperar(pedir: (OutcomeReceiver<R, HealthConnectException>) -> Unit): R =
        suspendCancellableCoroutine { k ->
            pedir(object : OutcomeReceiver<R, HealthConnectException> {
                override fun onResult(result: R) = k.resume(result)
                override fun onError(error: HealthConnectException) = k.resumeWithException(error)
            })
        }
}
