package com.catapult.radar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.catapult.radar.BuildConfig
import com.catapult.radar.datos.EstiloMapa
import com.catapult.radar.datos.Preferencias
import com.catapult.radar.datos.Unidades
import kotlin.math.roundToInt

@Composable
fun PantallaAjustes(prefs: Preferencias, alCambiar: (Preferencias) -> Unit, alCerrar: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Paleta.noche.copy(alpha = 0.98f)).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(onClick = alCerrar),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = Paleta.texto) }
            Spacer(Modifier.width(8.dp))
            Text("Ajustes", style = MaterialTheme.typography.headlineMedium, color = Paleta.texto)
        }

        Grupo("Mapa") {
            Etiqueta("Estilo")
            Segmentos(EstiloMapa.entries.map { it.titulo }, prefs.estilo.ordinal) {
                alCambiar(prefs.copy(estilo = EstiloMapa.entries[it]))
            }
            Interruptor("Nombres de los vuelos", "Se ven al acercar el mapa", prefs.etiquetas) {
                alCambiar(prefs.copy(etiquetas = it))
            }
            Interruptor("Estela del avión elegido", "El camino que ha hecho, con el color de su altitud", prefs.estela) {
                alCambiar(prefs.copy(estela = it))
            }
            Interruptor("Ocultar los que están en tierra", "Aviones rodando y vehículos de aeropuerto", prefs.ocultarTierra) {
                alCambiar(prefs.copy(ocultarTierra = it))
            }
        }

        Grupo("Unidades") {
            Segmentos(listOf("Métricas", "Aviación"), prefs.unidades.ordinal) {
                alCambiar(prefs.copy(unidades = Unidades.entries[it]))
            }
            Text(
                if (prefs.unidades == Unidades.METRICAS) "Metros, km/h y kilómetros" else "Pies, nudos y millas náuticas",
                style = MaterialTheme.typography.labelLarge, color = Paleta.textoSuave,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Grupo("Actualización") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cada", color = Paleta.texto, modifier = Modifier.weight(1f))
                Text("${prefs.intervalo} s", color = Paleta.acento, style = MaterialTheme.typography.titleMedium)
            }
            Slider(
                value = prefs.intervalo.toFloat(),
                onValueChange = { alCambiar(prefs.copy(intervalo = it.roundToInt())) },
                valueRange = 4f..30f,
                colors = SliderDefaults.colors(thumbColor = Paleta.acento, activeTrackColor = Paleta.acento),
            )
            Text(
                "Entre una y otra los aviones avanzan solos según su velocidad y rumbo.",
                style = MaterialTheme.typography.labelLarge, color = Paleta.textoSuave,
            )
        }

        Grupo("Fuentes de datos") {
            Credito("adsb.lol", "Posiciones en directo de una red de receptores voluntarios (ODbL).")
            Credito("adsbdb.com", "Rutas de los vuelos y fichas de las aeronaves. Las rutas pueden no estar al día.")
            Credito("Planespotters.net", "Fotos de los aviones, con su autor.")
            Credito("OpenFreeMap", "Mapa: © OpenMapTiles · © colaboradores de OpenStreetMap.")
        }

        Text(
            "Radar ${BuildConfig.VERSION_NAME} · sin anuncios",
            style = MaterialTheme.typography.labelLarge, color = Paleta.textoSuave,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 24.dp),
        )
    }
}

@Composable
private fun Grupo(titulo: String, contenido: @Composable () -> Unit) {
    Text(
        titulo.uppercase(), style = MaterialTheme.typography.labelMedium, color = Paleta.textoSuave,
        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp),
    )
    Column(
        Modifier.fillMaxWidth().background(Paleta.cristalClaro, RoundedCornerShape(24.dp)).padding(16.dp),
    ) { contenido() }
}

@Composable
private fun Etiqueta(t: String) =
    Text(t, color = Paleta.texto, modifier = Modifier.padding(bottom = 8.dp))

@Composable
private fun Segmentos(opciones: List<String>, elegido: Int, alElegir: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0x33000000), RoundedCornerShape(16.dp)).padding(4.dp),
    ) {
        opciones.forEachIndexed { i, o ->
            val si = i == elegido
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (si) Paleta.acento else Color.Transparent)
                    .clickable { alElegir(i) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(o, style = MaterialTheme.typography.labelLarge, color = if (si) Color(0xFF042F36) else Paleta.texto)
            }
        }
    }
}

@Composable
private fun Interruptor(titulo: String, sub: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp).clickable { alCambiar(!valor) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, color = Paleta.texto)
            Text(sub, style = MaterialTheme.typography.labelLarge, color = Paleta.textoSuave)
        }
        Switch(
            checked = valor, onCheckedChange = alCambiar,
            colors = SwitchDefaults.colors(checkedTrackColor = Paleta.acento, checkedThumbColor = Color(0xFF042F36)),
        )
    }
}

@Composable
private fun Credito(nombre: String, texto: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(nombre, color = Paleta.texto, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(texto, color = Paleta.textoSuave, style = MaterialTheme.typography.bodyMedium)
    }
}
