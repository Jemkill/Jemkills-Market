package com.atajosbotones.app.shh.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.shh.datos.Horario
import com.atajosbotones.app.shh.datos.Perfil
import com.atajosbotones.app.shh.logica.Permisos
import com.atajosbotones.app.shh.logica.Programador
import com.atajosbotones.app.shh.repo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Programación opcional por horario (AlarmManager, sin internet). */
@Composable
fun PantallaHorarios(alVolver: () -> Unit) {
    val contexto = LocalContext.current
    val repo = remember { contexto.repo }
    val ambito = rememberCoroutineScope()
    val horarios by repo.horarios.collectAsStateWithLifecycle(initialValue = emptyList())
    val perfiles by repo.perfiles.collectAsStateWithLifecycle(initialValue = emptyList())

    var revision by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    val alarmas = remember(revision) { Permisos.alarmasExactas(contexto) }

    fun guardar(h: Horario) {
        ambito.launch { repo.guardarHorario(h) }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Cabecera("Horarios", alVolver = alVolver)
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Al llegar la hora de inicio se activa el perfil elegido; al llegar la de fin se desactiva " +
                            "(solo si lo activó el horario). Si la hora de fin es anterior a la de inicio, termina al día siguiente.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (!alarmas) {
                    item {
                        TarjetaPaso(
                            "Alarmas exactas desactivadas",
                            "Los cambios pueden retrasarse unos minutos. Permite las alarmas exactas para que sean puntuales.",
                            false,
                        ) {
                            OutlinedButton(onClick = { Permisos.abrir(contexto, Permisos.intentsAlarmas(contexto)) }) { Text("Permitir") }
                        }
                    }
                }
                if (horarios.isEmpty()) {
                    item {
                        Text(
                            "No hay horarios. Pulsa «Añadir horario» para crear uno.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(horarios, key = { it.id }) { h ->
                    TarjetaHorario(
                        horario = h,
                        perfiles = perfiles,
                        alCambiar = ::guardar,
                        alBorrar = { ambito.launch { repo.borrarHorario(h) } },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                ambito.launch {
                    val perfilId = repo.estado.first().perfilId
                    // Por defecto: de lunes a viernes, de 22:00 a 7:00.
                    repo.guardarHorario(Horario(perfilId = perfilId, dias = 0b0011111, inicio = 22 * 60, fin = 7 * 60))
                }
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Añadir horario") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
private fun TarjetaHorario(
    horario: Horario,
    perfiles: List<Perfil>,
    alCambiar: (Horario) -> Unit,
    alBorrar: () -> Unit,
) {
    val contexto = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val nombrePerfil = perfiles.firstOrNull { it.id == horario.perfilId }?.nombre ?: "—"

    fun elegirHora(actual: Int, alElegir: (Int) -> Unit) {
        TimePickerDialog(contexto, { _, h, m -> alElegir(h * 60 + m) }, actual / 60, actual % 60, true).show()
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Perfil", style = MaterialTheme.typography.labelMedium)
                    Box {
                        TextButton(onClick = { menu = true }) { Text(nombrePerfil) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            perfiles.forEach { p ->
                                DropdownMenuItem(text = { Text(p.nombre) }, onClick = {
                                    menu = false
                                    alCambiar(horario.copy(perfilId = p.id))
                                })
                            }
                        }
                    }
                }
                Switch(checked = horario.habilitado, onCheckedChange = { alCambiar(horario.copy(habilitado = it)) })
                IconButton(onClick = alBorrar) { Icon(Icons.Filled.Delete, contentDescription = "Borrar horario") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Programador.NOMBRES_DIAS.forEachIndexed { i, nombre ->
                    val marcado = horario.dias and (1 shl i) != 0
                    Box(
                        Modifier
                            .size(36.dp)
                            .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            .background(if (marcado) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                            .clickable { alCambiar(horario.copy(dias = horario.dias xor (1 shl i))) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            nombre,
                            color = if (marcado) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("De", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { elegirHora(horario.inicio) { alCambiar(horario.copy(inicio = it)) } }) {
                    Text("%02d:%02d".format(horario.inicio / 60, horario.inicio % 60))
                }
                Text("a", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { elegirHora(horario.fin) { alCambiar(horario.copy(fin = it)) } }) {
                    Text("%02d:%02d".format(horario.fin / 60, horario.fin % 60))
                }
            }
            Text(Programador.describir(horario), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
