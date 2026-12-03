package com.atajosbotones.app.shh.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.shh.datos.EventoSilenciado
import com.atajosbotones.app.shh.logica.Apps
import com.atajosbotones.app.shh.logica.Origen
import com.atajosbotones.app.shh.repo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val formatoHora = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("es-ES"))
private val formatoFecha = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("es-ES"))

fun formatearHora(milis: Long): String {
    val fecha = Instant.ofEpochMilli(milis).atZone(ZoneId.systemDefault())
    return if (fecha.toLocalDate() == LocalDate.now()) "hoy, ${fecha.format(formatoHora)}" else fecha.format(formatoFecha)
}

private fun textoOrigen(origen: String) = Origen.de(origen)?.etiqueta ?: origen

private fun botonAbrir(origen: Origen?) = when (origen) {
    Origen.LLAMADA -> "Ver llamadas"
    null -> "Abrir"
    else -> "Abrir en ${origen.etiqueta}"
}

/** Lo silenciado, agrupado por contacto. */
@Composable
fun PantallaBandeja() {
    val contexto = LocalContext.current
    val repo = remember { contexto.repo }
    val ambito = rememberCoroutineScope()
    val eventos by repo.eventos.collectAsStateWithLifecycle(initialValue = emptyList())
    var confirmarVaciar by remember { mutableStateOf(false) }

    // Grupos ordenados por el evento más reciente.
    val grupos = remember(eventos) { eventos.groupBy { it.contacto }.entries.sortedByDescending { e -> e.value.maxOf { it.hora } } }

    Column(Modifier.fillMaxSize()) {
        Cabecera("Bandeja de Shh") {
            if (eventos.isNotEmpty()) TextButton(onClick = { confirmarVaciar = true }) { Text("Vaciar") }
        }
        if (grupos.isEmpty()) {
            Text(
                "Aquí aparecerán los mensajes y llamadas silenciados mientras el modo esté activo.",
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(grupos, key = { it.key }) { (contacto, lista) ->
                TarjetaGrupo(
                    contacto = contacto,
                    eventos = lista,
                    alAbrir = { evento ->
                        if (!Apps.abrirConversacion(contexto, evento)) {
                            Toast.makeText(contexto, "No se encontró la app para abrir la conversación", Toast.LENGTH_SHORT).show()
                        }
                    },
                    alBorrar = { ambito.launch { repo.borrarDeContacto(contacto) } },
                )
            }
        }
    }

    if (confirmarVaciar) {
        DialogoConfirmar(
            titulo = "Vaciar bandeja",
            texto = "Se borrarán todos los mensajes y llamadas guardados.",
            confirmar = "Vaciar",
            alCerrar = { confirmarVaciar = false },
            alConfirmar = {
                confirmarVaciar = false
                ambito.launch { repo.vaciarBandeja() }
            },
        )
    }
}

@Composable
private fun TarjetaGrupo(
    contacto: String,
    eventos: List<EventoSilenciado>,
    alAbrir: (EventoSilenciado) -> Unit,
    alBorrar: () -> Unit,
) {
    val mensajes = eventos.count { it.origen != Origen.LLAMADA.name }
    val llamadas = eventos.size - mensajes
    // El evento más reciente de cada origen, para los botones de abrir.
    val porOrigen = eventos.groupBy { it.origen }.map { (_, l) -> l.maxBy { it.hora } }.sortedByDescending { it.hora }
    var expandido by remember { mutableStateOf(false) }
    val visibles = if (expandido) eventos else eventos.take(3)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(contacto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val partes = buildList {
                        if (mensajes > 0) add(if (mensajes == 1) "1 mensaje" else "$mensajes mensajes")
                        if (llamadas > 0) add(if (llamadas == 1) "1 llamada" else "$llamadas llamadas")
                    }
                    Text(partes.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = alBorrar) { Icon(Icons.Filled.Delete, contentDescription = "Borrar lo de $contacto") }
            }
            Spacer(Modifier.height(8.dp))
            visibles.forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(
                    "${textoOrigen(e.origen)} · ${formatearHora(e.hora)}" +
                        if (e.remitente != contacto && e.remitente.isNotBlank()) " · ${e.remitente}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (e.texto.isNotBlank()) {
                    Text(e.texto, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            if (eventos.size > 3) {
                TextButton(onClick = { expandido = !expandido }) {
                    Text(if (expandido) "Ver menos" else "Ver los ${eventos.size}")
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(porOrigen, key = { it.origen }) { e ->
                    FilledTonalButton(onClick = { alAbrir(e) }) { Text(botonAbrir(Origen.de(e.origen))) }
                }
            }
        }
    }
}
