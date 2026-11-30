package com.atajosbotones.app.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.app
import com.atajosbotones.app.logica.MotorRutinas
import com.atajosbotones.app.logica.Permisos
import com.atajosbotones.app.logica.Requisito
import kotlinx.coroutines.launch

/**
 * Lista los permisos que faltan para una rutina o un atajo, con un botón para concederlos.
 * Con [mostrarConcedidos] enseña también los que ya están (pestaña Permisos).
 */
@Composable
fun TarjetaRequisitos(requisitos: List<Requisito>, titulo: String? = null, mostrarConcedidos: Boolean = false) {
    val contexto = LocalContext.current
    val vuelta = rememberAlVolver()
    var refresco by remember { mutableIntStateOf(0) }
    val estados = remember(vuelta, refresco, requisitos) { requisitos.associateWith { Permisos.concedido(contexto, it) } }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresco++
        contexto.app.alcance.launch { MotorRutinas.sincronizar(contexto.applicationContext) }
    }
    val pendientes = requisitos.filter { estados[it] != true }
    if (requisitos.isEmpty() || (!mostrarConcedidos && pendientes.isEmpty())) return

    Tarjeta(
        titulo ?: if (pendientes.isEmpty()) "Permisos concedidos" else "Faltan permisos",
        destacada = !mostrarConcedidos && pendientes.isNotEmpty(),
    ) {
        (if (mostrarConcedidos) requisitos else pendientes).forEach { r ->
            val ok = estados[r] == true
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = if (ok) "Concedido" else "Pendiente",
                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.titulo)
                    TextoSecundario(r.detalle)
                    if (!ok) {
                        OutlinedButton(onClick = { solicitar(contexto, r, pedir) }) { Text("Conceder") }
                    }
                }
            }
        }
        if (pendientes.isNotEmpty()) {
            TextButton(onClick = { Permisos.abrir(contexto, listOf(Permisos.intentInfoApp(contexto))) }) {
                Text("¿No aparece la opción? Abrir los ajustes de la app")
            }
        }
    }
}

private fun solicitar(
    contexto: Context,
    r: Requisito,
    pedir: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>,
) {
    when (r) {
        Requisito.ACCESIBILIDAD -> Permisos.abrir(contexto, Permisos.intentsAccesibilidad(contexto))
        Requisito.UBICACION ->
            pedir.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        Requisito.UBICACION_SIEMPRE ->
            if (!Permisos.ubicacion(contexto)) {
                pedir.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            } else {
                // Android 11+ lleva a Ajustes: elige «Permitir todo el tiempo».
                pedir.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
            }
        Requisito.BLUETOOTH ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                pedir.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
            }
        Requisito.NOTIFICACIONES ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pedir.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            } else {
                Permisos.abrir(contexto, Permisos.intentsNotificacionesApp(contexto))
            }
        Requisito.ALARMAS -> Permisos.abrir(contexto, Permisos.intentsAlarmas(contexto))
        Requisito.AJUSTES_SISTEMA -> Permisos.abrir(contexto, Permisos.intentsAjustesSistema(contexto))
        Requisito.NO_MOLESTAR -> Permisos.abrir(contexto, Permisos.intentsNoMolestar())
    }
}
