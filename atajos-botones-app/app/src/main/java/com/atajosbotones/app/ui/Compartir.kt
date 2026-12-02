package com.atajosbotones.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.app
import com.atajosbotones.app.logica.Compartir
import kotlinx.coroutines.launch

/** Reúne lo elegido (y lo que llaman sus pasos) y abre el menú «Compartir» de Android. */
fun compartirElementos(contexto: Context, atajos: Set<Long>, rutinas: Set<Long>, titulo: String) {
    val app = contexto.app
    app.alcance.launch {
        val paquete = Compartir.reunir(app, atajos, rutinas)
        if (paquete.vacio) return@launch
        try {
            Compartir.enviar(contexto, paquete, titulo)
        } catch (_: Exception) {
            Toast.makeText(contexto, "No se pudo preparar el archivo para compartir.", Toast.LENGTH_LONG).show()
        }
    }
}

/** Botón de compartir para la barra superior de los editores. */
@Composable
fun BotonCompartir(alPulsar: () -> Unit) {
    IconButton(onClick = alPulsar) { Icon(Icons.Filled.Share, contentDescription = "Compartir") }
}

/** Elegir varios atajos y rutinas y enviarlos juntos en un solo archivo. */
@Composable
fun DialogoCompartir(alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    val app = contexto.app
    val mapeos by app.repo.mapeos.collectAsStateWithLifecycle(initialValue = emptyList())
    val rutinas by app.repo.rutinas.collectAsStateWithLifecycle(initialValue = emptyList())
    var atajosElegidos by remember { mutableStateOf(emptySet<Long>()) }
    var rutinasElegidas by remember { mutableStateOf(emptySet<Long>()) }
    val total = atajosElegidos.size + rutinasElegidas.size

    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Compartir") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                item {
                    TextoSecundario(
                        "Se envía un archivo que la otra persona abre con Clic Clac. No se incluyen tus ubicaciones, " +
                            "tu Wi-Fi ni tus dispositivos Bluetooth: elegirá los suyos.",
                    )
                }
                if (mapeos.isEmpty() && rutinas.isEmpty()) {
                    item { Text("Todavía no tienes atajos ni rutinas.", Modifier.padding(top = 12.dp)) }
                }
                if (mapeos.isNotEmpty()) item { TituloSeccion("Atajos") }
                items(mapeos, key = { "a${it.id}" }) { m ->
                    FilaMarcar(m.nombre, m.id in atajosElegidos) { si ->
                        atajosElegidos = if (si) atajosElegidos + m.id else atajosElegidos - m.id
                    }
                }
                if (rutinas.isNotEmpty()) item { TituloSeccion("Rutinas") }
                items(rutinas, key = { "r${it.id}" }) { r ->
                    FilaMarcar(r.nombre, r.id in rutinasElegidas) { si ->
                        rutinasElegidas = if (si) rutinasElegidas + r.id else rutinasElegidas - r.id
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = total > 0, onClick = {
                val titulo = if (total == 1) {
                    mapeos.firstOrNull { it.id in atajosElegidos }?.nombre
                        ?: rutinas.firstOrNull { it.id in rutinasElegidas }?.nombre ?: "Clic Clac"
                } else {
                    "Clic Clac"
                }
                compartirElementos(contexto, atajosElegidos, rutinasElegidas, titulo)
                alCerrar()
            }) { Text(if (total > 0) "Compartir ($total)" else "Compartir") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun FilaMarcar(texto: String, marcado: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { alCambiar(!marcado) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = marcado, onCheckedChange = alCambiar)
        Column(Modifier.weight(1f)) { Text(texto, style = MaterialTheme.typography.bodyLarge) }
    }
}
