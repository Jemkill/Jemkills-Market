package com.catapult.seeker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import com.catapult.seeker.buscar.Revisor
import com.catapult.seeker.buscar.Texto
import com.catapult.seeker.datos.Almacen
import com.catapult.seeker.datos.Deseo
import com.catapult.seeker.datos.Tipo
import com.catapult.seeker.trabajo.Programador

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaLista(abrir: (String) -> Unit, nuevo: (Tipo) -> Unit, ajustes: () -> Unit) {
    val contexto = LocalContext.current
    val deseos by Almacen.deseos.collectAsState()
    val trabajos by remember { Programador.trabajando(contexto) }.collectAsState(initial = emptyList())
    val revisando = trabajos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Seeker", fontWeight = FontWeight.Bold) },
                actions = {
                    if (revisando) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
                    } else if (deseos.isNotEmpty()) {
                        IconButton(onClick = { Programador.revisarAhora(contexto) }) { Icon(Icons.Filled.Refresh, "Revisar todo ahora") }
                    }
                    IconButton(onClick = ajustes) { Icon(Icons.Filled.Settings, "Ajustes") }
                },
            )
        },
        floatingActionButton = {
            Box {
                ExtendedFloatingActionButton(
                    onClick = { menu = true },
                    icon = { Icon(Icons.Filled.Add, null) },
                    text = { Text("Añadir") },
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Producto") },
                        leadingIcon = { Icon(Icons.Filled.ShoppingBag, null) },
                        onClick = { menu = false; nuevo(Tipo.PRODUCTO) },
                    )
                    DropdownMenuItem(
                        text = { Text("Vuelo") },
                        leadingIcon = { Icon(Icons.Filled.Flight, null) },
                        onClick = { menu = false; nuevo(Tipo.VUELO) },
                    )
                }
            }
        },
    ) { margen ->
        if (deseos.isEmpty()) {
            Vacio(Modifier.padding(margen))
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = margen.calculateTopPadding() + 4.dp, bottom = margen.calculateBottomPadding() + 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(deseos, key = { it.id }) { d -> Tarjeta(d) { abrir(d.id) } }
            }
        }
    }
}

@Composable
private fun Vacio(modifier: Modifier) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🔎", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(12.dp))
        Text("Tu lista de deseos está vacía", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Añade un producto (o compártelo desde Amazon, el navegador…) o un vuelo. Seeker buscará su precio " +
                "en tiendas fiables cada pocas horas y te avisará cuando baje.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Tarjeta(d: Deseo, alPulsar: () -> Unit) {
    val mejor = d.mejor
    val anterior = d.historial.dropLast(1).lastOrNull()?.precio
    val momento = Revisor.momento(d)
    Card(
        Modifier.fillMaxWidth().clickable(onClick = alPulsar),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (d.tipo == Tipo.VUELO) Icons.Filled.Flight else Icons.Filled.ShoppingBag, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d.nombre, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!d.activo) { Hueco(6); Icon(Icons.Filled.PauseCircle, "En pausa", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                val sub = when {
                    mejor != null -> "${mejor.tienda} · ${haceCuanto(d.ultimaRevision)}"
                    d.ultimaRevision == 0L -> "Buscando el primer precio…"
                    else -> d.ultimoError?.lineSequence()?.firstOrNull() ?: "Sin precio"
                }
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (momento != null || d.objetivo != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        momento?.let { EtiquetaMomento(it); Hueco(6) }
                        d.objetivo?.let { Text("Objetivo ${Texto.euros(it)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary) }
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    mejor?.let { Texto.euros(it.precio) } ?: "—",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (mejor != null && d.objetivo != null && mejor.precio <= d.objetivo) Baja else MaterialTheme.colorScheme.onSurface,
                )
                if (mejor != null && anterior != null && kotlin.math.abs(anterior - mejor.precio) >= 0.01) {
                    val baja = mejor.precio < anterior
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (baja) Icons.AutoMirrored.Filled.TrendingDown else Icons.AutoMirrored.Filled.TrendingUp, null,
                            Modifier.size(16.dp), tint = if (baja) Baja else Sube,
                        )
                        Hueco(3)
                        Text(Texto.euros(kotlin.math.abs(anterior - mejor.precio)), style = MaterialTheme.typography.labelMedium, color = if (baja) Baja else Sube)
                    }
                }
                if (d.historial.size >= 2) {
                    Spacer(Modifier.height(4.dp))
                    Grafica(d.historial.takeLast(60), Modifier.width(72.dp).height(22.dp))
                }
            }
        }
    }
}
