package com.atajosbotones.app.auriculares

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlin.math.roundToInt

@Composable
fun PantallaAuriculares() {
    val contexto = LocalContext.current
    val alVolver = rememberAlVolver()
    var a by remember(alVolver) { mutableStateOf(PrefsAuriculares.leer(contexto)) }
    val conectados by Auriculares.conectadosFlujo.collectAsStateWithLifecycle()

    fun guardar(nuevo: AjustesAuriculares) {
        a = nuevo
        PrefsAuriculares.guardar(contexto, nuevo)
        Auriculares.alCambiarAjustes(contexto)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Ecualizador") {
            Text(
                if (conectados) "AirPods conectados." else "AirPods no conectados: el ecualizador se aplica al conectarlos.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Usar el ecualizador con los AirPods", Modifier.weight(1f))
                Switch(checked = a.ecualizador, onCheckedChange = { guardar(a.copy(ecualizador = it)) })
            }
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
                "La batería, la ventana al abrir el estuche y la pausa al quitarte un auricular necesitan datos que " +
                    "los AirPods solo mandan a dispositivos de Apple: en este móvil no llegan, ni por Bluetooth ni por " +
                    "la conexión de llamadas. Sin root no hay forma de leerlos.",
            )
            TextoSecundario(
                "Cambiar entre cancelación de ruido y modo ambiente, renombrarlos o cambiar los gestos usa un protocolo " +
                    "privado de Apple que Android no deja abrir sin root. Se sigue haciendo con la pulsación larga.",
            )
        }
    }
}
