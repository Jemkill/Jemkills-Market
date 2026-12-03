package com.atajosbotones.app.servicio

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import com.atajosbotones.app.app
import com.atajosbotones.app.logica.EstadoDispositivo
import com.atajosbotones.app.logica.Evento
import com.atajosbotones.app.logica.MotorRutinas
import com.atajosbotones.app.logica.Programador
import com.atajosbotones.app.logica.Vigilante
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.launch

/** Ejecuta trabajo asíncrono desde un receptor sin que el sistema lo corte. */
private fun BroadcastReceiver.enSegundoPlano(contexto: Context, bloque: suspend () -> Unit) {
    val pendiente = goAsync()
    contexto.app.alcance.launch {
        try {
            bloque()
        } catch (_: Exception) {
        } finally {
            pendiente.finish()
        }
    }
}

/** Cargador y Bluetooth: Android los entrega aunque la app no esté abierta. */
class ReceptorEventos : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val evento: Evento = when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> Evento.Cargador(true)
            Intent.ACTION_POWER_DISCONNECTED -> Evento.Cargador(false)
            BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val dispositivo = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    ?: return
                val conectado = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED
                EstadoDispositivo.bluetooth(dispositivo.address, conectado)
                Evento.Bluetooth(dispositivo.address, conectado)
            }
            else -> return
        }
        enSegundoPlano(contexto) { MotorRutinas.alEvento(contexto, evento) }
    }
}

/** Disparador «Horario». */
class ReceptorHorario : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val id = Programador.idDe(intent)
        if (id < 0) return
        enSegundoPlano(contexto) {
            MotorRutinas.lanzarPorId(contexto, id)
            contexto.app.repo.obtenerRutina(id)?.let { Programador.programar(contexto, it) }
        }
    }
}

/** Disparador «Llegar / salir de un lugar». */
class ReceptorGeovalla : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val evento = GeofencingEvent.fromIntent(intent) ?: return
        if (evento.hasError()) return
        val ids = evento.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }
        if (ids.isEmpty()) return
        enSegundoPlano(contexto) { ids.forEach { MotorRutinas.lanzarPorId(contexto, it) } }
    }
}

/** Comprobación periódica de que el servicio de accesibilidad sigue funcionando. */
class ReceptorVigilante : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        when (intent.action) {
            ACCION_NO_AVISAR -> {
                // Botón «No avisar más» de la notificación: el usuario lo ha desactivado a propósito.
                Vigilante.marcarDeseado(contexto, false)
                com.atajosbotones.app.logica.Avisos.quitarServicioDetenido(contexto)
            }
            // Han quitado la notificación fija deslizándola: se vuelve a poner al momento.
            ACCION_NOTIFICACION_BORRADA -> ServicioAtajos.instancia?.refrescarPrimerPlano()
            else -> {
                // Alarma de cada 10 minutos: primero se programa la siguiente, por si algo falla después.
                Vigilante.programar(contexto)
                Vigilante.comprobar(contexto)
            }
        }
    }

    companion object {
        const val ACCION_NO_AVISAR = "com.atajosbotones.app.NO_AVISAR"
        const val ACCION_NOTIFICACION_BORRADA = "com.atajosbotones.app.NOTIFICACION_BORRADA"
    }
}

/** Tras reiniciar o actualizar, las alarmas y geovallas se pierden: se vuelven a crear. */
class ReceptorArranque : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        Vigilante.programar(contexto)
        enSegundoPlano(contexto) { MotorRutinas.sincronizar(contexto) }
    }
}
