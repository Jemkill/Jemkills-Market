package com.atajosbotones.app.tesela.ui

import android.Manifest
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.tesela.datos.Agenda
import com.atajosbotones.app.tesela.datos.AlmacenTiempo
import com.atajosbotones.app.tesela.datos.CodigosTiempo
import com.atajosbotones.app.tesela.datos.Lugar
import com.atajosbotones.app.tesela.datos.ModoUbicacion
import com.atajosbotones.app.tesela.datos.OpenMeteo
import com.atajosbotones.app.tesela.datos.Ubicacion
import com.atajosbotones.app.tesela.trabajo.CalendarioWorker
import com.atajosbotones.app.tesela.trabajo.ServicioTiempo
import com.atajosbotones.app.tesela.trabajo.TiempoWorker
import com.atajosbotones.app.tesela.widgets.Actualizador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tarjeta de ubicación del tiempo: automática (aproximada) o ciudad elegida a mano. */
@Composable
fun SeccionUbicacion(modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val modo = remember(version) { AlmacenTiempo.modo(contexto) }
    val lugar = remember(version) { AlmacenTiempo.lugar(contexto) }
    val lectura = remember(version) { AlmacenTiempo.lectura(contexto) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    var busqueda by remember { mutableStateOf("") }
    var resultados by remember { mutableStateOf<List<Lugar>>(emptyList()) }

    fun usarMiUbicacion() {
        alcance.launch {
            ocupado = true
            mensaje = "Buscando tu ubicación…"
            AlmacenTiempo.guardarModo(contexto, ModoUbicacion.AUTOMATICA)
            val resultado = withContext(Dispatchers.IO) {
                if (!ServicioTiempo.actualizarUbicacion(contexto)) {
                    "No se pudo obtener la ubicación. Comprueba que esté activada en el móvil."
                } else {
                    ServicioTiempo.actualizar(contexto, buscarUbicacion = false).mensaje
                }
            }
            if (Actualizador.hayWidgetsDeTiempo(contexto)) TiempoWorker.programar(contexto)
            mensaje = resultado
            ocupado = false
            version++
        }
    }

    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) usarMiUbicacion()
        else mensaje = "Sin permiso de ubicación. Puedes buscar tu ciudad a mano."
    }

    fun buscar() {
        if (busqueda.isBlank()) return
        alcance.launch {
            ocupado = true
            mensaje = null
            resultados = runCatching { OpenMeteo.buscarLugares(busqueda) }.getOrElse {
                mensaje = "No se pudo buscar (¿hay conexión?)"
                emptyList()
            }
            if (resultados.isEmpty() && mensaje == null) mensaje = "No se encontró «$busqueda»"
            ocupado = false
        }
    }

    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Titulo("Ubicación del tiempo")

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Place, contentDescription = null)
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Text(lugar?.nombre ?: "Sin ubicación todavía", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when (modo) {
                            ModoUbicacion.AUTOMATICA -> "Automática (aproximada, se actualiza al abrir la app)"
                            ModoUbicacion.MANUAL -> "Ciudad fija elegida por ti"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (lectura != null) {
                        val hace = DateUtils.getRelativeTimeSpanString(lectura.momento).toString()
                        Text(
                            "${lectura.temperaturaTexto} · ${CodigosTiempo.descripcion(lectura.codigo)} · $hace",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (ocupado) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !ocupado,
                    onClick = {
                        if (Ubicacion.tienePermiso(contexto)) usarMiUbicacion()
                        else pedirPermiso.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                ) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  Mi ubicación")
                }
                OutlinedButton(
                    enabled = !ocupado && lugar != null,
                    onClick = {
                        alcance.launch {
                            ocupado = true
                            mensaje = withContext(Dispatchers.IO) {
                                ServicioTiempo.actualizar(contexto, buscarUbicacion = modo == ModoUbicacion.AUTOMATICA).mensaje
                            }
                            ocupado = false
                            version++
                        }
                    },
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("  Actualizar")
                }
            }

            HorizontalDivider()
            OutlinedTextField(
                value = busqueda,
                onValueChange = { busqueda = it },
                label = { Text("Buscar ciudad") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { buscar() }) { Icon(Icons.Filled.Search, contentDescription = "Buscar") }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { buscar() }),
                modifier = Modifier.fillMaxWidth(),
            )
            resultados.forEach { r ->
                Text(
                    r.nombre,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !ocupado) {
                            alcance.launch {
                                ocupado = true
                                resultados = emptyList()
                                busqueda = ""
                                mensaje = withContext(Dispatchers.IO) { ServicioTiempo.fijarLugar(contexto, r).mensaje }
                                if (Actualizador.hayWidgetsDeTiempo(contexto)) TiempoWorker.programar(contexto)
                                ocupado = false
                                version++
                            }
                        }
                        .padding(vertical = 10.dp),
                )
            }

            mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            Text(
                "Datos meteorológicos de Open-Meteo.com (CC BY 4.0). Solo se envían coordenadas aproximadas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Permiso para leer el calendario (widget de agenda). */
@Composable
fun SeccionPermisoCalendario(modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    var concedido by remember { mutableStateOf(Agenda.tienePermiso(contexto)) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        concedido = ok
        if (ok) {
            CalendarioWorker.programar(contexto)
            Actualizador.actualizarTodosEnSegundoPlano(contexto) { it.usaAgenda }
        }
    }
    Card(modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DateRange, contentDescription = null)
            Column(Modifier.padding(horizontal = 12.dp).weight(1f)) {
                Text("Leer el calendario", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (concedido) "Permitido: la agenda muestra tus próximos eventos (no salen del móvil)."
                    else "Necesario para que el widget de agenda muestre tus eventos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!concedido) {
                Button(onClick = { pedir.launch(Manifest.permission.READ_CALENDAR) }) { Text("Permitir") }
            }
        }
    }
}
