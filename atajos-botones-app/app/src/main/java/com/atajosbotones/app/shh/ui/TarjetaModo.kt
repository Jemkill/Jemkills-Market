package com.atajosbotones.app.shh.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.lanzadera.Apps
import com.atajosbotones.app.lanzadera.Elemento
import com.atajosbotones.app.lanzadera.Escritorio
import com.atajosbotones.app.lanzadera.OcultasActivity
import com.atajosbotones.app.logica.Modos
import com.atajosbotones.app.profundidad.Galeria
import com.atajosbotones.app.profundidad.GaleriaActivity
import com.atajosbotones.app.profundidad.Profundidad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Que { PAGINAS, CAJON, BLOQUEO }

/** Lo que cambia en el móvil mientras el modo está encendido: páginas de inicio, cajón y pantalla de bloqueo. */
@Composable
fun TarjetaModo(modo: Long, nombre: String, revision: Int) {
    val c = LocalContext.current
    var cambio by remember { mutableIntStateOf(0) }
    var abierto by remember { mutableStateOf<Que?>(null) }
    val paginas = remember(modo, revision, cambio) { Modos.paginas(c, modo) }
    val cajon = remember(modo, revision, cambio) { Modos.cajon(c, modo) }
    val apps = remember(modo, revision, cambio) { Modos.apps(c, modo) }
    val bloqueo = remember(modo, revision, cambio) { Modos.bloqueo(c, modo) }
    fun elegirApps() = c.startActivity(OcultasActivity.paraModo(c, modo, nombre))

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Qué cambia en el móvil", style = MaterialTheme.typography.titleMedium)
            Text(
                "Mientras el modo está encendido. Al apagarlo, todo vuelve a como estaba.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Fila(
                "Pantalla de inicio",
                when {
                    paginas == null -> "Sin cambios"
                    paginas.size == 1 -> "Solo la página ${paginas.first() + 1}"
                    else -> "Solo las páginas ${paginas.sorted().joinToString(", ") { "${it + 1}" }}"
                },
            ) { abierto = Que.PAGINAS }
            Fila(
                "Cajón de aplicaciones",
                when {
                    cajon == Modos.Cajon.TODAS -> "Sin cambios"
                    apps.isEmpty() -> "Falta elegir las apps"
                    cajon == Modos.Cajon.SOLO -> "Solo ${contar(apps.size)}"
                    else -> "Sin ${contar(apps.size)}"
                },
            ) { abierto = Que.CAJON }
            Fila(
                "Pantalla de bloqueo",
                when {
                    bloqueo == null -> "Sin cambios"
                    !Profundidad.encendida(c) -> "Elegida, pero la pantalla de bloqueo de Catapult está apagada"
                    else -> "Una propia de este modo"
                },
            ) { abierto = Que.BLOQUEO }
        }
    }

    when (abierto) {
        Que.PAGINAS -> DialogoPaginas(modo, paginas) { abierto = null; cambio++ }
        Que.CAJON -> AlertDialog(
            onDismissRequest = { abierto = null },
            title = { Text("Cajón de aplicaciones") },
            text = {
                Column {
                    Modos.Cajon.entries.forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                Modos.ponerCajon(c, modo, m)
                                cambio++
                                abierto = null
                                if (m != Modos.Cajon.TODAS) elegirApps()
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = m == cajon, onClick = null, modifier = Modifier.padding(12.dp))
                            Text(m.texto)
                        }
                    }
                    Text(
                        "El Buscador sigue encontrando todas las apps.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { abierto = null }) { Text("Cancelar") } },
        )
        Que.BLOQUEO -> DialogoBloqueo(modo, bloqueo) { abierto = null; cambio++ }
        null -> Unit
    }
}

private fun contar(n: Int) = if (n == 1) "1 app" else "$n apps"

@Composable
private fun Fila(titulo: String, valor: String, alTocar: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = alTocar).padding(vertical = 10.dp)) {
        Text(titulo, style = MaterialTheme.typography.bodyLarge)
        Text(valor, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** Lo que hay en una página, para reconocerla: sus primeras apps y cuántos widgets y carpetas. */
private fun resumen(c: Context, pagina: Int): String {
    val piezas = Escritorio.inicio(c, pagina).map { it.e }
    if (piezas.isEmpty()) return "Vacía"
    val apps = piezas.filterIsInstance<Elemento.App>()
    val carpetas = piezas.count { it is Elemento.Carpeta }
    val widgets = piezas.count { it.esWidget }
    val partes = apps.take(3).map { Apps.etiqueta(it.cn) }.toMutableList()
    if (apps.size > 3) partes += if (apps.size == 4) "1 app más" else "${apps.size - 3} apps más"
    if (carpetas > 0) partes += if (carpetas == 1) "1 carpeta" else "$carpetas carpetas"
    if (widgets > 0) partes += if (widgets == 1) "1 widget" else "$widgets widgets"
    return partes.joinToString(", ")
}

@Composable
private fun DialogoPaginas(modo: Long, actuales: Set<Int>?, alCerrar: () -> Unit) {
    val c = LocalContext.current
    val textos = remember { (0 until Escritorio.paginas(c)).map { resumen(c, it) } }
    var elegidas by remember { mutableStateOf(actuales ?: textos.indices.toSet()) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Páginas que se ven") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                textos.forEachIndexed { i, t ->
                    Row(
                        Modifier.fillMaxWidth().clickable { elegidas = if (i in elegidas) elegidas - i else elegidas + i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = i in elegidas, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Column {
                            Text("Página ${i + 1}")
                            Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text(
                    "Para una página solo de este modo, créala en la pantalla de inicio (mantén pulsado un hueco › Editar pantalla " +
                        "de inicio › Página) y en Opciones › «Cuándo se ve» elige este modo.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = elegidas.isNotEmpty(),
                onClick = {
                    Modos.ponerPaginas(c, modo, elegidas.takeIf { it.size < textos.size })
                    alCerrar()
                },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoBloqueo(modo: Long, actual: String?, alCerrar: () -> Unit) {
    val c = LocalContext.current
    val ids = remember { Galeria.lista(c).filter { Profundidad.fondo(c, it).exists() } }
    fun elegir(id: String?) {
        Modos.ponerBloqueo(c, modo, id)
        alCerrar()
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Pantalla de bloqueo") },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().clickable { elegir(null) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = actual == null, onClick = null, modifier = Modifier.padding(12.dp))
                    Text("Sin cambios")
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                    items(ids, key = { it }) { id -> Miniatura(id, id == actual) { elegir(id) } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                c.startActivity(Intent(c, GaleriaActivity::class.java))
                alCerrar()
            }) { Text("Crear o editar") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun Miniatura(id: String, elegida: Boolean, alTocar: () -> Unit) {
    val c = LocalContext.current
    val foto by produceState<ImageBitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(Profundidad.fondo(c, id).path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
        }
    }
    val forma = RoundedCornerShape(14.dp)
    val m = Modifier.width(96.dp).height(200.dp).clip(forma)
        .border(3.dp, if (elegida) MaterialTheme.colorScheme.primary else Color.Transparent, forma)
        .clickable(onClick = alTocar)
    foto?.let { Image(it, contentDescription = "Pantalla de bloqueo", contentScale = ContentScale.Crop, modifier = m) }
}
