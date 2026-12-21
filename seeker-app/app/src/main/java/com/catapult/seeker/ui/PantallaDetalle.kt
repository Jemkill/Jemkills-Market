package com.catapult.seeker.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import com.catapult.seeker.buscar.Revisor
import com.catapult.seeker.buscar.Texto
import com.catapult.seeker.buscar.Vuelos
import com.catapult.seeker.datos.Almacen
import com.catapult.seeker.datos.Deseo
import com.catapult.seeker.datos.Oferta
import com.catapult.seeker.datos.Tipo
import com.catapult.seeker.trabajo.Programador
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaDetalle(id: String, atras: () -> Unit, editar: (Deseo) -> Unit) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    val deseos by Almacen.deseos.collectAsState()
    val d = deseos.firstOrNull { it.id == id }
    val trabajos by remember(id) { Programador.trabajandoUno(contexto, id) }.collectAsState(initial = emptyList())
    val revisando = trabajos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
    var borrar by remember { mutableStateOf(false) }

    // Recién borrado: se vuelve a la lista.
    if (d == null) { LaunchedEffect(Unit) { atras() }; return }

    fun abrir(url: String) {
        runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(d.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = atras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
                actions = {
                    IconButton(onClick = { alcance.launch { Almacen.actualizar(id) { it.copy(activo = !it.activo) } } }) {
                        if (d.activo) Icon(Icons.Filled.Pause, "Pausar") else Icon(Icons.Filled.PlayArrow, "Reanudar")
                    }
                    IconButton(onClick = { editar(d) }) { Icon(Icons.Filled.Edit, "Editar") }
                    IconButton(onClick = { borrar = true }) { Icon(Icons.Filled.Delete, "Borrar") }
                },
            )
        },
    ) { margen ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = margen.calculateTopPadding(), bottom = margen.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Cabecera(d, revisando) { Programador.revisarUno(contexto, id) } }

            if (d.tipo == Tipo.VUELO && d.vuelo != null) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { abrir(Vuelos.googleFlights(d.vuelo)) }) { Text("Google Flights") }
                    OutlinedButton(onClick = { abrir(Vuelos.skyscanner(d.vuelo)) }) { Text("Skyscanner") }
                }
            }

            if (d.historial.size >= 2) item { TarjetaHistorial(d) }

            if (d.ofertas.isNotEmpty()) {
                item { Text(if (d.tipo == Tipo.VUELO) "Vuelos encontrados" else "Dónde está", style = MaterialTheme.typography.titleMedium) }
                items(d.ofertas) { o -> FilaOferta(o, o == d.mejor) { if (o.url.startsWith("http")) abrir(o.url) } }
            }

            d.ultimoError?.let { e ->
                item {
                    Text(
                        "Avisos de la última revisión:\n$e",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (borrar) AlertDialog(
        onDismissRequest = { borrar = false },
        title = { Text("¿Borrar «${d.nombre}»?") },
        text = { Text("Se pierde también su historial de precios.") },
        confirmButton = { TextButton(onClick = { borrar = false; alcance.launch { Almacen.borrar(id) } }) { Text("Borrar") } },
        dismissButton = { TextButton(onClick = { borrar = false }) { Text("Cancelar") } },
    )
}

@Composable
private fun Cabecera(d: Deseo, revisando: Boolean, revisar: () -> Unit) {
    val mejor = d.mejor
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                if (d.tipo == Tipo.VUELO) "Vuelo más barato"
                else "Mejor precio ahora · ${d.categoriaEfectiva.emoji} ${d.categoriaEfectiva.nombre}",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                mejor?.let { Texto.euros(it.precio) } ?: "—",
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                color = if (mejor != null && d.objetivo != null && mejor.precio <= d.objetivo) Baja else MaterialTheme.colorScheme.onSurface,
            )
            if (mejor != null) Text(
                buildString { append(mejor.tienda); if (mejor.detalle.isNotBlank()) append(" · ").append(mejor.detalle) },
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Revisor.momento(d)?.let { EtiquetaMomento(it); Hueco(8) }
                d.objetivo?.let { Text("Objetivo ${Texto.euros(it)}", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelLarge) }
            }
            d.minimoHistorico?.let { min ->
                Spacer(Modifier.height(6.dp))
                Text(
                    "Mínimo visto: ${Texto.euros(min)} · máximo: ${Texto.euros(d.historial.maxOf { it.precio })}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (d.ultimaRevision > 0) "Revisado ${haceCuanto(d.ultimaRevision)}" else "Sin revisar todavía") +
                        if (!d.activo) " · en pausa" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = revisar, enabled = !revisando) {
                    if (revisando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
                    Hueco(6)
                    Text(if (revisando) "Buscando…" else "Buscar ahora")
                }
            }
        }
    }
}

@Composable
private fun TarjetaHistorial(d: Deseo) {
    val formato = remember { SimpleDateFormat("d MMM", Locale("es", "ES")) }
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text("Historial", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Grafica(d.historial, Modifier.fillMaxWidth().height(160.dp), detalle = true, objetivo = d.objetivo)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(formato.format(Date(d.historial.first().fecha)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(formato.format(Date(d.historial.last().fecha)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FilaOferta(o: Oferta, mejor: Boolean, alPulsar: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = alPulsar),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (mejor) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(o.tienda, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val linea = o.detalle.ifBlank { o.titulo }
                if (linea.isNotBlank()) Text(linea, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (o.fuente.isNotBlank()) Text("vía ${o.fuente}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Hueco(10)
            Text(Texto.euros(o.precio), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (o.url.startsWith("http")) { Hueco(6); Icon(Icons.AutoMirrored.Filled.OpenInNew, "Abrir", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
