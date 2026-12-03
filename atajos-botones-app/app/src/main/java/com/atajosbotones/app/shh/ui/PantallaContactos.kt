package com.atajosbotones.app.shh.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.shh.logica.Agenda
import com.atajosbotones.app.shh.logica.Coincidencia
import com.atajosbotones.app.shh.logica.ContactoAgenda
import com.atajosbotones.app.shh.logica.Permisos
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Selector de contactos de la agenda (con búsqueda y selección múltiple). */
@Composable
fun PantallaContactos(perfilId: Long, alVolver: () -> Unit) {
    val contexto = LocalContext.current
    val repo = remember { contexto.repo }
    val ambito = rememberCoroutineScope()

    var concedido by remember { mutableStateOf(Permisos.contactos(contexto)) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido = it }

    var agenda by remember { mutableStateOf<List<ContactoAgenda>?>(null) }
    var seleccion by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(concedido, perfilId) {
        if (!concedido) return@LaunchedEffect
        val leidos = withContext(Dispatchers.IO) { runCatching { Agenda.leer(contexto) }.getOrDefault(emptyList()) }
        val actuales = repo.db.contactos().listaDePerfil(perfilId)
        seleccion = actuales.map { it.claveAgenda }.toSet()
        agenda = leidos
    }

    Column(Modifier.fillMaxSize()) {
        Cabecera("Elegir contactos", alVolver = alVolver)
        if (!concedido) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Para elegir a quién silenciar, la app necesita leer tu agenda. Los contactos no salen del teléfono.")
                Button(onClick = { pedirPermiso.launch(Manifest.permission.READ_CONTACTS) }) { Text("Permitir acceso a contactos") }
            }
        } else if (agenda == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            ListaAgenda(
                lista = agenda.orEmpty(),
                seleccion = seleccion,
                alCambiar = { seleccion = it },
                alCancelar = alVolver,
                alGuardar = { elegidos ->
                    ambito.launch {
                        repo.guardarContactos(perfilId, elegidos)
                        alVolver()
                    }
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.ListaAgenda(
    lista: List<ContactoAgenda>,
    seleccion: Set<String>,
    alCambiar: (Set<String>) -> Unit,
    alCancelar: () -> Unit,
    alGuardar: (List<ContactoAgenda>) -> Unit,
) {
        var busqueda by remember { mutableStateOf("") }
        OutlinedTextField(
            value = busqueda,
            onValueChange = { busqueda = it },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text("Buscar por nombre o número") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        val filtro = Coincidencia.normalizarNombre(busqueda)
        val digitos = Coincidencia.normalizarNumero(busqueda)
        val visibles = remember(lista, filtro, digitos) {
            lista.filter { c ->
                filtro.isEmpty() || Coincidencia.normalizarNombre(c.nombre).contains(filtro) ||
                    (digitos.length >= 3 && c.numeros.any { it.contains(digitos) })
            }
        }
        if (lista.isEmpty()) {
            Text("No hay contactos con número de teléfono en la agenda.", Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.weight(1f)) {
            items(visibles, key = { it.clave }) { c ->
                val marcado = c.clave in seleccion
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { alCambiar(if (marcado) seleccion - c.clave else seleccion + c.clave) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = marcado, onCheckedChange = { alCambiar(if (it) seleccion + c.clave else seleccion - c.clave) })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(c.nombre, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            c.numeros.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider()
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            TextButton(onClick = alCancelar) { Text("Cancelar") }
            Button(onClick = { alGuardar(lista.filter { it.clave in seleccion }) }) {
                Text("Guardar (${lista.count { it.clave in seleccion }})")
            }
        }
}
