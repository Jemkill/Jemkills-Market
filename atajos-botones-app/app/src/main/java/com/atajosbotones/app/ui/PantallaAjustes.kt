package com.atajosbotones.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.BuildConfig
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Ajustes
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.servicio.TileAtajo
import com.atajosbotones.app.logica.RegistroErrores
import com.atajosbotones.app.logica.Vigilante
import androidx.compose.ui.text.font.FontFamily
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PantallaAjustes() {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    val ajustes by app.preferencias.ajustes.collectAsStateWithLifecycle(initialValue = null)
    val mapeos by app.repo.mapeos.collectAsStateWithLifecycle(initialValue = emptyList())
    var eligiendoTile by remember { mutableStateOf<Int?>(null) }
    val a = ajustes ?: return

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall)

        FilaInterruptor(
            "Pausar todos los atajos",
            "Los botones de volumen vuelven a funcionar como siempre.",
            a.pausado,
        ) { valor -> alcance.launch { app.preferencias.pausar(valor) } }

        FilaInterruptor(
            "Mantener Clic Clac activo",
            "Muestra una notificación fija para que HyperOS no cierre la app y no se pare el servicio de " +
                "accesibilidad. Puedes ocultarla (mantenla pulsada › desactivar «Clic Clac activo») y sigue funcionando.",
            a.mantenerActivo,
        ) { valor -> alcance.launch { app.preferencias.mantenerActivo(valor) } }

        TituloSeccion("Tiempos")
        DeslizadorMs(
            titulo = "Tiempo entre pulsaciones",
            detalle = "Cuánto espera a la siguiente pulsación de una doble, triple o secuencia. Más corto = el " +
                "volumen normal responde antes; más largo = más fácil hacer la secuencia.",
            valor = a.ventanaMs,
            rango = 200f..800f,
        ) { ms -> alcance.launch { app.preferencias.fijarVentana(ms) } }
        DeslizadorMs(
            titulo = "Duración de «mantener»",
            detalle = "Cuánto hay que mantener un botón para que cuente como pulsación larga.",
            valor = a.largaMs,
            rango = 400f..1500f,
        ) { ms -> alcance.launch { app.preferencias.fijarLarga(ms) } }
        TextButton(onClick = {
            alcance.launch {
                app.preferencias.fijarVentana(Ajustes.VENTANA_DEFECTO)
                app.preferencias.fijarLarga(Ajustes.LARGA_DEFECTO)
            }
        }) { Text("Restablecer tiempos") }

        TituloSeccion("Ajustes rápidos")
        TextoSecundario(
            "Despliega el panel de Ajustes rápidos, toca el lápiz (editar) y arrastra «Atajo 1», «Atajo 2» o " +
                "«Atajo 3» al panel. Aquí eliges qué atajo ejecuta cada uno.",
        )
        repeat(Ajustes.NUM_TILES) { i ->
            val asignado = a.tiles[i]?.let { id -> mapeos.firstOrNull { it.id == id } }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Atajo ${i + 1}")
                    TextoSecundario(asignado?.nombre ?: "Sin asignar")
                }
                OutlinedButton(onClick = { eligiendoTile = i }) { Text("Cambiar") }
            }
        }

        TituloSeccion("Widget")
        TextoSecundario(
            "Mantén pulsado un hueco de la pantalla de inicio › Widgets › «Clic Clac». Al colocarlo, " +
                "eliges qué atajo ejecuta. Puedes poner varios, uno por atajo.",
        )

        TituloSeccion("Si el servicio se para solo")
        TextoSecundario(
            "Clic Clac comprueba cada 15 minutos que el servicio sigue funcionando y, si no, te avisa con una " +
                "notificación. Opcional y avanzado: si concedes una vez por ADB el permiso de ajustes seguros, se " +
                "reactiva sola sin avisarte:",
        )
        Text(
            "adb shell pm grant ${contexto.packageName} android.permission.WRITE_SECURE_SETTINGS",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        TextoSecundario(
            if (Vigilante.puedeReactivarSola(contexto)) "✔ Concedido: se reactiva sola." else "No concedido (no es obligatorio).",
        )
        var error by remember { mutableStateOf(RegistroErrores.ultimo(contexto)) }
        error?.let { (cuando, fatal, traza) ->
            TituloSeccion("Último error registrado")
            TextoSecundario(
                (if (fatal) "Cerró la app el " else "Error controlado el ") +
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(cuando)) +
                    ". Si se repite, copia este texto y envíaselo a quien te ayude con la app.",
            )
            Text(traza.lineSequence().take(8).joinToString("\n"), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            TextButton(onClick = {
                RegistroErrores.borrar(contexto)
                error = null
            }) { Text("Borrar") }
        }

        TituloSeccion("Privacidad")
        TextoSecundario(
            "La app no tiene permiso de Internet. Los atajos se guardan solo en este móvil y no se " +
                "incluyen en copias de seguridad.",
        )
        TextoSecundario("Versión ${BuildConfig.VERSION_NAME}")
    }

    eligiendoTile?.let { indice ->
        val opciones: List<Mapeo?> = listOf<Mapeo?>(null) + mapeos
        DialogoOpciones(
            titulo = "Atajo ${indice + 1} de Ajustes rápidos",
            opciones = opciones,
            texto = { it?.nombre ?: "Sin asignar" },
            alElegir = { m ->
                eligiendoTile = null
                alcance.launch {
                    app.preferencias.asignarTile(indice, m?.id)
                    TileAtajo.refrescar(contexto)
                }
            },
            alCerrar = { eligiendoTile = null },
        )
    }
}

@Composable
private fun DeslizadorMs(titulo: String, detalle: String, valor: Int, rango: ClosedFloatingPointRange<Float>, alFijar: (Int) -> Unit) {
    var local by remember(valor) { mutableFloatStateOf(valor.toFloat()) }
    Column {
        Text("$titulo: ${local.roundToInt()} ms")
        TextoSecundario(detalle)
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { alFijar((local / 50f).roundToInt() * 50) },
            valueRange = rango,
        )
    }
}
