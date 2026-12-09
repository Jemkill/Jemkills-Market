package com.catapult.dexteca.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Recuento
import com.catapult.dexteca.datos.Seccion
import com.catapult.dexteca.descarga.Ajustes
import com.catapult.dexteca.descarga.Control
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Resumen(val secciones: Map<Seccion, Recuento>, val imagenes: Recuento, val ocupado: Long)

/** Qué se descarga, cuánto va y cuánto ocupa. */
@Composable
fun PantallaDescarga(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val a = remember { Almacen.de(ctx) }
    val alcance = rememberCoroutineScope()
    val trabajo by remember { Control.estado(ctx) }.collectAsState(null)
    val v by a.version.collectAsState()
    var elegidas by remember { mutableStateOf(Ajustes.secciones(ctx)) }
    var soloWifi by remember { mutableStateOf(Ajustes.soloWifi(ctx)) }
    var resumen by remember { mutableStateOf<Resumen?>(null) }
    var confirmarBorrar by remember { mutableStateOf(false) }

    // Se refresca al avanzar la descarga y, mientras va, cada pocos segundos (las imágenes no avisan).
    val enMarcha = trabajo?.state == WorkInfo.State.RUNNING || trabajo?.state == WorkInfo.State.ENQUEUED
    LaunchedEffect(v, enMarcha) {
        while (true) {
            resumen = withContext(Dispatchers.IO) {
                Resumen(Seccion.descargables.associateWith { a.recuento(it) }, a.recuentoImagenes(), a.ocupado())
            }
            if (!enMarcha) break
            delay(4_000)
        }
    }

    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Control.empezar(ctx) }
    fun empezar() {
        if (Build.VERSION.SDK_INT >= 33) permiso.launch(Manifest.permission.POST_NOTIFICATIONS) else Control.empezar(ctx)
    }

    Pantalla("Descarga", modifier, icono = Parte.DESCARGA.icono, subtitulo = "WikiDex sin conexión, solo videojuegos") { relleno ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Tarjeta(Modifier.fillMaxWidth()) {
                    val estado = trabajo?.state
                    val texto = trabajo?.progress?.getString("texto")
                    Text(
                        when (estado) {
                            WorkInfo.State.RUNNING -> "Descargando"
                            WorkInfo.State.ENQUEUED -> if (soloWifi) "Esperando a una red Wi-Fi" else "Esperando conexión"
                            WorkInfo.State.SUCCEEDED -> "Descarga terminada"
                            WorkInfo.State.CANCELLED -> "En pausa"
                            WorkInfo.State.FAILED -> "Se ha parado por un error"
                            else -> "Sin empezar"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (estado == WorkInfo.State.RUNNING) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        if (texto != null) Text(texto, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    resumen?.let { r ->
                        val total = r.secciones.filterKeys { it in elegidas }.values
                        val hechas = total.sumOf { it.bajadas }
                        val todas = total.sumOf { it.total }
                        Spacer(Modifier.padding(top = 8.dp))
                        Text("Páginas: $hechas de $todas", fontWeight = FontWeight.SemiBold)
                        Text("Imágenes: ${r.imagenes.bajadas} de ${r.imagenes.total}", fontWeight = FontWeight.SemiBold)
                        Text("Ocupa ${tamano(r.ocupado)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (todas > hechas && estado != WorkInfo.State.RUNNING) {
                            val horas = (todas - hechas) * 1.3 / 3600
                            Text(
                                "Faltan unas ${if (horas < 1) "${(horas * 60).toInt().coerceAtLeast(1)} min" else "%.1f h".format(horas)} " +
                                    "(WikiDex solo deja bajar una página por segundo).",
                                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (enMarcha) {
                            Button(onClick = { Control.parar(ctx) }) {
                                Icon(Icons.Rounded.Pause, null); Spacer(Modifier.width(6.dp)); Text("Pausar")
                            }
                        } else {
                            Button(onClick = { empezar() }, enabled = elegidas.isNotEmpty()) {
                                val hayAlgo = (resumen?.secciones?.values?.sumOf { it.bajadas } ?: 0) > 0
                                Icon(if (hayAlgo) Icons.Rounded.Refresh else Icons.Rounded.Download, null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (hayAlgo) "Seguir / actualizar" else "Descargar")
                            }
                        }
                    }
                }
            }
            item {
                Tarjeta(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Solo con Wi-Fi", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Con todas las imágenes son varios GB.", fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(soloWifi, onCheckedChange = { soloWifi = it; Ajustes.guardarSoloWifi(ctx, it) })
                    }
                }
            }
            item {
                Text(
                    "Qué descargar", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                )
            }
            items(Seccion.descargables) { s ->
                val r = resumen?.secciones?.get(s)
                Tarjeta(
                    Modifier.fillMaxWidth(),
                    relleno = PaddingValues(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                    alPulsar = {
                        elegidas = if (s in elegidas) elegidas - s else elegidas + s
                        Ajustes.guardarSecciones(ctx, elegidas)
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(s in elegidas, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.titulo, fontWeight = FontWeight.SemiBold)
                            Text(s.descripcion, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (r != null && r.total > 0) {
                            Text("${r.bajadas}/${r.total}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { confirmarBorrar = true }, Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Rounded.DeleteForever, null); Spacer(Modifier.width(6.dp)); Text("Borrar todo lo descargado")
                }
            }
            item {
                Text(
                    "El contenido es de WikiDex (wikidex.net) y de sus autores, con licencia CC BY-SA 3.0. " +
                        "Se guarda tal cual, quitando solo lo del anime, el manga, las películas y el JCC.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp),
                )
            }
        }
    }

    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Borrar todo?") },
            text = { Text("Se borran todas las páginas e imágenes descargadas. Para tenerlas otra vez hay que volver a descargarlas.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrar = false
                    Control.parar(ctx)
                    alcance.launch(Dispatchers.IO) { a.borrarTodo() }
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } },
        )
    }
}

private fun tamano(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(b / (1L shl 20).toDouble())
    else -> "${b / 1024} KB"
}
