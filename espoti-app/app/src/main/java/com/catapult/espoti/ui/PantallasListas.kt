package com.catapult.espoti.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.catapult.espoti.datos.Biblioteca
import com.catapult.espoti.datos.Emparejador
import com.catapult.espoti.datos.Entrada
import com.catapult.espoti.datos.Listas
import com.catapult.espoti.reproductor.Mando
import com.catapult.espoti.spotify.ImportarCsv
import com.catapult.espoti.spotify.Spotify
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
fun PantallaListas(onAbrir: (String) -> Unit, onImportar: () -> Unit) {
    val listas by Listas.listas.collectAsState()
    val canciones by Biblioteca.canciones.collectAsState()
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var creando by remember { mutableStateOf(false) }
    var nombre by remember { mutableStateOf("") }
    val emparejador = remember(canciones) { Emparejador(canciones) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Cabecera("Listas") {
                TextButton(onClick = { creando = true }) { Text("Nueva") }
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clickable(onClick = onImportar),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Traer listas de Spotify", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Se buscan sus canciones entre la música del móvil.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (listas.isEmpty()) item {
            Text(
                "Aún no tienes listas.", Modifier.padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(listas, key = { it.id }) { l ->
            val tienes = remember(l, emparejador) { l.entradas.count { emparejador.buscar(it) != null } }
            Row(
                Modifier.fillMaxWidth().clickable { onAbrir(l.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(l.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${l.origen} · $tienes de ${l.entradas.size} en el móvil",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (creando) {
        AlertDialog(
            onDismissRequest = { creando = false },
            title = { Text("Lista nueva") },
            text = { OutlinedTextField(nombre, { nombre = it }, singleLine = true, label = { Text("Nombre") }) },
            confirmButton = {
                TextButton(enabled = nombre.isNotBlank(), onClick = {
                    val n = nombre.trim()
                    ambito.launch { onAbrir(Listas.crear(contexto, n).id) }
                    nombre = ""; creando = false
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { creando = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun DetalleLista(id: String, mando: Mando, avisar: (String) -> Unit, onVolver: () -> Unit) {
    val listas by Listas.listas.collectAsState()
    val canciones by Biblioteca.canciones.collectAsState()
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    val lista = listas.firstOrNull { it.id == id }
    var borrando by remember { mutableStateOf(false) }
    var verQueFalta by remember { mutableStateOf(false) }
    if (lista == null) {
        LaunchedEffect(Unit) { onVolver() }
        return
    }
    val emparejador = remember(canciones) { Emparejador(canciones) }
    // Cada entrada con su canción del móvil (o null si no la tienes).
    val resueltas = remember(lista, emparejador) { lista.entradas.map { it to emparejador.buscar(it) } }
    val disponibles = resueltas.mapNotNull { it.second }
    val faltan = resueltas.filter { it.second == null }.map { it.first }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Cabecera(lista.nombre, "${disponibles.size} de ${lista.entradas.size} en el móvil · ${lista.origen}", onVolver) {
                IconButton(onClick = { borrando = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Borrar lista") }
            }
        }
        if (disponibles.isNotEmpty()) item {
            BotonesReproducir(
                onReproducir = { mando.reproducir(disponibles) },
                onAleatorio = { mando.reproducir(disponibles, mezclar = true) },
            )
        }
        if (faltan.isNotEmpty()) item {
            Row(
                Modifier.fillMaxWidth().clickable { verQueFalta = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text(
                    "Te faltan ${faltan.size} canciones en el móvil. Ver cuáles",
                    Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        itemsIndexed(resueltas, key = { i, _ -> i }) { i, (entrada, cancion) ->
            if (cancion != null) {
                val posEnDisponibles = disponibles.indexOf(cancion)
                FilaCancion(
                    cancion, mando, avisar,
                    onPulsar = { mando.reproducir(disponibles, posEnDisponibles) },
                    extraMenu = { cerrar ->
                        DropdownMenuItem(text = { Text("Quitar de la lista") }, onClick = {
                            cerrar(); ambito.launch { Listas.quitar(contexto, lista.id, i) }
                        })
                    },
                )
            } else {
                EntradaQueFalta(entrada)
            }
        }
    }
    if (borrando) {
        AlertDialog(
            onDismissRequest = { borrando = false },
            title = { Text("¿Borrar «${lista.nombre}»?") },
            text = { Text("Solo se borra la lista; las canciones siguen en el móvil.") },
            confirmButton = {
                TextButton(onClick = {
                    borrando = false
                    ambito.launch { Listas.borrar(contexto, lista.id) }
                    onVolver()
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { borrando = false }) { Text("Cancelar") } },
        )
    }
    if (verQueFalta) {
        AlertDialog(
            onDismissRequest = { verQueFalta = false },
            title = { Text("No están en el móvil") },
            text = {
                LazyColumn {
                    items(faltan) { e -> Text("• ${e.titulo} — ${e.artista}", Modifier.padding(vertical = 3.dp)) }
                }
            },
            confirmButton = { TextButton(onClick = { verQueFalta = false }) { Text("Cerrar") } },
        )
    }
}

@Composable
private fun EntradaQueFalta(e: Entrada) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.SearchOff, contentDescription = "No está en el móvil", tint = MaterialTheme.colorScheme.outline)
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(e.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.outline)
            Text(e.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

/** Traer listas de Spotify: con la cuenta conectada, por enlace o desde un CSV. */
@Composable
fun PantallaImportar(avisar: (String) -> Unit, onHecho: (String?) -> Unit, onVolver: () -> Unit) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    val conectado = remember { Spotify.conectado(contexto) }
    var misListas by remember { mutableStateOf<List<Spotify.ListaSpotify>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var trabajando by remember { mutableStateOf<String?>(null) }
    var enlace by remember { mutableStateOf("") }

    /** Guarda las entradas como lista nueva y cuenta cuántas tienes. */
    suspend fun guardar(nombre: String, origen: String, entradas: List<Entrada>) {
        if (entradas.isEmpty()) { avisar("La lista está vacía."); return }
        val emparejador = Emparejador(Biblioteca.canciones.value)
        val conId = entradas.map { e -> e.copy(idLocal = emparejador.buscar(e)?.id) }
        val lista = Listas.crear(contexto, nombre, origen, conId)
        avisar("«$nombre»: tienes ${conId.count { it.idLocal != null }} de ${conId.size} canciones")
        onHecho(lista.id)
    }

    fun importarSpotify(id: String) {
        if (trabajando != null) return
        trabajando = "Leyendo la lista de Spotify…"
        ambito.launch {
            try {
                val nombre = Spotify.nombreLista(contexto, id)
                trabajando = "Leyendo «$nombre»…"
                guardar(nombre, "Spotify", Spotify.canciones(contexto, id))
            } catch (e: IOException) {
                error = e.message ?: "No se pudo leer de Spotify."
            } finally {
                trabajando = null
            }
        }
    }

    val abrirCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        trabajando = "Leyendo el archivo…"
        ambito.launch {
            try {
                val r = ImportarCsv.leer(contexto, uri)
                guardar(r.nombre, "CSV", r.entradas)
            } catch (e: Exception) {
                error = e.message ?: "No se pudo leer el archivo."
            } finally {
                trabajando = null
            }
        }
    }

    LaunchedEffect(conectado) {
        if (conectado) {
            try {
                misListas = Spotify.misListas(contexto)
            } catch (e: IOException) {
                error = e.message
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { Cabecera("Traer de Spotify", onVolver = onVolver) }
        trabajando?.let { t ->
            item {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(t, Modifier.padding(start = 12.dp))
                }
            }
        }
        error?.let { e ->
            item { Text(e, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        }

        // Opción 1: archivo CSV (no necesita nada de Spotify).
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Desde un archivo CSV", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Exporta la lista en el navegador (por ejemplo con Exportify o TuneMyMusic) y ábrela aquí.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = {
                    abrirCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream"))
                }) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null)
                    Text("Abrir CSV", Modifier.padding(start = 8.dp))
                }
            }
            HorizontalDivider()
        }

        // Opción 2: cuenta conectada.
        if (!conectado) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Con tu cuenta de Spotify", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Conecta tu cuenta en Ajustes para ver aquí todas tus listas y las canciones que te gustan.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Por enlace", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = enlace, onValueChange = { enlace = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("https://open.spotify.com/playlist/…") },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                        singleLine = true,
                    )
                    Button(enabled = enlace.isNotBlank(), onClick = {
                        val id = Spotify.idDeEnlace(enlace)
                        if (id == null) error = "Ese enlace no parece de una lista de Spotify." else importarSpotify(id)
                    }) { Text("Importar enlace") }
                }
                HorizontalDivider()
                Text("Tus listas", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
            }
            item {
                FilaListaSpotify("Canciones que te gustan", "Tus favoritas", Icons.Rounded.Favorite) {
                    importarSpotify(Spotify.GUARDADAS)
                }
            }
            val l = misListas
            if (l == null && error == null) item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            if (l != null) items(l, key = { it.id }) { s ->
                FilaListaSpotify(s.nombre, "${s.total} canciones · ${s.propietario}", Icons.Rounded.QueueMusic) {
                    importarSpotify(s.id)
                }
            }
        }
    }
}

@Composable
private fun FilaListaSpotify(titulo: String, sub: String, icono: androidx.compose.ui.graphics.vector.ImageVector, onImportar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onImportar).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.CloudDownload, contentDescription = "Importar")
    }
}
