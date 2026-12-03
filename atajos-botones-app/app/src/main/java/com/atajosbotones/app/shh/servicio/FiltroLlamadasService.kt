package com.atajosbotones.app.shh.servicio

import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.CallScreeningService.CallResponse
import com.atajosbotones.app.shh.datos.EventoSilenciado
import com.atajosbotones.app.shh.logica.Coincidencia
import com.atajosbotones.app.shh.logica.Origen
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Filtro de llamadas (rol ROLE_CALL_SCREENING). Las llamadas de contactos silenciados
 * no se rechazan: suenan en silencio, sin aviso de llamada perdida, y se apuntan en la bandeja.
 */
class FiltroLlamadasService : CallScreeningService() {
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onScreenCall(callDetails: Call.Details) {
        val permitir = CallResponse.Builder().build()
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(callDetails, permitir)
            return
        }
        val numero = callDetails.handle?.schemeSpecificPart
        val repo = applicationContext.repo
        ambito.launch {
            val contacto = try {
                withTimeoutOrNull(3_000) {
                    val estado = repo.estado.first()
                    if (!estado.activo || numero.isNullOrBlank()) {
                        null
                    } else {
                        Coincidencia.buscar(repo.db.contactos().listaDePerfil(estado.perfilId), emptyList(), listOfNotNull(numero))
                    }
                }
            } catch (_: Exception) {
                null
            }
            if (contacto == null) {
                respondToCall(callDetails, permitir)
                return@launch
            }
            val silenciar = CallResponse.Builder()
                .setDisallowCall(false)
                .setRejectCall(false)
                .setSilenceCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()
            respondToCall(callDetails, silenciar)
            repo.registrarEvento(
                EventoSilenciado(
                    origen = Origen.LLAMADA.name,
                    paquete = "",
                    remitente = numero ?: contacto.nombre,
                    contacto = contacto.nombre,
                    numero = numero,
                    texto = "Llamada entrante silenciada",
                    hora = System.currentTimeMillis(),
                ),
            )
        }
    }
}
