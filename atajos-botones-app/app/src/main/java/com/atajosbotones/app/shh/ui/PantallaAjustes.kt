package com.atajosbotones.app.shh.ui

import android.widget.Toast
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.BuildConfig
import com.atajosbotones.app.shh.logica.CentroControl
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.launch

@Composable
fun PantallaAjustes(alConfiguracion: () -> Unit, alHorarios: () -> Unit) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var verCentro by remember { mutableStateOf(false) }
    var verHyperOS by remember { mutableStateOf(false) }
    var confirmarVaciar by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Cabecera("Ajustes de Shh")
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                TarjetaPaso("Permisos", "Revisa paso a paso los permisos que necesita la app.", null) {
                    Button(onClick = alConfiguracion) { Text("Revisar permisos") }
                }
            }
            item {
                TarjetaPaso(
                    "Horarios",
                    "Activa un perfil automáticamente a ciertas horas (por ejemplo, de 23:00 a 7:00 entre semana).",
                    null,
                ) {
                    Button(onClick = alHorarios) { Text("Programar") }
                }
            }
            item {
                TarjetaPaso(
                    "Apps sin notificaciones",
                    "Corta todas las notificaciones de una app a ciertas horas y se las devuelve después (con Shizuku).",
                    null,
                ) {
                    Button(onClick = {
                        contexto.startActivity(android.content.Intent(contexto, BloqueoAppsActivity::class.java))
                    }) { Text("Elegir apps") }
                }
            }
            item {
                TarjetaPaso(
                    "Centro de control",
                    "Añade el icono de Shh (la cara mandando callar) para activar o desactivar el modo desde la cortina de ajustes rápidos.",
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
                TarjetaPaso(
                    "Xiaomi / HyperOS",
                    "Ajustes restringidos, inicio automático y batería sin restricciones.",
                    null,
                ) {
                    TextButton(onClick = { verHyperOS = true }) { Text("Instrucciones") }
                }
            }
            item {
                TarjetaPaso("Bandeja", "Borra todos los mensajes y llamadas guardados.", null) {
                    OutlinedButton(onClick = { confirmarVaciar = true }) { Text("Vaciar bandeja") }
                }
            }
            item {
                Text(
                    "Privacidad: los contactos, la bandeja y los ajustes se guardan solo en este teléfono " +
                        "(Room y DataStore). Shh no usa internet.\n\nVersión ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (verCentro) DialogoInfo("Añadir a mano en HyperOS", CentroControl.INSTRUCCIONES_HYPEROS) { verCentro = false }
    if (verHyperOS) DialogoInfo("Xiaomi / HyperOS", INSTRUCCIONES_HYPEROS) { verHyperOS = false }
    if (confirmarVaciar) {
        DialogoConfirmar(
            titulo = "Vaciar bandeja",
            texto = "Se borrarán todos los mensajes y llamadas guardados.",
            confirmar = "Vaciar",
            alCerrar = { confirmarVaciar = false },
            alConfirmar = {
                confirmarVaciar = false
                ambito.launch { contexto.repo.vaciarBandeja() }
            },
        )
    }
}
