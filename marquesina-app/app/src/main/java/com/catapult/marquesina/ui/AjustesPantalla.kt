package com.catapult.marquesina.ui

import android.os.Build
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.EstiloMapa
import com.catapult.marquesina.datos.ModoTema
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Repositorio
import com.catapult.marquesina.widget.WidgetFavoritos
import kotlinx.coroutines.launch

private val coloresPropios = listOf(
    0xFF00796B, 0xFF1565C0, 0xFF6A1B9A, 0xFFC62828, 0xFFEF6C00, 0xFF2E7D32, 0xFFAD1457, 0xFF37474F, 0xFF4E342E, 0xFF00838F,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AjustesPantalla(nav: Navegador, ajustes: Ajustes) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    var descargando by remember { mutableStateOf(false) }
    fun guardar(a: Ajustes, widget: Boolean = false) = alcance.launch {
        Preferencias.guardarAjustes(context, a)
        if (widget) WidgetFavoritos.actualizarAhora(context)
    }

    Pantalla("Ajustes", nav = nav) { m ->
        LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Titulo("Apariencia") }
            item {
                Bloque {
                    Text("Tema", style = MaterialTheme.typography.titleSmall)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        val opciones = listOf(ModoTema.SISTEMA to "Sistema", ModoTema.CLARO to "Claro", ModoTema.OSCURO to "Oscuro")
                        opciones.forEachIndexed { i, (modo, texto) ->
                            SegmentedButton(
                                selected = ajustes.tema == modo,
                                onClick = { guardar(ajustes.copy(tema = modo)) },
                                shape = SegmentedButtonDefaults.itemShape(i, opciones.size),
                            ) { Text(texto) }
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) item {
                Interruptor("Colores del fondo de pantalla (Material You)", "Toma los colores de tu fondo de pantalla",
                    ajustes.colorDinamico) { guardar(ajustes.copy(colorDinamico = it)) }
            }
            if (!ajustes.colorDinamico || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) item {
                Bloque {
                    Text("Color principal", style = MaterialTheme.typography.titleSmall)
                    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        coloresPropios.forEach { c ->
                            val sel = ajustes.colorPropio == c
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(Color(c))
                                    .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable { guardar(ajustes.copy(colorPropio = c)) },
                                contentAlignment = Alignment.Center,
                            ) { if (sel) Icon(Icons.Rounded.Check, null, tint = Color.White) }
                        }
                    }
                }
            }
            item {
                Interruptor("Negro puro en modo oscuro", "Ahorra batería en pantallas OLED", ajustes.negroPuro) {
                    guardar(ajustes.copy(negroPuro = it))
                }
            }

            item {
                Elegir("Estilo del mapa", EstiloMapa.entries, ajustes.estiloMapa, { it.nombre },
                    detalle = "«Según el tema» usa el oscuro cuando la app está en modo oscuro") {
                    guardar(ajustes.copy(estiloMapa = it))
                }
            }

            item { Titulo("Tiempos") }
            item {
                Elegir("Actualizar dentro de la app cada", listOf(10, 15, 20, 30, 60), ajustes.refrescoApp, { "$it s" }) {
                    guardar(ajustes.copy(refrescoApp = it))
                }
            }
            item {
                Interruptor("Mostrar el segundo autobús", "Además del próximo, el siguiente de cada línea", ajustes.segundaLlegada) {
                    guardar(ajustes.copy(segundaLlegada = it), widget = true)
                }
            }
            item {
                Interruptor("Mostrar la hora de llegada", "Por ejemplo «14:32» debajo de los minutos", ajustes.horaLlegada) {
                    guardar(ajustes.copy(horaLlegada = it))
                }
            }

            item { Titulo("Widget") }
            item {
                Elegir("Actualizar el widget cada", listOf(1, 2, 5, 10, 15), ajustes.intervaloWidget, { "$it min" },
                    "Solo con la pantalla encendida. Android puede retrasarlo un poco para ahorrar batería.") {
                    guardar(ajustes.copy(intervaloWidget = it), widget = true)
                }
            }
            item {
                Elegir("Líneas por parada en el widget", listOf(2, 3, 4, 6, 8), ajustes.lineasPorParadaWidget, { "$it" }) {
                    guardar(ajustes.copy(lineasPorParadaWidget = it), widget = true)
                }
            }

            item { Titulo("Transbordos") }
            item {
                Elegir("Tiempo de transbordo gratis", listOf(45, 60, 75, 90), ajustes.minutosTransbordo, { "$it min" },
                    "Desde que pagas el primer billete.") {
                    guardar(ajustes.copy(minutosTransbordo = it), widget = true)
                }
            }
            item {
                Elegir("Andar como mucho para cambiar de parada", listOf(0, 150, 250, 400, 600), ajustes.metrosTransbordo,
                    { if (it == 0) "Misma parada" else "$it m" }) {
                    guardar(ajustes.copy(metrosTransbordo = it))
                }
            }

            item { Titulo("Datos") }
            item {
                Bloque {
                    Text("Paradas y recorridos", style = MaterialTheme.typography.titleSmall)
                    val red = Repositorio.datos.value
                    Text(
                        red?.let { "${it.paradas.size} paradas y ${it.lineas.size} líneas, descargadas el ${fechaCorta(it.actualizado)}. Se renuevan solas cada 3 días." }
                            ?: "Todavía no se han descargado.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            descargando = true
                            alcance.launch { Repositorio.cargar(context, forzar = true); descargando = false }
                        },
                        enabled = !descargando,
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text(if (descargando) "Descargando…" else "Descargar de nuevo") }
                }
            }
            item {
                Text(
                    "App no oficial. Datos abiertos del Ayuntamiento de Santander (datos.santander.es). " +
                        "Mapas de OpenFreeMap y OpenMapTiles con datos © colaboradores de OpenStreetMap. Versión ${com.catapult.marquesina.BuildConfig.VERSION_NAME}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }
        }
    }
}

private fun fechaCorta(ms: Long): String =
    java.time.format.DateTimeFormatter.ofPattern("d/M/yyyy HH:mm")
        .format(java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()))

@Composable
private fun Titulo(texto: String) {
    Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun Bloque(contenido: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { contenido() }
    }
}

@Composable
private fun Interruptor(titulo: String, detalle: String, valor: Boolean, cambiar: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        ListItem(
            headlineContent = { Text(titulo) },
            supportingContent = { Text(detalle) },
            trailingContent = { Switch(checked = valor, onCheckedChange = cambiar) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { cambiar(!valor) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Elegir(
    titulo: String,
    opciones: List<T>,
    actual: T,
    texto: (T) -> String,
    detalle: String? = null,
    elegir: (T) -> Unit,
) {
    Bloque {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        if (detalle != null) {
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            opciones.forEach { o ->
                FilterChip(selected = o == actual, onClick = { elegir(o) }, label = { Text(texto(o)) })
            }
        }
    }
}
