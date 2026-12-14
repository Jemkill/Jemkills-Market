package com.catapult.cucharon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.datos.Categoria
import com.catapult.cucharon.datos.Categorias

/** Diálogo para marcar en qué categorías va una receta (y crear una nueva sin salir). */
@Composable
fun DialogoCategorias(seleccion: List<String>, onAceptar: (List<String>) -> Unit, onCerrar: () -> Unit) {
    val categorias by Categorias.lista.collectAsState()
    var marcadas by remember { mutableStateOf(seleccion.toSet()) }
    var nueva by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Categorías") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                categorias.forEach { c ->
                    val marcada = c.nombre in marcadas
                    Row(
                        Modifier.fillMaxWidth().clickable { marcadas = if (marcada) marcadas - c.nombre else marcadas + c.nombre },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = marcada, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                        EtiquetaCategoria(c.nombre)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(
                        nueva, { nueva = it }, Modifier.weight(1f),
                        placeholder = { Text("Nueva categoría") }, singleLine = true,
                    )
                    IconButton(enabled = nueva.isNotBlank(), onClick = {
                        Categorias.anadir(nueva)?.let { marcadas = marcadas + it }
                        nueva = ""
                    }) { Icon(Icons.Default.Add, "Añadir") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // En el orden del recetario.
                onAceptar(categorias.map { it.nombre }.filter { it in marcadas })
            }) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}

/** Diálogo para crear o cambiar una categoría (nombre y emoji). */
@Composable
private fun DialogoEditarCategoria(original: Categoria?, onCerrar: () -> Unit) {
    var nombre by remember { mutableStateOf(original?.nombre.orEmpty()) }
    var emoji by remember { mutableStateOf(original?.emoji ?: Categorias.EMOJI_POR_DEFECTO) }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(if (original == null) "Nueva categoría" else "Cambiar categoría") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(emoji, { emoji = it.take(8) }, Modifier.width(76.dp), label = { Text("Icono") }, singleLine = true)
                OutlinedTextField(nombre, { nombre = it }, Modifier.weight(1f), label = { Text("Nombre") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = nombre.isNotBlank(), onClick = {
                if (original == null) Categorias.anadir(nombre, emoji) else Categorias.cambiar(original, nombre, emoji)
                onCerrar()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaCategorias() {
    val categorias by Categorias.lista.collectAsState()
    val recetas by Almacen.recetas.collectAsState()
    var editando by remember { mutableStateOf<Categoria?>(null) }
    var creando by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf<Categoria?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categorías") },
                navigationIcon = { IconButton(onClick = { Navegacion.atras() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { creando = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Nueva") })
        },
    ) { relleno ->
        LazyColumn(Modifier.fillMaxSize().padding(relleno), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Text(
                    "Al importar, Chup Chup pone sola la categoría que mejor encaja; puedes cambiarla en cada receta.",
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(categorias, key = { it.nombre }) { c ->
                val n = recetas.count { c.nombre in it.categorias }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        EtiquetaCategoria(c.nombre, MaterialTheme.typography.bodyLarge, 26.dp)
                        Text(if (n == 1) "1 receta" else "$n recetas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { Categorias.mover(c, -1) }) { Icon(Icons.Default.KeyboardArrowUp, "Subir") }
                    IconButton(onClick = { Categorias.mover(c, 1) }) { Icon(Icons.Default.KeyboardArrowDown, "Bajar") }
                    IconButton(onClick = { editando = c }) { Icon(Icons.Default.Edit, "Cambiar") }
                    IconButton(onClick = { borrando = c }) { Icon(Icons.Default.Delete, "Borrar") }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            }
        }
    }

    if (creando) DialogoEditarCategoria(null) { creando = false }
    editando?.let { c -> DialogoEditarCategoria(c) { editando = null } }
    borrando?.let { c ->
        AlertDialog(
            onDismissRequest = { borrando = null },
            title = { Text("¿Borrar «${c.nombre}»?") },
            text = { Text("Las recetas no se borran: solo dejan de estar en esta categoría.") },
            confirmButton = { TextButton(onClick = { Categorias.borrar(c); borrando = null }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { borrando = null }) { Text("Cancelar") } },
        )
    }
}
