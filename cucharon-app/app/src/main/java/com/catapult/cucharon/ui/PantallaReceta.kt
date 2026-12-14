package com.catapult.cucharon.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.datos.Categorias
import com.catapult.cucharon.datos.Receta
import com.catapult.cucharon.extraer.Extractor
import com.catapult.cucharon.extraer.ParaClaude
import com.catapult.cucharon.importar.BuscadorWeb
import com.catapult.cucharon.importar.Importador
import com.catapult.cucharon.importar.WebReceta
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantallaReceta(id: String) {
    val ctx = LocalContext.current
    val recetas by Almacen.recetas.collectAsState()
    val r = recetas.firstOrNull { it.id == id }
    if (r == null) {
        // Recién borrada: volver a la lista.
        LaunchedEffect(id) { Navegacion.atras() }
        return
    }
    var borrar by remember { mutableStateOf(false) }
    var reimportar by remember { mutableStateOf(false) }
    var eligiendoCategorias by remember { mutableStateOf(false) }
    var buscandoParecidas by remember { mutableStateOf(false) }
    val tachados = remember(id) { mutableStateListOf<Int>() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = { Navegacion.atras() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
                actions = {
                    IconButton(onClick = { Almacen.guardar(r.copy(favorita = !r.favorita)) }) {
                        Icon(if (r.favorita) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorita",
                            tint = if (r.favorita) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = {
                        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.comoTexto())
                        ctx.startActivity(Intent.createChooser(i, "Compartir receta"))
                    }) { Icon(Icons.Default.Share, "Compartir") }
                    IconButton(onClick = { Navegacion.ir(Destino.Editar(r.id)) }) { Icon(Icons.Default.Edit, "Editar") }
                    IconButton(onClick = { borrar = true }) { Icon(Icons.Default.Delete, "Borrar") }
                },
            )
        },
    ) { relleno ->
        LazyColumn(Modifier.fillMaxSize().padding(relleno)) {
            item {
                if (r.foto.isNotBlank()) {
                    AsyncImage(
                        model = File(r.foto), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
                    )
                }
                Column(Modifier.padding(16.dp)) {
                    Text(r.titulo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    val origen = listOf(r.autor, r.plataforma).filter { it.isNotBlank() }.joinToString(" · ")
                    if (origen.isNotBlank()) Text(origen, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        r.categorias.forEach { c ->
                            SuggestionChip(onClick = { eligiendoCategorias = true }, label = { Text(c) }, icon = { IconoCategoria(c, 18.dp) })
                        }
                        AssistChip(
                            onClick = { eligiendoCategorias = true },
                            label = { Text(if (r.categorias.isEmpty()) "Añadir categoría" else "Cambiar") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp)) },
                        )
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (r.raciones.isNotBlank()) AssistChip(onClick = {}, label = { Text(r.raciones) }, leadingIcon = { Icon(Icons.Default.People, null, Modifier.size(16.dp)) })
                        if (r.tiempo.isNotBlank()) AssistChip(onClick = {}, label = { Text(r.tiempo) }, leadingIcon = { Icon(Icons.Default.Schedule, null, Modifier.size(16.dp)) })
                        if (r.url.isNotBlank()) AssistChip(
                            onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) } },
                            label = { Text("Ver vídeo") }, leadingIcon = { Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)) },
                        )
                    }
                    if (r.webReceta.isNotBlank()) {
                        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.webReceta))) } }) {
                            Text("Receta sacada de la web del autor")
                        }
                    }
                }
            }

            item { Titulo("Ingredientes", if (r.ingredientes.isEmpty()) "No se han encontrado" else null) }
            itemsIndexed(r.ingredientes) { i, ing ->
                val tachado = i in tachados
                Row(
                    Modifier.fillMaxWidth().clickable { if (tachado) tachados.remove(i) else tachados.add(i) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = tachado, onCheckedChange = { if (it) tachados.add(i) else tachados.remove(i) })
                    Text(
                        ing,
                        textDecoration = if (tachado) TextDecoration.LineThrough else null,
                        color = if (tachado) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            item { Titulo("Pasos", if (r.pasos.isEmpty()) "No se han encontrado" else null) }
            itemsIndexed(r.pasos) { i, paso ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) { Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelLarge) }
                    Spacer(Modifier.width(12.dp))
                    Text(paso, Modifier.weight(1f).padding(top = 3.dp))
                }
            }

            if (r.notas.isNotBlank()) {
                item {
                    Titulo("Notas", null)
                    Text(r.notas, Modifier.padding(horizontal = 16.dp))
                }
            }

            item { Mejorar(r, onReimportar = { reimportar = true }, onParecidas = { buscandoParecidas = true }) }

            if (r.tieneTextoOriginal) {
                item { Titulo("Texto original", null) }
                item { Original("Descripción", r.textoDescripcion) }
                item { Original("Comentarios del autor", r.textoComentarios) }
                item { Original("Texto en pantalla", r.textoPantalla) }
                item { Original("Subtítulos", r.textoSubtitulos) }
                item { Original("Audio transcrito", r.textoAudio) }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (borrar) {
        AlertDialog(
            onDismissRequest = { borrar = false },
            title = { Text("¿Borrar la receta?") },
            text = { Text("«${r.titulo}» se borrará del móvil.") },
            confirmButton = { TextButton(onClick = { borrar = false; Almacen.borrar(r.id) }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { borrar = false }) { Text("Cancelar") } },
        )
    }
    if (buscandoParecidas) DialogoParecidas(r) { buscandoParecidas = false }
    if (eligiendoCategorias) {
        DialogoCategorias(
            seleccion = r.categorias,
            onAceptar = { Almacen.guardar(r.copy(categorias = it)); eligiendoCategorias = false },
            onCerrar = { eligiendoCategorias = false },
        )
    }
    if (reimportar) {
        AlertDialog(
            onDismissRequest = { reimportar = false },
            title = { Text("¿Volver a sacar con todo?") },
            text = { Text("Se vuelve a leer el vídeo usando también el audio y el texto en pantalla. Lo que hayas cambiado a mano en esta receta se sustituye.") },
            confirmButton = {
                TextButton(onClick = {
                    reimportar = false
                    Importador.importarEnlace(ctx, r.url, todo = true, existente = r)
                    Navegacion.ir(Destino.Importar)
                }) { Text("Sacar") }
            },
            dismissButton = { TextButton(onClick = { reimportar = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Titulo(texto: String, aviso: String?) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp)) {
        Text(texto, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        if (aviso != null) Text(aviso, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Cómo mejorar una receta que ha salido mal: Claude (gratis con la suscripción) o volver a sacarla con todo. */
@Composable
private fun Mejorar(r: Receta, onReimportar: () -> Unit, onParecidas: () -> Unit) {
    val ctx = LocalContext.current
    Card(
        Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("¿Ha salido mal?", style = MaterialTheme.typography.titleMedium)
            Text(
                "1. «Copiar para Claude» copia todo el texto del vídeo y abre Claude: pégalo allí.\n" +
                    "2. Copia la respuesta de Claude y pulsa «Pegar respuesta».",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    ParaClaude.copiar(ctx, ParaClaude.texto(r))
                    Toast.makeText(ctx, "Copiado: pégalo en Claude", Toast.LENGTH_SHORT).show()
                    ParaClaude.abrirClaude(ctx)
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Copiar para Claude")
                }
                OutlinedButton(onClick = {
                    val e = Extractor.deTextoEscrito(ParaClaude.pegado(ctx).orEmpty())
                    if (e.vacia) {
                        Toast.makeText(ctx, "En el portapapeles no hay una receta", Toast.LENGTH_LONG).show()
                    } else {
                        Almacen.guardar(
                            r.copy(
                                titulo = e.titulo.ifBlank { r.titulo }, raciones = e.raciones.ifBlank { r.raciones },
                                tiempo = e.tiempo.ifBlank { r.tiempo }, ingredientes = e.ingredientes.ifEmpty { r.ingredientes },
                                pasos = e.pasos.ifEmpty { r.pasos }, notas = e.notas.ifBlank { r.notas },
                            ),
                        )
                        Toast.makeText(ctx, "Receta actualizada", Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Pegar respuesta")
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            OutlinedButton(onClick = onParecidas, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.TravelExplore, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Buscar recetas parecidas en internet")
            }
            if (r.url.isNotBlank()) {
                OutlinedButton(onClick = onReimportar, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Volver a sacar con audio y pantalla")
                }
            }
        }
    }
}

@Composable
private fun Original(nombre: String, texto: String) {
    if (texto.isBlank()) return
    var abierto by rememberSaveable(nombre) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { abierto = !abierto }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(nombre, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(if (abierto) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
        }
        if (abierto) {
            SelectionContainer {
                Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider()
    }
}

/** Recetas con el mismo nombre publicadas en webs: se elige una y sustituye ingredientes y pasos. */
@Composable
private fun DialogoParecidas(r: Receta, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    var resultados by remember { mutableStateOf<List<WebReceta.Encontrada>?>(null) }
    var fallo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(r.id) {
        try {
            resultados = BuscadorWeb.buscar(r.titulo)
        } catch (e: Exception) {
            fallo = e.message ?: "sin conexión"
            resultados = emptyList()
        }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Recetas parecidas") },
        text = {
            val lista = resultados
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    lista == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Buscando «${r.titulo}»…")
                    }
                    lista.isEmpty() -> Text(fallo?.let { "No se pudo buscar: $it" } ?: "No se han encontrado webs con esta receta.")
                    else -> {
                        Text("Elige una para sustituir los ingredientes y los pasos (el título y el vídeo se quedan).", style = MaterialTheme.typography.bodySmall)
                        lista.forEach { w ->
                            Card(
                                Modifier.fillMaxWidth().clickable {
                                    Almacen.guardar(
                                        r.copy(
                                            ingredientes = w.receta.ingredientes.ifEmpty { r.ingredientes },
                                            pasos = w.receta.pasos.ifEmpty { r.pasos },
                                            raciones = w.receta.raciones.ifBlank { r.raciones },
                                            tiempo = w.receta.tiempo.ifBlank { r.tiempo },
                                            webReceta = w.url,
                                            notas = listOf(r.notas, "Ingredientes y pasos de ${w.url}").filter { it.isNotBlank() }.joinToString("\n"),
                                        ),
                                    )
                                    Toast.makeText(ctx, "Receta actualizada", Toast.LENGTH_SHORT).show()
                                    onCerrar()
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(w.receta.titulo.ifBlank { w.url }, style = MaterialTheme.typography.titleSmall)
                                    Text(Uri.parse(w.url).host.orEmpty().removePrefix("www."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    Text("${w.receta.ingredientes.size} ingredientes · ${w.receta.pasos.size} pasos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
    )
}
