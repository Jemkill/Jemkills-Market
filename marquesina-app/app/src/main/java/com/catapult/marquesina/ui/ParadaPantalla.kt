package com.catapult.marquesina.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TripOrigin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.Repositorio

@Composable
fun ParadaPantalla(
    numero: Int,
    nav: Navegador,
    ajustes: Ajustes,
    oscuro: Boolean,
    viaje: EstadoViaje,
    irAViaje: () -> Unit,
) {
    val context = LocalContext.current
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val parada = red?.paradas?.get(numero)
    val tiempos = rememberTiempos(listOf(numero), ajustes.refrescoApp)
    val t = ahora()
    val estimaciones = tiempos.datos[numero]
    val lineasConDatos = estimaciones.orEmpty().map { it.linea }.toSet()
    val sinDatos = red?.lineasPorParada?.get(numero).orEmpty().filter { it !in lineasConDatos }

    Pantalla(
        parada?.nombre ?: "Parada $numero",
        nav = nav,
        subtitulo = listOfNotNull("Parada $numero", parada?.sentido?.takeIf { it.isNotBlank() }?.let { "hacia $it" }).joinToString(" · "),
        acciones = {
            IconButton(onClick = { tiempos.refrescar() }) { Icon(Icons.Rounded.Refresh, "Actualizar") }
            BotonFavorito(numero)
        },
    ) { m ->
        LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (parada != null) item {
                Mapa(
                    Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(24.dp)),
                    marcadores = listOf(MarcadorMapa("$numero", parada.lat, parada.lon, parada.nombre, MaterialTheme.colorScheme.primary, 20)),
                    oscuro = oscuro,
                    centro = parada.lat to parada.lon,
                    zoom = 17.0,
                    claveEncuadre = numero,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { viaje.fijarDestino(parada); irAViaje() },
                        label = { Text("Ir hasta aquí") },
                        leadingIcon = { Icon(Icons.Rounded.Flag, null) },
                    )
                    AssistChip(
                        onClick = { viaje.fijarOrigen(parada); irAViaje() },
                        label = { Text("Salir desde aquí") },
                        leadingIcon = { Icon(Icons.Rounded.TripOrigin, null) },
                    )
                    if (parada != null) AssistChip(
                        onClick = {
                            val uri = Uri.parse("geo:0,0?q=${parada.lat},${parada.lon}(${Uri.encode(parada.nombre)})")
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        },
                        label = { Text("Cómo llegar") },
                        leadingIcon = { Icon(Icons.Rounded.DirectionsWalk, null) },
                    )
                }
            }
            tiempos.error?.let { e -> item { AvisoError(e) } }
            item {
                Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(start = 18.dp, top = 10.dp, bottom = 10.dp)) {
                        Text("Próximos autobuses", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 6.dp))
                        when {
                            estimaciones == null -> Text("Cargando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            estimaciones.isEmpty() -> Text("No hay autobuses previstos ahora mismo",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> estimaciones.forEach { FilaEstimacion(it, t, ajustes) }
                        }
                    }
                }
            }
            if (sinDatos.isNotEmpty()) item {
                Text("Otras líneas que paran aquí (sin estimación ahora)", style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp))
            }
            items(sinDatos) { l ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InsigniaLinea(l)
                    Spacer(Modifier.width(12.dp))
                    Text(capitalizar(red?.nombreLinea(l).orEmpty()), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { nav.abrir(Ruta.Linea(l)) }) { Icon(Icons.Rounded.Directions, "Ver línea") }
                }
            }
        }
    }
}
