package com.catapult.radar.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.radar.datos.Avion
import com.catapult.radar.datos.Formato
import com.catapult.radar.datos.Preferencias
import com.catapult.radar.datos.Ruta
import kotlin.math.roundToInt

@Composable
fun PanelAvion(
    avion: Avion,
    seleccion: Seleccion,
    prefs: Preferencias,
    siguiendo: Boolean,
    favorito: Boolean,
    alSeguir: (Boolean) -> Unit,
    alFavorito: () -> Unit,
    alCerrar: () -> Unit,
    alVerRuta: (Ruta) -> Unit,
) {
    val contexto = LocalContext.current
    var masDatos by rememberSaveable(seleccion.hex) { mutableStateOf(false) }
    val alto = LocalConfiguration.current.screenHeightDp
    val ruta = seleccion.ruta
    val colorAlt = Color(Formato.colorAltitud(avion))

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp).navigationBarsPadding()
            .cristal(RoundedCornerShape(30.dp))
            .clip(RoundedCornerShape(30.dp))
            .heightIn(max = (alto * 0.72f).dp)
            .verticalScroll(rememberScrollState())
            .animateContentSize(),
    ) {
        // ---------- Foto (o degradado) con el vuelo encima ----------
        Box(Modifier.fillMaxWidth().aspectRatio(if (seleccion.imagen != null) 2.1f else 3.4f)) {
            val img = seleccion.imagen
            if (img != null) {
                Image(
                    img.asImageBitmap(), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().clickable(enabled = seleccion.foto?.enlace != null) {
                        abrir(contexto, seleccion.foto?.enlace)
                    },
                )
            } else {
                Box(
                    Modifier.matchParentSize().background(
                        Brush.linearGradient(listOf(colorAlt.copy(alpha = 0.45f), Color(0xFF1E1B4B), Paleta.noche))
                    )
                ) {
                    Icon(
                        Icons.Rounded.Flight, null, tint = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.size(150.dp).align(Alignment.CenterEnd).offset(x = 30.dp)
                            .rotate((avion.rumbo ?: 45.0).toFloat()),
                    )
                }
            }
            // Oscurecer abajo para leer el texto.
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xF00F172A))
                )
            )
            // Botón de cerrar.
            Box(
                Modifier.align(Alignment.TopEnd).padding(12.dp).size(34.dp)
                    .background(Color(0x66000000), CircleShape).clip(CircleShape).clickable(onClick = alCerrar),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, "Cerrar", tint = Color.White, modifier = Modifier.size(20.dp)) }

            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ruta?.vueloIata ?: avion.nombre, style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                    if (ruta?.vueloIata != null && avion.vuelo != null) {
                        Spacer(Modifier.width(8.dp))
                        Etiqueta(avion.vuelo)
                    }
                    if (avion.tipo != null) {
                        Spacer(Modifier.width(6.dp))
                        Etiqueta(avion.tipo)
                    }
                }
                val sub = listOfNotNull(
                    ruta?.aerolinea ?: seleccion.info?.propietario ?: avion.operador,
                    seleccion.info?.let { i -> listOfNotNull(i.fabricante, i.modelo).joinToString(" ").ifBlank { null } }
                        ?: avion.descripcion,
                ).distinct().joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        seleccion.foto?.fotografo?.let {
            Text(
                "Foto: $it · Planespotters.net", style = MaterialTheme.typography.labelSmall,
                color = Paleta.textoSuave, modifier = Modifier.padding(start = 20.dp, top = 2.dp)
                    .clickable { abrir(contexto, seleccion.foto?.enlace) },
            )
        }

        // ---------- Emergencia ----------
        if (avion.enEmergencia) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                    .background(Paleta.peligro.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Warning, null, tint = Paleta.peligro)
                Spacer(Modifier.width(10.dp))
                Text(
                    when (avion.squawk) {
                        "7700" -> "Emergencia general (7700)"
                        "7600" -> "Fallo de comunicaciones (7600)"
                        "7500" -> "Interferencia ilícita (7500)"
                        else -> "Emergencia declarada"
                    },
                    color = Paleta.texto, style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        // ---------- Ruta ----------
        Box(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            when {
                ruta != null -> BloqueRuta(avion, ruta, prefs) { alVerRuta(ruta) }
                seleccion.cargandoRuta && avion.vuelo != null ->
                    Text("Buscando la ruta…", color = Paleta.textoSuave, style = MaterialTheme.typography.bodyMedium)
                else -> Text(
                    "Ruta desconocida", color = Paleta.textoSuave, style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        // ---------- Datos principales ----------
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dato("ALTITUD", Formato.altitud(avion, prefs.unidades), Modifier.weight(1f), acento = colorAlt)
            Dato("VELOCIDAD", Formato.velocidad(avion, prefs.unidades), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dato("VERTICAL", Formato.vertical(avion, prefs.unidades), Modifier.weight(1f))
            Dato("RUMBO", Formato.rumbo(avion), Modifier.weight(1f))
        }

        // ---------- Más datos ----------
        Row(
            Modifier.fillMaxWidth().clickable { masDatos = !masDatos }.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Más datos", style = MaterialTheme.typography.labelLarge, color = Paleta.acento, modifier = Modifier.weight(1f))
            Icon(if (masDatos) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Paleta.acento)
        }
        AnimatedVisibility(masDatos) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Fila("Matrícula", avion.matricula)
                Fila("Modelo", seleccion.info?.let { listOfNotNull(it.fabricante, it.modelo).joinToString(" ") } ?: avion.descripcion)
                Fila("Propietario", seleccion.info?.propietario ?: avion.operador)
                Fila("País de registro", seleccion.info?.pais)
                Fila("Código ICAO (hex)", avion.hex.uppercase())
                Fila("Squawk", avion.squawk)
                Fila("Categoría", avion.categoria?.let { "$it · ${categoria(it)}" })
                Fila("Última señal", "hace ${avion.visto.roundToInt()} s")
                Spacer(Modifier.height(6.dp))
            }
        }

        // ---------- Acciones ----------
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 16.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Accion(
                Icons.Rounded.GpsFixed, if (siguiendo) "Siguiendo" else "Seguir", siguiendo, Modifier.weight(1f),
            ) { alSeguir(!siguiendo) }
            Accion(
                if (favorito) Icons.Rounded.Star else Icons.Rounded.StarOutline, "Favorito", favorito,
                Modifier.weight(1f), colorActivo = Paleta.oro,
            ) { alFavorito() }
            Accion(Icons.Rounded.Share, "Compartir", false, Modifier.weight(1f)) {
                val texto = buildString {
                    append(ruta?.vueloIata ?: avion.nombre)
                    if (ruta != null) append(" · ${ruta.origen.codigo} → ${ruta.destino.codigo}")
                    append("\nhttps://globe.adsb.lol/?icao=${avion.hex}")
                }
                contexto.startActivity(Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), null,
                ))
            }
        }
    }
}

