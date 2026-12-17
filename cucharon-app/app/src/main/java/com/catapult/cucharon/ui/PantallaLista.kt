package com.catapult.cucharon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as itemsFila
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.width
import com.catapult.cucharon.datos.Ajustes
import com.catapult.cucharon.datos.Tamano
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.datos.Categorias
import com.catapult.cucharon.datos.Receta
import com.catapult.cucharon.extraer.Texto
import com.catapult.cucharon.importar.Importador
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaLista() {
    val recetas by Almacen.recetas.collectAsState()
    val categorias by Categorias.lista.collectAsState()
    val importando by Importador.estado.collectAsState()
    var busqueda by rememberSaveable { mutableStateOf("") }
    // "" = recetario por categorías, FAVORITAS, SIN_CATEGORIA o el nombre de una categoría.
    var filtro by rememberSaveable { mutableStateOf("") }
    val tamano = Ajustes.valor.collectAsState().value.tamano
    var menuTamano by remember { mutableStateOf(false) }

    val buscadas = remember(recetas, busqueda) {
        val claves = Texto.palabras(busqueda)
        recetas.filter { r ->
            claves.all { c -> Texto.normalizar(r.titulo + " " + r.autor + " " + r.ingredientes.joinToString(" ") + " " + r.categorias.joinToString(" ")).contains(c) }
        }
    }
    val existentes = remember(categorias) { categorias.map { it.nombre }.toSet() }
    fun sinCategoria(r: Receta) = r.categorias.none { it in existentes }
    val filtradas = remember(buscadas, filtro, existentes) {
        when (filtro) {
            "" -> buscadas
            FAVORITAS -> buscadas.filter { it.favorita }
            SIN_CATEGORIA -> buscadas.filter { sinCategoria(it) }
            else -> buscadas.filter { filtro in it.categorias }
        }
    }
    // Si la categoría elegida se borra o se renombra, volver al recetario.
    if (filtro != "" && filtro != FAVORITAS && filtro != SIN_CATEGORIA && filtro !in existentes) filtro = ""

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CabezaGato(Modifier.size(40.dp))
                        Spacer(Modifier.size(10.dp))
                        Text("Chup Chup", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuTamano = true }) {
                            Icon(Icons.Default.GridView, contentDescription = "Tamaño de las tarjetas")
                        }
                        DropdownMenu(menuTamano, { menuTamano = false }) {
                            Text(
                                "Tamaño de las tarjetas", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Tamano.entries.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text(t.texto) },
                                    onClick = { ponerTamano(t); menuTamano = false },
                                    leadingIcon = { if (t == tamano) Icon(Icons.Default.Check, null) else Spacer(Modifier.width(24.dp)) },
                                )
                            }
                            Text(
                                "También puedes pellizcar la lista.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = { Navegacion.ir(Destino.TikTok) }) {
                        Icon(Icons.Default.Bookmarks, contentDescription = "Guardados de TikTok")
                    }
                    IconButton(onClick = { Navegacion.ir(Destino.Editar(null)) }) {
                        Icon(Icons.Default.Edit, contentDescription = "Escribir una receta")
                    }
                    IconButton(onClick = { Navegacion.ir(Destino.Ajustes) }) {
                        Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { Navegacion.ir(Destino.Importar) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (importando.activa) "Importando…" else "Importar") },
            )
        },
    ) { relleno ->
        LazyVerticalGrid(
            columns = if (tamano == Tamano.LISTA) GridCells.Fixed(1) else GridCells.Adaptive(tamano.anchoMinimo.dp),
            modifier = Modifier.fillMaxSize().padding(relleno).pellizco(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(if (tamano == Tamano.PEQUENA) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (tamano == Tamano.PEQUENA || tamano == Tamano.LISTA) 6.dp else 10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "cabecera") {
                Column {
                    OutlinedTextField(
                        value = busqueda,
                        onValueChange = { busqueda = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Buscar por nombre o ingrediente") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                    )
                    LazyRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item { FilterChip(selected = filtro == "", onClick = { filtro = "" }, label = { Text("Recetario (${recetas.size})") }) }
                        item {
                            FilterChip(
                                selected = filtro == FAVORITAS, onClick = { filtro = FAVORITAS }, label = { Text("Favoritas") },
                                leadingIcon = { Icon(Icons.Default.Favorite, null, Modifier.size(16.dp)) },
                            )
                        }
                        itemsFila(categorias.filter { c -> recetas.any { c.nombre in it.categorias } }, key = { it.nombre }) { c ->
                            val n = recetas.count { c.nombre in it.categorias }
                            FilterChip(selected = filtro == c.nombre, onClick = { filtro = c.nombre }, label = { Text("${c.nombre} ($n)") }, leadingIcon = { IconoCategoria(c.nombre, 18.dp) })
                        }
                        if (recetas.any { sinCategoria(it) }) {
                            item { FilterChip(selected = filtro == SIN_CATEGORIA, onClick = { filtro = SIN_CATEGORIA }, label = { Text("Sin categoría") }) }
                        }
                        item {
                            AssistChip(
                                onClick = { Navegacion.ir(Destino.Categorias) }, label = { Text("Categorías") },
                                leadingIcon = { Icon(Icons.Default.Tune, null, Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
            }
            if (recetas.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "vacia") { Vacia() }
            } else if (filtro == "" && busqueda.isBlank()) {
                // Recetario: una sección por categoría, en su orden; una receta puede salir en varias.
                val grupos = categorias.map { c -> c.nombre to c.nombre to recetas.filter { c.nombre in it.categorias } } +
                    (("Sin categoría" to SIN_CATEGORIA) to recetas.filter { sinCategoria(it) })
                val conRecetas = grupos.filter { it.second.isNotEmpty() }
                val soloSinCategoria = conRecetas.size == 1 && conRecetas[0].first.second == SIN_CATEGORIA
                for ((cabecera, lista) in conRecetas) {
                    val (etiqueta, clave) = cabecera
                    if (!soloSinCategoria) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "g-$clave") {
                            Row(
                                Modifier.fillMaxWidth().clickable { filtro = clave }.padding(top = 12.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(Modifier.weight(1f)) {
                                    if (clave == SIN_CATEGORIA) Text(etiqueta, style = MaterialTheme.typography.titleLarge)
                                    else EtiquetaCategoria(clave, MaterialTheme.typography.titleLarge, 28.dp)
                                }
                                Text("${lista.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(lista, key = { "$clave/${it.id}" }) { r -> Tarjeta(r, tamano) }
                }
            } else {
                if (filtradas.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "nada") {
                        Text(
                            "No hay recetas aquí.", Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(filtradas, key = { it.id }) { r -> Tarjeta(r, tamano) }
            }
        }
    }
}

private const val FAVORITAS = "\u0001favoritas"
private const val SIN_CATEGORIA = "\u0001sin"

private fun ponerTamano(t: Tamano) = Ajustes.cambiar(Ajustes.valor.value.copy(tamano = t))

/** Pellizcar con dos dedos agranda o encoge las tarjetas, como la galería de fotos. */
private fun Modifier.pellizco() = pointerInput(Unit) {
    val cuadricula = listOf(Tamano.PEQUENA, Tamano.MEDIANA, Tamano.GRANDE)
    awaitEachGesture {
        var zoom = 1f
        do {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            if (ev.changes.count { it.pressed } >= 2) {
                zoom *= ev.calculateZoom()
                ev.changes.forEach { it.consume() }
                val actual = Ajustes.valor.value.tamano
                val paso = when { zoom > 1.3f -> 1; zoom < 0.77f -> -1; else -> 0 }
                if (paso != 0) {
                    zoom = 1f
                    val i = cuadricula.indexOf(actual)
                    val nuevo = if (i < 0) (if (paso > 0) Tamano.GRANDE else Tamano.PEQUENA)
                    else cuadricula[(i + paso).coerceIn(0, cuadricula.lastIndex)]
                    if (nuevo != actual) ponerTamano(nuevo)
                }
            }
        } while (ev.changes.any { it.pressed })
    }
}

@Composable
private fun Tarjeta(r: Receta, tamano: Tamano) {
    if (tamano == Tamano.LISTA) { Fila(r); return }
    val pequena = tamano == Tamano.PEQUENA
    Card(
        modifier = Modifier.fillMaxWidth().clickable { Navegacion.ir(Destino.Ver(r.id)) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (tamano == Tamano.GRANDE) 0.85f else 1f).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            if (r.foto.isNotBlank()) {
                AsyncImage(
                    model = File(r.foto), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Default.Restaurant, null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(if (pequena) 28.dp else 48.dp).align(Alignment.Center),
                )
            }
            if (r.favorita) Corazon(Modifier.align(Alignment.TopEnd).padding(if (pequena) 4.dp else 8.dp), pequena)
        }
        Column(Modifier.padding(if (pequena) 6.dp else 10.dp)) {
            Text(
                r.titulo, style = if (pequena) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (pequena) return@Column
            val sub = listOf(r.plataforma, "${r.ingredientes.size} ingr.").filter { it.isNotBlank() }.joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun Corazon(modifier: Modifier, pequeno: Boolean = false) {
    Icon(
        Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .padding(if (pequeno) 2.dp else 4.dp).size(if (pequeno) 12.dp else 18.dp),
    )
}

/** Vista de lista: una fila con la foto pequeña, para pasar muchas recetas deprisa. */
@Composable
private fun Fila(r: Receta) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { Navegacion.ir(Destino.Ver(r.id)) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (r.foto.isNotBlank()) {
                    AsyncImage(model = File(r.foto), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Default.Restaurant, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(r.titulo, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOf(r.plataforma, "${r.ingredientes.size} ingr.").filter { it.isNotBlank() }.joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (r.favorita) Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp).size(18.dp))
        }
    }
}

@Composable
private fun Vacia() {
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.Restaurant, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Aún no hay recetas", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "En TikTok, YouTube o Instagram pulsa «Compartir» en un vídeo de cocina y elige Chup Chup. " +
                "También puedes pegar el enlace con «Importar», o compartir un vídeo o una captura de la galería.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
