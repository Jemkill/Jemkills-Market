package com.catapult.espoti.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.catapult.espoti.datos.Album
import com.catapult.espoti.datos.Artista
import com.catapult.espoti.datos.Biblioteca
import com.catapult.espoti.datos.Cancion
import com.catapult.espoti.datos.Emparejador
import com.catapult.espoti.datos.Listas
import com.catapult.espoti.reproductor.Mando
import kotlinx.coroutines.launch

// ---------- Piezas comunes ----------

@Composable
fun Caratula(modelo: Any?, tamano: Dp, modifier: Modifier = Modifier, redondeo: Dp = 8.dp) {
    val forma = RoundedCornerShape(redondeo)
    val hueco = @Composable {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Box(modifier.size(tamano).clip(forma)) {
        SubcomposeAsyncImage(
            model = modelo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { hueco() },
            error = { hueco() },
        )
    }
}

@Composable
fun Cabecera(titulo: String, subtitulo: String? = null, onVolver: (() -> Unit)? = null, acciones: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onVolver != null) {
            IconButton(onClick = onVolver) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Volver") }
        } else Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitulo != null) {
                Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        acciones()
    }
}

fun duracionTexto(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun FilaCancion(
    cancion: Cancion,
    mando: Mando,
    avisar: (String) -> Unit,
    onPulsar: () -> Unit,
    extraMenu: (@Composable (cerrar: () -> Unit) -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    var eligiendoLista by remember { mutableStateOf(false) }
    val sonando = mando.actual?.mediaId == cancion.id.toString()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPulsar).padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Caratula(cancion.caratula, 48.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                cancion.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (sonando) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (sonando) FontWeight.Bold else FontWeight.Normal,
            )
            Text(
                "${cancion.artista} · ${duracionTexto(cancion.duracionMs)}",
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Más") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = {
                    menu = false; mando.siguienteEnCola(cancion); avisar("Sonará a continuación")
                })
                DropdownMenuItem(text = { Text("Añadir a la cola") }, onClick = {
                    menu = false; mando.alFinalDeLaCola(cancion); avisar("Añadida a la cola")
                })
                DropdownMenuItem(text = { Text("Añadir a una lista…") }, onClick = {
                    menu = false; eligiendoLista = true
                })
                extraMenu?.invoke { menu = false }
            }
        }
    }
    if (eligiendoLista) {
        ElegirLista(listOf(cancion), avisar) { eligiendoLista = false }
    }
}

