package com.atajosbotones.app.auriculares

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.tema.EditorPaleta
import com.atajosbotones.app.tema.Paleta
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlin.math.roundToInt

@Composable
private fun VistaWidget(estado: EstadoAirPods?, paleta: Paleta, antiguo: Boolean = false) {
    val bmp = remember(estado, paleta, antiguo) { DibujoAirPods.dibujar(900, 400, estado, paleta, antiguo) }
    Image(
        bmp.asImageBitmap(),
        contentDescription = estado?.let { Auriculares.resumen(it) } ?: "Sin datos",
        modifier = Modifier.fillMaxWidth().aspectRatio(900f / 400f),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaAuriculares() {
    val contexto = LocalContext.current
    val alVolver = rememberAlVolver()
    var a by remember(alVolver) { mutableStateOf(PrefsAuriculares.leer(contexto)) }
    val estado by Auriculares.estado.collectAsStateWithLifecycle()
    val conectados by Auriculares.conectadosFlujo.collectAsStateWithLifecycle()
    var permiso by remember(alVolver) { mutableStateOf(Auriculares.tienePermiso(contexto)) }
    var editandoColores by remember { mutableStateOf(false) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permiso = it
        Auriculares.alCambiarAjustes(contexto)
    }

    fun guardar(nuevo: AjustesAuriculares) {
        a = nuevo
        PrefsAuriculares.guardar(contexto, nuevo)
        Auriculares.alCambiarAjustes(contexto)
    }

    if (editandoColores) {
        val ejemplo = estado ?: EstadoAirPods("AirPods Pro 2", 80, 75, 60, false, false, true, false, false, 0, 0)
        EditorPaleta(
            titulo = "Colores del widget",
            paletaInicial = a.paletaWidget,
            vistaPrevia = { VistaWidget(ejemplo, it) },
            onGuardar = {
                guardar(a.copy(paletaWidget = it))
                editandoColores = false
            },
            onCancelar = { editandoColores = false },
            nombreAcento = "Anillos",
        )
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("AirPods") {
            val antiguo = estado == null || (!conectados && System.currentTimeMillis() - (estado?.hora ?: 0) > 120_000)
            VistaWidget(estado, a.paletaWidget, antiguo)
            Text(
                when {
                    !permiso -> "Falta el permiso de dispositivos cercanos."
                    conectados && estado != null -> "${estado?.modelo} conectados."
                    conectados -> "Conectados. Esperando el primer dato de batería…"
                    estado != null -> "No conectados. Último dato: ${hace(estado!!.hora)}."
                    else -> "Abre el estuche cerca del móvil para ver la batería."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!permiso) {
                Button(onClick = {
                    pedirPermiso.launch(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Manifest.permission.BLUETOOTH_SCAN
                        else Manifest.permission.ACCESS_FINE_LOCATION,
                    )
                }) { Text("Permitir «Dispositivos cercanos»") }
            }
            Interruptor("Leer la batería de los AirPods", a.activo) { guardar(a.copy(activo = it)) }
        }

        Tarjeta("Widget") {
            TextoSecundario(
                "Mantén pulsada la pantalla de inicio › Widgets › Catapult › «Batería AirPods». " +
                    "Al tocarlo se abre esta pantalla.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val gestor = AppWidgetManager.getInstance(contexto)
                if (gestor?.isRequestPinAppWidgetSupported == true) {
                    Button(onClick = {
                        gestor.requestPinAppWidget(ComponentName(contexto, WidgetAuriculares::class.java), null, null)
                    }) { Text("Añadir a inicio") }
                }
                OutlinedButton(onClick = { editandoColores = true }) { Text("Colores") }
            }
        }

        Tarjeta("Avisos") {
            Interruptor("Notificación con la batería mientras están conectados", a.notificacionFija) {
                guardar(a.copy(notificacionFija = it))
            }
            Interruptor("Ventana al abrir el estuche cerca del móvil", a.avisoEstuche) { guardar(a.copy(avisoEstuche = it)) }
            Interruptor("Aviso de batería baja (20 %)", a.avisoBateriaBaja) { guardar(a.copy(avisoBateriaBaja = it)) }
            Interruptor("Pausar la música al quitarte un auricular", a.pausaOreja) { guardar(a.copy(pausaOreja = it)) }
            TextoSecundario("Si vuelves a ponértelo en menos de 5 minutos, la música sigue.")
        }

        Tarjeta("Ecualizador") {
            Interruptor("Usar el ecualizador con los AirPods", a.ecualizador) { guardar(a.copy(ecualizador = it)) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ecualizador.PREAJUSTES.forEach { (nombre, valores) ->
                    FilterChip(
                        selected = a.preajuste == nombre,
                        onClick = { guardar(a.copy(preajuste = nombre, ganancias = valores)) },
                        label = { Text(nombre) },
                    )
                }
            }
            a.ganancias.forEachIndexed { i, g ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Ecualizador.ETIQUETAS[i], Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = g,
                        onValueChange = { v ->
                            val nuevas = a.ganancias.toMutableList().also { it[i] = (v * 2).roundToInt() / 2f }
                            a = a.copy(ganancias = nuevas, preajuste = "Personalizado")
                        },
                        onValueChangeFinished = { guardar(a) },
                        valueRange = -Ecualizador.MAX_DB..Ecualizador.MAX_DB,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        (if (g > 0) "+" else "") + "%.1f".format(g),
                        Modifier.width(44.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            TextoSecundario(
                "Solo se aplica con los AirPods conectados. Afecta a todo el sonido si HyperOS lo permite; si no, a las " +
                    "apps que lo anuncian (Spotify, YouTube Music…). HyperOS también trae su propio ecualizador en " +
                    "Ajustes › Sonido y vibración › Efectos de sonido: mejor no usar los dos a la vez.",
            )
            if (Ecualizador.globalFunciona == false) {
                Text(
                    "Este móvil no deja ecualizar todo el sonido: solo funcionará en las apps que lo anuncian.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Tarjeta("Lo que no se puede") {
            TextoSecundario(
                "Cambiar entre cancelación de ruido y modo ambiente, renombrarlos o cambiar los gestos usa un protocolo " +
                    "privado de Apple que Android no deja abrir sin root. Se sigue haciendo con la pulsación larga.",
            )
            TextoSecundario("La batería llega en pasos del 10 %, como la manda el propio auricular.")
        }

        val d by Auriculares.diagnostico.collectAsStateWithLifecycle()
        Tarjeta("Diagnóstico") {
            TextoSecundario(
                "Anuncios de Apple recibidos: ${d.anunciosApple} · de AirPods: ${d.anunciosAirPods}" +
                    (d.ultimoRssi?.let { " · cobertura $it dBm" } ?: ""),
            )
            TextoSecundario(if (d.hora == 0L) "Todavía no ha llegado ninguno de AirPods." else "Último: ${hace(d.hora)}.")
            d.ultimoCrudo?.let {
                Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            if (d.ultimosApple.isNotEmpty()) {
                TextoSecundario("Últimos anuncios de Apple (los más cercanos primero):")
                d.ultimosApple.forEach {
                    Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Interruptor(texto: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f))
        Switch(checked = valor, onCheckedChange = alCambiar)
    }
}

private fun hace(hora: Long): String {
    val min = ((System.currentTimeMillis() - hora) / 60_000).toInt()
    return when {
        min < 1 -> "ahora mismo"
        min < 60 -> "hace $min min"
        min < 24 * 60 -> "hace ${min / 60} h"
        else -> "hace ${min / (24 * 60)} días"
    }
}
