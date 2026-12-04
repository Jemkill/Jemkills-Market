package com.catapult.marquesina.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Repositorio

@Composable
fun LineasPantalla(nav: Navegador, modifier: Modifier) {
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val error by Repositorio.error.collectAsStateWithLifecycle()
    Pantalla(
        "Líneas", modifier,
        acciones = { IconButton(onClick = { nav.abrir(Ruta.Buscar) }) { Icon(Icons.Rounded.Search, "Buscar") } },
    ) { m ->
        val datos = red
        if (datos == null) {
            error?.let { AvisoError(it, Modifier.padding(16.dp)) } ?: Cargando(m)
            return@Pantalla
        }
        LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(datos.lineas, key = { it.etiqueta }) { l ->
                val recorridos = datos.recorridosDe(l.etiqueta)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { nav.abrir(Ruta.Linea(l.etiqueta)) },
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        InsigniaLinea(l.etiqueta, grande = true)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(capitalizar(l.nombre), style = MaterialTheme.typography.titleMedium, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            val destinos = recorridos.map { capitalizar(it.destino) }.distinct().take(2)
                            if (destinos.isNotEmpty()) {
                                Text(destinos.joinToString("  ⇄  "), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LineaPantalla(etiqueta: String, nav: Navegador, oscuro: Boolean) {
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val datos = red
    val recorridos = datos?.recorridosDe(etiqueta).orEmpty()
    var elegido by rememberSaveable(etiqueta) { mutableIntStateOf(0) }
    val r = recorridos.getOrNull(elegido)
    val color = colorLinea(etiqueta)

    Pantalla(
        "Línea $etiqueta", nav = nav, grande = false,
        subtitulo = capitalizar(datos?.nombreLinea(etiqueta).orEmpty()),
    ) { m ->
        if (datos == null) { Cargando(m); return@Pantalla }
        if (r == null) {
            Vacio(Icons.Rounded.Search, "Sin recorrido", "No hay datos del recorrido de esta línea.", m)
            return@Pantalla
        }
        LazyColumn(m, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (recorridos.size > 1) item {
                PrimaryScrollableTabRow(selectedTabIndex = elegido, edgePadding = 16.dp) {
                    recorridos.forEachIndexed { i, rr ->
                        Tab(
                            selected = i == elegido,
                            onClick = { elegido = i },
                            text = { Text("→ ${capitalizar(rr.destino)} (${rr.paradas.size})", maxLines = 1) },
                        )
                    }
                }
            }
            item {
                Mapa(
                    Modifier.fillMaxWidth().padding(16.dp).height(260.dp).clip(RoundedCornerShape(24.dp)),
                    marcadores = r.paradas.map { MarcadorMapa("${it.numero}", it.lat, it.lon, it.nombre, color, 11) },
                    trazos = listOf(TrazoMapa(r.paradas.map { it.lat to it.lon }, color.copy(alpha = 0.75f))),
                    oscuro = oscuro,
                    encuadre = r.paradas.map { it.lat to it.lon },
                    claveEncuadre = "${r.linea}-${r.ruta}",
                    alPulsarMarcador = { nav.abrir(Ruta.Parada(it.toInt())) },
                )
            }
            itemsIndexed(r.paradas, key = { i, p -> "$i-${p.numero}" }) { i, p ->
                FilaRecorrido(
                    nombre = p.nombre,
                    detalle = "Parada ${p.numero}",
                    color = color,
                    primera = i == 0,
                    ultima = i == r.paradas.lastIndex,
                    lineas = datos.lineasPorParada[p.numero].orEmpty().filter { it != etiqueta },
                    alPulsar = { nav.abrir(Ruta.Parada(p.numero)) },
                )
            }
        }
    }
}

/** Una parada dentro del dibujo vertical del recorrido. */
@Composable
fun FilaRecorrido(
    nombre: String,
    detalle: String,
    color: Color,
    primera: Boolean,
    ultima: Boolean,
    lineas: List<String> = emptyList(),
    alPulsar: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clickable(onClick = alPulsar)
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.width(4.dp).weight(1f).background(if (primera) Color.Transparent else color))
                Box(Modifier.width(4.dp).weight(1f).background(if (ultima) Color.Transparent else color))
            }
            if (primera || ultima) {
                Box(Modifier.size(16.dp).clip(CircleShape).background(color))
            } else {
                Box(Modifier.size(12.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface))
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(capitalizar(nombre), style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (primera || ultima) androidx.compose.ui.text.font.FontWeight.Bold else null)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (lineas.isNotEmpty()) {
                    Text(" · transbordo: " + lineas.take(6).joinToString(" "), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
