package com.catapult.cucharon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.datos.Categorias
import com.catapult.cucharon.datos.Receta
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaEditar(id: String?) {
    val original = id?.let { Almacen.receta(it) }
    var titulo by rememberSaveable { mutableStateOf(original?.titulo.orEmpty()) }
    var raciones by rememberSaveable { mutableStateOf(original?.raciones.orEmpty()) }
    var tiempo by rememberSaveable { mutableStateOf(original?.tiempo.orEmpty()) }
    var ingredientes by rememberSaveable { mutableStateOf(original?.ingredientes.orEmpty().joinToString("\n")) }
    var pasos by rememberSaveable { mutableStateOf(original?.pasos.orEmpty().joinToString("\n")) }
    var notas by rememberSaveable { mutableStateOf(original?.notas.orEmpty()) }
    var categorias by rememberSaveable { mutableStateOf(original?.categorias.orEmpty()) }
    var eligiendo by remember { mutableStateOf(false) }

    fun lineas(s: String) = s.lines().map { it.trim() }.filter { it.isNotEmpty() }

    fun guardar() {
        val base = original ?: Receta(id = UUID.randomUUID().toString(), titulo = "", plataforma = "A mano")
        val receta = base.copy(
            titulo = titulo.trim().ifBlank { "Receta sin título" }, raciones = raciones.trim(), tiempo = tiempo.trim(),
            ingredientes = lineas(ingredientes), pasos = lineas(pasos), notas = notas.trim(), categorias = categorias,
        )
        Almacen.guardar(receta)
        if (original == null) Navegacion.sustituir(Destino.Ver(receta.id)) else Navegacion.atras()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) "Nueva receta" else "Editar") },
                navigationIcon = { IconButton(onClick = { Navegacion.atras() }) { Icon(Icons.Default.Close, "Cancelar") } },
                actions = { TextButton(onClick = ::guardar) { Text("Guardar") } },
            )
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).imePadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(titulo, { titulo = it }, Modifier.fillMaxWidth(), label = { Text("Título") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(raciones, { raciones = it }, Modifier.weight(1f), label = { Text("Raciones") }, singleLine = true)
                OutlinedTextField(tiempo, { tiempo = it }, Modifier.weight(1f), label = { Text("Tiempo") }, singleLine = true)
            }
            OutlinedButton(onClick = { eligiendo = true }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (categorias.isEmpty()) "Elegir categorías"
                    else categorias.joinToString("  ") { Categorias.etiqueta(it) },
                )
            }
            OutlinedTextField(
                ingredientes, { ingredientes = it }, Modifier.fillMaxWidth(), minLines = 5,
                label = { Text("Ingredientes") }, supportingText = { Text("Uno por línea") },
            )
            OutlinedTextField(
                pasos, { pasos = it }, Modifier.fillMaxWidth(), minLines = 5,
                label = { Text("Pasos") }, supportingText = { Text("Un paso por línea") },
            )
            OutlinedTextField(notas, { notas = it }, Modifier.fillMaxWidth(), minLines = 2, label = { Text("Notas") })
            Text(
                "Consejo: si la receta ha salido mal, en la receta tienes «Copiar para Claude».",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(32.dp))
        }
    }

    if (eligiendo) {
        DialogoCategorias(
            seleccion = categorias,
            onAceptar = { categorias = it; eligiendo = false },
            onCerrar = { eligiendo = false },
        )
    }
}