/** Diálogo para añadir canciones a una lista existente o a una nueva. */
@Composable
fun ElegirLista(canciones: List<Cancion>, avisar: (String) -> Unit, onCerrar: () -> Unit) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    val listas by Listas.listas.collectAsState()
    var nombreNueva by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Añadir a una lista") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listas.forEach { l ->
                    Text(
                        l.nombre,
                        Modifier.fillMaxWidth().clickable {
                            ambito.launch { Listas.anadir(contexto, l.id, canciones); avisar("Añadida a «${l.nombre}»") }
                            onCerrar()
                        }.padding(vertical = 10.dp),
                    )
                }
                if (listas.isNotEmpty()) HorizontalDivider()
                OutlinedTextField(
                    value = nombreNueva, onValueChange = { nombreNueva = it },
                    label = { Text("Lista nueva") }, singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = nombreNueva.isNotBlank(), onClick = {
                val nombre = nombreNueva.trim()
                ambito.launch {
                    val nueva = Listas.crear(contexto, nombre)
                    Listas.anadir(contexto, nueva.id, canciones)
                    avisar("Creada «$nombre»")
                }
                onCerrar()
            }) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun Cargando() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun Vacio(texto: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- Pestañas ----------

@Composable
fun PantallaCanciones(mando: Mando, avisar: (String) -> Unit) {
    val canciones by Biblioteca.canciones.collectAsState()
    val cargando by Biblioteca.cargando.collectAsState()
    var busqueda by rememberSaveable { mutableStateOf("") }
    val filtradas = remember(canciones, busqueda) {
        val q = Emparejador.limpiar(busqueda)
        if (q.isEmpty()) canciones
        else canciones.filter { Emparejador.limpiar("${it.titulo} ${it.artista} ${it.album}").contains(q) }
    }
    Column(Modifier.fillMaxSize()) {
        Cabecera("Canciones", "${canciones.size} en el móvil") {
            IconButton(onClick = { mando.reproducir(filtradas, mezclar = true) }) {
                Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio")
            }
        }
        OutlinedTextField(
            value = busqueda, onValueChange = { busqueda = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text("Buscar canción, artista o álbum") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (busqueda.isNotEmpty()) IconButton(onClick = { busqueda = "" }) { Icon(Icons.Rounded.Clear, contentDescription = "Borrar") }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
        )
        when {
            cargando && canciones.isEmpty() -> Cargando()
            canciones.isEmpty() -> Vacio("No hay música en el móvil.")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                itemsIndexed(filtradas, key = { _, c -> c.id }) { i, c ->
                    FilaCancion(c, mando, avisar, onPulsar = { mando.reproducir(filtradas, i) })
                }
            }
        }
    }
}

@Composable
fun PantallaAlbumes(onAbrir: (Album) -> Unit) {
    val canciones by Biblioteca.canciones.collectAsState()
    val albumes = remember(canciones) { Biblioteca.albumes(canciones) }
    Column(Modifier.fillMaxSize()) {
        Cabecera("Álbumes", "${albumes.size}")
        if (albumes.isEmpty()) Vacio("No hay álbumes.")
        else LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(albumes, key = { it.id }) { a ->
                Column(Modifier.clickable { onAbrir(a) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                        Caratula(Cancion.caratulaDe(a.id), 400.dp, Modifier.fillMaxSize(), redondeo = 12.dp)
                    }
                    Text(a.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Text(a.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun PantallaArtistas(onAbrir: (Artista) -> Unit) {
    val canciones by Biblioteca.canciones.collectAsState()
    val artistas = remember(canciones) { Biblioteca.artistas(canciones) }
    Column(Modifier.fillMaxSize()) {
        Cabecera("Artistas", "${artistas.size}")
        if (artistas.isEmpty()) Vacio("No hay artistas.")
        else LazyColumn(Modifier.fillMaxSize()) {
            items(artistas, key = { it.nombre }) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { onAbrir(a) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Caratula(a.canciones.first().caratula, 48.dp, redondeo = 24.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(a.nombre, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.canciones.size} canciones", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Álbum o artista abierto: botones de reproducir/aleatorio y sus canciones. */
@Composable
fun DetalleCanciones(
    titulo: String,
    subtitulo: String,
    canciones: List<Cancion>,
    mando: Mando,
    avisar: (String) -> Unit,
    onVolver: () -> Unit,
) {
    var eligiendoLista by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Cabecera(titulo, subtitulo, onVolver) }
        item {
            BotonesReproducir(
                onReproducir = { mando.reproducir(canciones) },
                onAleatorio = { mando.reproducir(canciones, mezclar = true) },
                onAnadirALista = { eligiendoLista = true },
            )
        }
        itemsIndexed(canciones, key = { _, c -> c.id }) { i, c ->
            FilaCancion(c, mando, avisar, onPulsar = { mando.reproducir(canciones, i) })
        }
    }
    if (eligiendoLista) ElegirLista(canciones, avisar) { eligiendoLista = false }
}

@Composable
fun BotonesReproducir(onReproducir: () -> Unit, onAleatorio: () -> Unit, onAnadirALista: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(onClick = onReproducir, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Reproducir")
        }
        FilledTonalButton(onClick = onAleatorio, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Shuffle, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Aleatorio")
        }
        if (onAnadirALista != null) {
            IconButton(onClick = onAnadirALista) { Icon(Icons.Rounded.Add, contentDescription = "Añadir a una lista") }
        }
    }
}
