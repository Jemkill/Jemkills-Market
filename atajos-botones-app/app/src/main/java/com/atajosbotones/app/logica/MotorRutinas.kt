package com.atajosbotones.app.logica

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.DisparadorRutina
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.servicio.ReceptorGeovalla
import com.atajosbotones.app.servicio.ReceptorHorario
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import java.time.ZonedDateTime

/** Algo que ha pasado en el móvil y puede disparar rutinas. */
sealed interface Evento {
    data class Wifi(val ssid: String?, val conectado: Boolean) : Evento
    data class Bluetooth(val direccion: String, val conectado: Boolean) : Evento
    data class Cargador(val conectado: Boolean) : Evento
    data class Bateria(val anterior: Int, val nivel: Int) : Evento
    data class App(val paquete: String, val abierta: Boolean, val bateria: Int = -1) : Evento
    data class Auriculares(val conectados: Boolean) : Evento
    data class Notificacion(val paquete: String, val texto: String) : Evento
}

object MotorRutinas {
    /** Busca las rutinas activas que encajan con el evento y las lanza. */
    suspend fun alEvento(contexto: Context, evento: Evento, rutinas: List<Rutina>? = null) {
        val lista = rutinas ?: contexto.app.repo.todasLasRutinas()
        lista.filter { it.activa && coincide(it.disparador, evento) }.forEach { lanzar(contexto, it) }
    }

    fun coincide(d: DisparadorRutina?, e: Evento): Boolean = when (d) {
        is DisparadorRutina.Wifi ->
            e is Evento.Wifi && e.conectado == d.conectar && (d.ssid == null || d.ssid.equals(e.ssid, ignoreCase = true))
        is DisparadorRutina.Bluetooth ->
            e is Evento.Bluetooth && e.conectado == d.conectar &&
                (d.direccion == null || d.direccion.equals(e.direccion, ignoreCase = true))
        is DisparadorRutina.Cargador -> e is Evento.Cargador && e.conectado == d.conectar
        is DisparadorRutina.BateriaBaja -> e is Evento.Bateria && e.anterior >= d.nivel && e.nivel < d.nivel
        is DisparadorRutina.App -> e is Evento.App && e.paquete == d.paquete && e.abierta == d.abrir &&
            (d.bateriaMax <= 0 || e.bateria in 0 until d.bateriaMax)
        is DisparadorRutina.Auriculares -> e is Evento.Auriculares && e.conectados == d.conectar
        is DisparadorRutina.Notificacion -> e is Evento.Notificacion && e.paquete == d.paquete &&
            (d.contiene.isBlank() || e.texto.contains(d.contiene.trim(), ignoreCase = true))
        is DisparadorRutina.Zona, is DisparadorRutina.Horario, null -> false
    }

    fun lanzar(contexto: Context, r: Rutina) {
        if (r.pasos.isEmpty()) return
        if (r.preguntar) {
            Avisos.preguntarRutina(contexto, r)
        } else {
            contexto.app.ejecutor.ejecutarRutina(r)
            if (r.notificar) Avisos.rutinaEjecutada(contexto, r)
        }
    }

    suspend fun lanzarPorId(contexto: Context, id: Long) {
        val r = contexto.app.repo.obtenerRutina(id) ?: return
        if (r.activa) lanzar(contexto, r)
    }

    /** Vuelve a programar alarmas y geovallas según las rutinas guardadas. */
    suspend fun sincronizar(contexto: Context) {
        val todas = contexto.app.repo.todasLasRutinas()
        todas.forEach { Programador.programar(contexto, it) }
        Geovallas.sincronizar(contexto, todas)
    }
}

/** Disparador «Horario»: alarmas del sistema. */
object Programador {
    private const val EXTRA_ID = "rutina_id"

    fun idDe(intent: Intent) = intent.getLongExtra(EXTRA_ID, -1L)

    fun proxima(d: DisparadorRutina.Horario, ahora: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime? {
        if (d.dias.isEmpty()) return null
        for (i in 0..7) {
            val dia = ahora.toLocalDate().plusDays(i.toLong())
            if (dia.dayOfWeek.value !in d.dias) continue
            val momento = dia.atTime(d.minuto / 60, d.minuto % 60).atZone(ahora.zone)
            if (momento.isAfter(ahora)) return momento
        }
        return null
    }

    private fun pendiente(contexto: Context, id: Long, flags: Int): PendingIntent? = PendingIntent.getBroadcast(
        contexto,
        (id % Int.MAX_VALUE).toInt(),
        Intent(contexto, ReceptorHorario::class.java).putExtra(EXTRA_ID, id),
        flags or PendingIntent.FLAG_IMMUTABLE,
    )

    fun programar(contexto: Context, r: Rutina) {
        val d = r.disparador as? DisparadorRutina.Horario
        val cuando = d?.let { proxima(it) }
        if (!r.activa || cuando == null) {
            cancelar(contexto, r.id)
            return
        }
        val alarmas = contexto.getSystemService(AlarmManager::class.java)
        val p = pendiente(contexto, r.id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val ms = cuando.toInstant().toEpochMilli()
        try {
            if (Permisos.alarmasExactas(contexto)) {
                alarmas.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
            } else {
                alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
            }
        } catch (_: SecurityException) {
            alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
        }
    }

    fun cancelar(contexto: Context, id: Long) {
        val p = pendiente(contexto, id, PendingIntent.FLAG_NO_CREATE) ?: return
        contexto.getSystemService(AlarmManager::class.java).cancel(p)
        p.cancel()
    }
}

/** Disparador «Llegar / salir de un lugar»: geovallas de Google Play Services (las vigila el sistema). */
object Geovallas {
    private fun pendiente(contexto: Context): PendingIntent = PendingIntent.getBroadcast(
        contexto,
        0,
        Intent(contexto, ReceptorGeovalla::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
    )

    @SuppressLint("MissingPermission")
    fun sincronizar(contexto: Context, rutinas: List<Rutina>) {
        try {
            val cliente = LocationServices.getGeofencingClient(contexto)
            val pendiente = pendiente(contexto)
            val vallas = rutinas.mapNotNull { r ->
                val z = r.disparador as? DisparadorRutina.Zona ?: return@mapNotNull null
                if (!r.activa || !z.tieneUbicacion) return@mapNotNull null
                Geofence.Builder()
                    .setRequestId(r.id.toString())
                    .setCircularRegion(z.latitud, z.longitud, z.radio.toFloat())
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(if (z.entrar) Geofence.GEOFENCE_TRANSITION_ENTER else Geofence.GEOFENCE_TRANSITION_EXIT)
                    .build()
            }
            cliente.removeGeofences(pendiente).addOnCompleteListener {
                if (vallas.isEmpty() || !Permisos.ubicacionSiempre(contexto)) return@addOnCompleteListener
                try {
                    val peticion = GeofencingRequest.Builder()
                        .setInitialTrigger(0)
                        .addGeofences(vallas)
                        .build()
                    cliente.addGeofences(peticion, pendiente)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
            // Sin Google Play Services o sin permiso: las rutinas de lugar no se activan.
        }
    }
}
