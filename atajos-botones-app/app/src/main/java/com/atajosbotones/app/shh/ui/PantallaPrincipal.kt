package com.atajosbotones.app.shh.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.shh.datos.ContactoSilenciado
import com.atajosbotones.app.shh.datos.EstadoModo
import com.atajosbotones.app.shh.datos.Perfil
import com.atajosbotones.app.shh.datos.listaNumeros
import com.atajosbotones.app.shh.logica.ModoSolo
import com.atajosbotones.app.shh.logica.ControlModo
import com.atajosbotones.app.shh.logica.Notificaciones
import com.atajosbotones.app.shh.logica.Permisos
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.launch

@Composable
fun PantallaPrincipal(
    estado: EstadoModo,
    alAnadirContactos: () -> Unit,
    alRevisarPermisos: () -> Unit,
) {
    val contexto = LocalContext.current
    val repo = remember { contexto.repo }
    val ambito = rememberCoroutineScope()
    val perfiles by repo.perfiles.collectAsStateWithLifecycle(initialValue = emptyList())
    val contactos by repo.contactosActuales.collectAsStateWithLifecycle(initialValue = emptyList())
    val perfilActual = perfiles.firstOrNull { it.id == estado.perfilId }
    var solo by remember(estado.perfilId) { mutableStateOf(ModoSolo.activo(contexto, estado.perfilId)) }
    fun cambiarSolo(valor: Boolean) {
        solo = valor
        ModoSolo.poner(contexto, estado.perfilId, valor)
    }

    var revision by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    val faltanPermisos = remember(revision) { !Permisos.basicosConcedidos(contexto) }

    LaunchedEffect(perfiles) { if (perfiles.isEmpty()) repo.asegurarPerfil() }

    var dialogoNuevo by remember { mutableStateOf(false) }
    var dialogoRenombrar by remember { mutableStateOf<Perfil?>(null) }
    var dialogoBorrar by remember { mutableStateOf<Perfil?>(null) }
    var menuPerfil by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
      Column(Modifier.fillMaxSize()) {
        Cabecera("Shh")
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
              Column {
                Text("Modo de concentración", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(perfiles, key = { it.id }) { p ->
                            FilterChip(
                                selected = p.id == estado.perfilId,
                                onClick = { ambito.launch { repo.elegirPerfil(p.id) } },
                                label = { Text(p.nombre) },
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { dialogoNuevo = true },
                                label = { Text("Nuevo") },
                                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuPerfil = true }, enabled = perfilActual != null) {
                            Icon(Icons.Filled.Edit, contentDescription = "Editar modo")
                        }
                        DropdownMenu(expanded = menuPerfil, onDismissRequest = { menuPerfil = false }) {
                            DropdownMenuItem(
                                text = { Text("Cambiar nombre") },
                                onClick = { menuPerfil = false; dialogoRenombrar = perfilActual },
                            )
                            DropdownMenuItem(
                                text = { Text("Eliminar modo") },
                                enabled = perfiles.size > 1,
                                onClick = { menuPerfil = false; dialogoBorrar = perfilActual },
                            )
                        }
                    }
                }
              }
            }

            item {
                TarjetaInterruptor(
                    activo = estado.activo,
                    perfil = perfilActual?.nombre ?: "",
                    numContactos = contactos.size,
                    solo = solo,
                    alCambiar = { activar ->
                        ambito.launch {
                            if (activar) ControlModo.activar(contexto) else ControlModo.desactivar(contexto)
                        }
                    },
                )
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("A quién silencia", style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth().clickable { cambiarSolo(false) }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = !solo, onClick = { cambiarSolo(false) })
                            Text("Silenciar a estos contactos")
                        }
                        Row(Modifier.fillMaxWidth().clickable { cambiarSolo(true) }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = solo, onClick = { cambiarSolo(true) })
                            Text("Silenciar a todos menos a estos")
                        }
                        if (solo) {
                            Text(
                                "Solo suenan las llamadas y los mensajes (WhatsApp, Telegram y SMS) de la lista. El resto, " +
                                    "incluidos números desconocidos y ocultos, entra en silencio y se guarda en la bandeja. " +
                                    "Las notificaciones de otras apps no se tocan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            perfilActual?.let { p -> item { TarjetaModo(p.id, p.nombre, revision) } }

            if (faltanPermisos) {
                item {
                    TarjetaPaso(
                        titulo = "Faltan permisos",
                        descripcion = "Sin el permiso de contactos y el acceso a notificaciones el modo no puede silenciar nada.",
                        concedido = false,
                    ) {
                        OutlinedButton(onClick = alRevisarPermisos) { Text("Revisar") }
                    }
                }
            }

            item {
                Text(
                    if (solo) "Contactos que sí suenan (${contactos.size})" else "Contactos silenciados (${contactos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (contactos.isEmpty()) {
                item {
                    Text(
                        "Todavía no hay contactos en este modo. Pulsa «Añadir contactos» para elegirlos de la agenda.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(contactos, key = { it.id }) { c ->
                    FilaContacto(c, alQuitar = { ambito.launch { repo.quitarContacto(c) } })
                }
            }
        }
      }

        ExtendedFloatingActionButton(
            onClick = alAnadirContactos,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Añadir contactos") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (dialogoNuevo) {
        DialogoTexto(
            titulo = "Nuevo modo",
            inicial = "",
            etiqueta = "Nombre (p. ej. Trabajo, Dormir)",
            confirmar = "Crear",
            alCerrar = { dialogoNuevo = false },
            alConfirmar = { nombre ->
                dialogoNuevo = false
                ambito.launch { repo.crearPerfil(nombre) }
            },
        )
    }
    dialogoRenombrar?.let { p ->
        DialogoTexto(
            titulo = "Cambiar nombre",
            inicial = p.nombre,
            etiqueta = "Nombre del modo",
            confirmar = "Guardar",
            alCerrar = { dialogoRenombrar = null },
            alConfirmar = { nombre ->
                dialogoRenombrar = null
                ambito.launch { repo.renombrarPerfil(p, nombre) }
            },
        )
    }
    dialogoBorrar?.let { p ->
        DialogoConfirmar(
            titulo = "Eliminar «${p.nombre}»",
            texto = "Se borrarán sus contactos, sus horarios y lo que cambia en el móvil. La bandeja no se toca.",
            confirmar = "Eliminar",
            alCerrar = { dialogoBorrar = null },
            alConfirmar = {
                dialogoBorrar = null
                ambito.launch { repo.borrarPerfil(p) }
            },
        )
    }
}

@Composable
private fun TarjetaInterruptor(activo: Boolean, perfil: String, numContactos: Int, solo: Boolean, alCambiar: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { alCambiar(!activo) },
        colors = CardDefaults.cardColors(
            containerColor = if (activo) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (activo) "Activado" else "Desactivado",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (solo) {
                        "Todos en silencio menos ${Notificaciones.textoContactos(numContactos).lowercase()} en «$perfil»"
                    } else {
                        "${Notificaciones.textoContactos(numContactos)} en «$perfil»"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = activo, onCheckedChange = alCambiar, modifier = Modifier.scale(1.5f))
            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
private fun FilaContacto(contacto: ContactoSilenciado, alQuitar: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Person, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(contacto.nombre, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val numeros = contacto.listaNumeros()
                if (numeros.isNotEmpty()) {
                    Text(
                        numeros.joinToString(" · ") { if (it.length > 9) "+$it" else it },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = alQuitar) { Icon(Icons.Filled.Delete, contentDescription = "Quitar ${contacto.nombre}") }
        }
    }
}
