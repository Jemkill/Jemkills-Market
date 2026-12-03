package com.atajosbotones.app.shh.ui

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.atajosbotones.app.shh.logica.CentroControl
import com.atajosbotones.app.shh.logica.Permisos
import com.atajosbotones.app.shh.logica.Programador
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.launch

/** Configuración guiada paso a paso de todos los permisos. */
@Composable
fun PantallaConfiguracion(inicial: Boolean, alVolver: (() -> Unit)?, alTerminar: () -> Unit) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }

    val contactos = remember(revision) { Permisos.contactos(contexto) }
    val notificaciones = remember(revision) { Permisos.notificaciones(contexto) }
    val acceso = remember(revision) { Permisos.accesoNotificaciones(contexto) }
    val rolDisponible = remember { Permisos.rolLlamadasDisponible(contexto) }
    val rol = remember(revision) { Permisos.rolLlamadas(contexto) }
    val alarmas = remember(revision) { Permisos.alarmasExactas(contexto) }

    val pedirContactos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { revision++ }
    val pedirNotificaciones = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        revision++
        if (!concedido) Permisos.abrir(contexto, Permisos.intentsNotificacionesApp(contexto))
    }
    val pedirRol = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { revision++ }

    var verHyperOS by remember { mutableStateOf(false) }
    var verCentro by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Cabecera(if (inicial) "Configuración inicial" else "Permisos", alVolver = alVolver)
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Shh necesita algunos permisos para silenciar a contactos concretos. " +
                        "Todo se guarda solo en este teléfono: Shh no usa internet.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            item {
                TarjetaPaso(
                    "1. Contactos",
                    "Para elegir de tu agenda a quién silenciar y reconocer su nombre y número.",
                    contactos,
                ) {
                    if (!contactos) Button(onClick = { pedirContactos.launch(Manifest.permission.READ_CONTACTS) }) { Text("Permitir") }
                }
            }
            item {
                TarjetaPaso(
                    "2. Mostrar notificaciones",
                    "Para el aviso fijo «Shh activo» y el resumen al desactivarlo.",
                    notificaciones,
                ) {
                    if (!notificaciones) {
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                Permisos.abrir(contexto, Permisos.intentsNotificacionesApp(contexto))
                            }
                        }) { Text("Permitir") }
                    }
                }
            }
            item {
                TarjetaPaso(
                    "3. Acceso a notificaciones",
                    "Imprescindible: permite ocultar al instante los mensajes de WhatsApp, Telegram y SMS de los contactos " +
                        "silenciados. Busca «Catapult» en la lista y actívalo. Si el interruptor aparece bloqueado, " +
                        "mira antes las instrucciones de «Ajustes restringidos».",
                    acceso,
                ) {
                    TextButton(onClick = { verHyperOS = true }) { Text("Ajustes restringidos") }
                    if (!acceso) Button(onClick = { Permisos.abrir(contexto, Permisos.intentsAccesoNotificaciones(contexto)) }) { Text("Abrir") }
                }
            }
            item {
                TarjetaPaso(
                    "4. Filtrado de llamadas",
                    if (rolDisponible) {
                        "Para que las llamadas de los contactos silenciados suenen en silencio (no se rechazan). " +
                            "Elige «Catapult» como app de identificación de llamadas y spam."
                    } else {
                        "Este teléfono no permite apps de filtrado de llamadas; solo se silenciarán los mensajes."
                    },
                    if (rolDisponible) rol else null,
                ) {
                    if (rolDisponible && !rol) {
                        Button(onClick = {
                            val intent = Permisos.intentRolLlamadas(contexto)
                            if (intent != null) {
                                try {
                                    pedirRol.launch(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(contexto, "No se pudo abrir la petición del sistema", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) { Text("Permitir") }
                    }
                }
            }
            if (Permisos.necesitaAlarmasExactas) {
                item {
                    TarjetaPaso(
                        "5. Alarmas exactas (opcional)",
                        "Solo si usas horarios: hace que el modo se active y desactive a la hora exacta. Sin este permiso " +
                            "el cambio puede retrasarse unos minutos.",
                        alarmas,
                    ) {
                        if (!alarmas) OutlinedButton(onClick = { Permisos.abrir(contexto, Permisos.intentsAlarmas(contexto)) }) { Text("Permitir") }
                    }
                }
            }
            item {
                TarjetaPaso(
                    "Xiaomi / HyperOS",
                    (if (Permisos.esXiaomi) "Tu teléfono es Xiaomi: estos pasos son necesarios. " else "Solo en Xiaomi, Redmi y POCO. ") +
                        "Permite ajustes restringidos, activa el inicio automático y pon la batería en «Sin restricciones» " +
                        "para que el sistema no cierre el filtro.",
                    null,
                ) {
                    TextButton(onClick = { verHyperOS = true }) { Text("Instrucciones") }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { Permisos.abrir(contexto, Permisos.intentsInicioAutomatico(contexto)) }, Modifier.fillMaxWidth()) {
                        Text("Abrir inicio automático")
                    }
                    OutlinedButton(onClick = { Permisos.abrir(contexto, Permisos.intentsBateria(contexto)) }, Modifier.fillMaxWidth()) {
                        Text("Abrir ajustes de batería")
                    }
                    OutlinedButton(onClick = { Permisos.abrir(contexto, listOf(Permisos.intentInfoApp(contexto))) }, Modifier.fillMaxWidth()) {
                        Text("Abrir información de la app")
                    }
                }
            }
            item {
                TarjetaPaso(
                    "Centro de control",
                    "Añade el icono de Shh (la cara mandando callar) al Centro de control para activar o desactivar el modo con un toque.",
                    null,
                ) {
                    TextButton(onClick = { verCentro = true }) { Text("A mano") }
                    Button(onClick = {
                        CentroControl.solicitar(contexto) { r ->
                            val msg = mensajeCentroControl(r)
                            if (msg != null) Toast.makeText(contexto, msg, Toast.LENGTH_SHORT).show()
                            if (r == CentroControl.Resultado.NO_DISPONIBLE || r == CentroControl.Resultado.RECHAZADO) verCentro = true
                        }
                    }) { Text("Añadir al Centro de control") }
                }
            }
            item {
                Button(
                    onClick = {
                        ambito.launch {
                            contexto.repo.prefs.marcarConfiguracionHecha()
                            Programador.reprogramar(contexto)
                            alTerminar()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (inicial) "Empezar a usar Shh" else "Listo") }
            }
        }
    }

    if (verHyperOS) DialogoInfo("Xiaomi / HyperOS", INSTRUCCIONES_HYPEROS) { verHyperOS = false }
    if (verCentro) DialogoInfo("Añadir a mano en HyperOS", CentroControl.INSTRUCCIONES_HYPEROS) { verCentro = false }
}