@Composable
private fun BloqueRuta(avion: Avion, ruta: Ruta, prefs: Preferencias, alVer: () -> Unit) {
    val hecho = Formato.km(ruta.origen.lat, ruta.origen.lon, avion.lat, avion.lon)
    val falta = Formato.km(avion.lat, avion.lon, ruta.destino.lat, ruta.destino.lon)
    val objetivo = if (hecho + falta > 0) (hecho / (hecho + falta)).toFloat().coerceIn(0f, 1f) else 0f
    val progreso by animateFloatAsState(objetivo, label = "progreso")

    Column(Modifier.clickable(onClick = alVer)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(ruta.origen.codigo, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Paleta.texto)
                Text(ruta.origen.ciudad ?: ruta.origen.nombre, style = MaterialTheme.typography.bodyMedium,
                    color = Paleta.textoSuave, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.Map, "Ver la ruta", tint = Paleta.textoSuave, modifier = Modifier.padding(bottom = 6.dp).size(18.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(ruta.destino.codigo, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Paleta.texto)
                Text(ruta.destino.ciudad ?: ruta.destino.nombre, style = MaterialTheme.typography.bodyMedium,
                    color = Paleta.textoSuave, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(12.dp))
        // Barra de progreso con el avión encima.
        BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp)) {
            val ancho = maxWidth
            Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp)
                .background(Paleta.cristalClaro, RoundedCornerShape(50)))
            Box(Modifier.align(Alignment.CenterStart).width(ancho * progreso).height(4.dp)
                .background(Brush.horizontalGradient(listOf(Paleta.acento2, Paleta.acento)), RoundedCornerShape(50)))
            Icon(
                Icons.Rounded.Flight, null, tint = Color.White,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (ancho - 22.dp) * progreso)
                    .size(22.dp).rotate(90f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row {
            Text("${Formato.distancia(hecho, prefs.unidades)} recorridos", style = MaterialTheme.typography.labelMedium,
                color = Paleta.textoSuave, modifier = Modifier.weight(1f))
            val v = avion.velocidadNudos
            val llegada = if (!avion.enTierra && v != null && v > 60) {
                val min = (falta / (v * 1.852) * 60).roundToInt()
                if (min < 60) "llega en ~$min min" else "llega en ~${min / 60} h ${min % 60} min"
            } else "faltan ${Formato.distancia(falta, prefs.unidades)}"
            Text(llegada, style = MaterialTheme.typography.labelMedium, color = Paleta.textoSuave)
        }
    }
}

