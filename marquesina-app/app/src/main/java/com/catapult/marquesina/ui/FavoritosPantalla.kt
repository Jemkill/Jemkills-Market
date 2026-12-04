package com.catapult.marquesina.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.Estimacion
import com.catapult.marquesina.datos.Favorito
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Repositorio
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritosPantalla(nav: Navegador, ajustes: Ajustes, modifier: Modifier) {
    val context = LocalContext.current
    val favoritos by Preferencias.favoritos(context).collectAsStateWithLifecycle(initialValue = null)
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val errorRed by Repositorio.error.collectAsStateWithLifecycle()
    val lista = favoritos
    val tiempos = rememberTiempos(lista.orEmpty().map { it.numero }, ajustes.refrescoApp)
    val t = ahora()
    var manual by remember { mutableStateOf(false) }
    LaunchedEffect(tiempos.cargando) { if (!tiempos.cargando) manual = false }

    Pantalla(
        "Favoritos", modifier,
        subtitulo = if (tiempos.actualizado > 0) "Actualizado a las ${hora(tiempos.actualizado)}" else null,
        acciones = {
            IconButton(onClick = { nav.abrir(Ruta.Buscar) }) { Icon(Icons.Rounded.Search, "Buscar") }
            IconButton(onClick = { nav.abrir(Ruta.Ajustes) }) { Icon(Icons.Rounded.Settings, "Ajustes") }
        },
    ) { m ->
        when {
            lista == null -> Cargando(m)
            lista.isEmpty() -> Column(m) {
                errorRed?.let { AvisoError(it, Modifier.padding(16.dp)) }
                Vacio(
                    Icons.Rounded.StarBorder, "Sin paradas favoritas",
                    "Busca una parada o mira las que tienes cerca y pulsa la estrella para verla aquí y en el widget.",
                    boton = "Buscar parada", alPulsar = { nav.abrir(Ruta.Buscar) },
                )
            }
            else -> PullToRefreshBox(
                isRefreshing = manual,
                onRefresh = { manual = true; tiempos.refrescar() },
                modifier = m,
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    tiempos.error?.let { e -> item { AvisoError(e) } }
                    items(lista, key = { it.numero }) { f ->
                        val parada = red?.paradas?.get(f.numero)
                        TarjetaTiempos(
                            titulo = f.alias.ifBlank { parada?.nombre ?: "Parada ${f.numero}" },
                            subtitulo = listOfNotNull("Parada ${f.numero}", parada?.sentido?.takeIf { it.isNotBlank() }?.let { "hacia $it" })
                                .joinToString(" · "),
                            estimaciones = tiempos.datos[f.numero]?.filter { f.lineas.isEmpty() || it.linea in f.lineas },
                            ahora = t,
                            ajustes = ajustes,
                            alPulsar = { nav.abrir(Ruta.Parada(f.numero)) },
                            acciones = {
                                IconButton(onClick = { nav.abrir(Ruta.EditarFavorito(f.numero)) }) {
                                    Icon(Icons.Rounded.Edit, "Editar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Tarjeta con el nombre de una parada y los próximos autobuses de cada línea. */
@Composable
fun TarjetaTiempos(
    titulo: String,
    subtitulo: String,
    estimaciones: List<Estimacion>?,
    ahora: Long,
    ajustes: Ajustes,
    alPulsar: () -> Unit,
    acciones: @Composable () -> Unit = {},
) {
    Card(
        onClick = alPulsar,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 6.dp, top = 14.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(titulo, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                acciones()
            }
            Spacer(Modifier.height(8.dp))
            when {
                estimaciones == null -> Text("Cargando tiempos…", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                estimaciones.isEmpty() -> Text("No hay autobuses previstos ahora mismo", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                else -> estimaciones.forEach { e -> FilaEstimacion(e, ahora, ajustes) }
            }
        }
    }
}

@Composable
fun FilaEstimacion(e: Estimacion, ahora: Long, ajustes: Ajustes) {
    Row(
        Modifier.fillMaxWidth().padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InsigniaLinea(e.linea)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(capitalizar(e.destino1.ifBlank { "—" }), style = MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            e.distancia1?.let {
                Text(com.catapult.marquesina.datos.Geo.textoDistancia(it.toDouble()) + " de distancia",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Espera(e.llegada1, ahora, ajustes.horaLlegada)
            if (ajustes.segundaLlegada && e.llegada2 != null) {
                Espera(e.llegada2, ahora, false, principal = false)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditarFavoritoPantalla(numero: Int, nav: Navegador) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val favoritos by Preferencias.favoritos(context).collectAsStateWithLifecycle(initialValue = null)
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val f = favoritos?.firstOrNull { it.numero == numero }
    val parada = red?.paradas?.get(numero)

    Pantalla("Editar favorito", nav = nav, subtitulo = parada?.nombre ?: "Parada $numero", grande = false) { m ->
        if (f == null) {
            if (favoritos != null) LaunchedEffect(Unit) { nav.volver() }
            Cargando(m)
            return@Pantalla
        }
        fun guardar(nuevo: Favorito) = alcance.launch { Preferencias.guardarFavorito(context, nuevo) }
        var alias by remember(f.numero) { mutableStateOf(f.alias) }
        LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it; guardar(f.copy(alias = it)) },
                    label = { Text("Nombre propio (por ejemplo «Casa» o «Trabajo»)") },
                    placeholder = { Text(parada?.nombre.orEmpty()) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Text("Líneas que quieres ver", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (f.lineas.isEmpty()) "Ahora se ven todas. Marca las que te interesan para ocultar el resto."
                    else "Solo se ven las marcadas, en la app y en el widget.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    red?.lineasPorParada?.get(numero).orEmpty().forEach { l ->
                        FilterChip(
                            selected = l in f.lineas,
                            onClick = { guardar(f.copy(lineas = if (l in f.lineas) f.lineas - l else f.lineas + l)) },
                            label = { Text(l, fontWeight = FontWeight.Bold) },
                            leadingIcon = { Punto(colorLinea(l)) },
                        )
                    }
                }
            }
            item {
                ListItem(
                    headlineContent = { Text("Mostrar en el widget") },
                    supportingContent = { Text("Si lo quitas, sigue en Favoritos pero no ocupa sitio en la pantalla de inicio") },
                    trailingContent = { Switch(checked = f.enWidget, onCheckedChange = { guardar(f.copy(enWidget = it)) }) },
                    modifier = Modifier.clickable { guardar(f.copy(enWidget = !f.enWidget)) },
                )
                HorizontalDivider()
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { alcance.launch { Preferencias.moverFavorito(context, numero, -1) } }) {
                        Icon(Icons.Rounded.ArrowUpward, null); Spacer(Modifier.width(6.dp)); Text("Subir")
                    }
                    OutlinedButton(onClick = { alcance.launch { Preferencias.moverFavorito(context, numero, 1) } }) {
                        Icon(Icons.Rounded.ArrowDownward, null); Spacer(Modifier.width(6.dp)); Text("Bajar")
                    }
                }
            }
            item {
                OutlinedButton(onClick = {
                    alcance.launch { Preferencias.alternarFavorito(context, numero) }
                    nav.volver()
                }) {
                    Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(6.dp)); Text("Quitar de favoritos")
                }
            }
        }
    }
}

/** Estrella para añadir o quitar una parada de favoritos. */
@Composable
fun BotonFavorito(numero: Int) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val favoritos by Preferencias.favoritos(context).collectAsStateWithLifecycle(initialValue = emptyList())
    val es = favoritos.any { it.numero == numero }
    IconButton(onClick = { alcance.launch { Preferencias.alternarFavorito(context, numero) } }) {
        Icon(
            if (es) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            if (es) "Quitar de favoritos" else "Añadir a favoritos",
            tint = if (es) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