@Composable
private fun Dato(titulo: String, valor: String, modifier: Modifier, acento: Color? = null) {
    Column(modifier.background(Paleta.cristalClaro, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (acento != null) {
                Box(Modifier.size(7.dp).background(acento, CircleShape))
                Spacer(Modifier.width(6.dp))
            }
            Text(titulo, style = MaterialTheme.typography.labelSmall, color = Paleta.textoSuave)
        }
        Spacer(Modifier.height(3.dp))
        Text(valor, style = MaterialTheme.typography.titleMedium, color = Paleta.texto, maxLines = 1)
    }
}

@Composable
private fun Fila(titulo: String, valor: String?) {
    if (valor.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(titulo, color = Paleta.textoSuave, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(valor, color = Paleta.texto, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Etiqueta(texto: String) {
    Text(
        texto, style = MaterialTheme.typography.labelMedium, color = Color.White,
        modifier = Modifier.background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun Accion(
    icono: ImageVector, texto: String, activo: Boolean, modifier: Modifier,
    colorActivo: Color = Paleta.acento, alPulsar: () -> Unit,
) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(if (activo) colorActivo.copy(alpha = 0.18f) else Paleta.cristalClaro)
            .clickable(onClick = alPulsar).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icono, null, tint = if (activo) colorActivo else Paleta.texto, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(texto, style = MaterialTheme.typography.labelMedium, color = if (activo) colorActivo else Paleta.textoSuave)
    }
}

private fun categoria(c: String) = when (c) {
    "A1" -> "ligero"
    "A2" -> "pequeño"
    "A3" -> "mediano"
    "A4" -> "mediano de alto vórtice"
    "A5" -> "pesado"
    "A6" -> "alto rendimiento"
    "A7" -> "helicóptero"
    "B1" -> "planeador"
    "B2" -> "globo o dirigible"
    "B4" -> "ultraligero"
    "B6" -> "dron"
    "C1" -> "vehículo de emergencia en tierra"
    "C2" -> "vehículo de servicio en tierra"
    else -> "otra"
}

private fun abrir(contexto: android.content.Context, url: String?) {
    url ?: return
    runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
