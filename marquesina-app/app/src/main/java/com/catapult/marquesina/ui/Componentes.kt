package com.catapult.marquesina.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Hora actual que se actualiza sola cada [pasoMs], para que los contadores bajen sin pedir datos nuevos. */
@Composable
fun ahora(pasoMs: Long = 1000): Long {
    var t by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(pasoMs) {
        while (true) {
            t = System.currentTimeMillis()
            delay(pasoMs)
        }
    }
    return t
}

private val formatoHora = DateTimeFormatter.ofPattern("HH:mm")

fun hora(ms: Long): String = formatoHora.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/** «Llegando», «3 min», «1 h 05». */
fun textoEspera(llegada: Long, ahora: Long): String {
    val s = (llegada - ahora) / 1000
    return when {
        s < 45 -> "Llegando"
        s < 3600 -> "${(s + 30) / 60} min"
        else -> "${s / 3600} h ${((s % 3600) / 60).toString().padStart(2, '0')}"
    }
}

/** Distintivo redondeado con la etiqueta de la línea, en su color. */
@Composable
fun InsigniaLinea(etiqueta: String, modifier: Modifier = Modifier, grande: Boolean = false) {
    val color = colorLinea(etiqueta)
    Box(
        modifier
            .widthIn(min = if (grande) 52.dp else 40.dp)
            .clip(RoundedCornerShape(if (grande) 14.dp else 10.dp))
            .background(color)
            .padding(horizontal = if (grande) 12.dp else 8.dp, vertical = if (grande) 8.dp else 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            etiqueta,
            color = textoSobre(color),
            fontWeight = FontWeight.Black,
            fontSize = if (grande) 20.sp else 14.sp,
            maxLines = 1,
        )
    }
}

/** Minutos que faltan, con un punto que late cuando el autobús está llegando. */
@Composable
fun Espera(llegada: Long?, ahora: Long, conHora: Boolean, modifier: Modifier = Modifier, principal: Boolean = true) {
    if (llegada == null) {
        Text("—", modifier, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.outline)
        return
    }
    val texto = textoEspera(llegada, ahora)
    val inminente = llegada - ahora < 120_000
    Column(modifier, horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (inminente && principal) {
                val pulso = rememberInfiniteTransition(label = "pulso")
                val a by pulso.animateFloat(0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "alfa")
                Box(Modifier.padding(end = 6.dp).size(8.dp).alpha(a).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
            }
            Text(
                texto,
                style = if (principal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                fontWeight = if (principal) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    !principal -> MaterialTheme.colorScheme.onSurfaceVariant
                    inminente -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        if (conHora && principal) {
            Text(hora(llegada), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Cargando(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun Vacio(
    icono: ImageVector,
    titulo: String,
    texto: String,
    modifier: Modifier = Modifier,
    boton: String? = null,
    alPulsar: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icono, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(texto, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (boton != null) Button(onClick = alPulsar) { Text(boton) }
    }
}

@Composable
fun AvisoError(texto: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = MaterialTheme.colorScheme.onErrorContainer)
        Text(texto, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Punto(color: Color, tam: Dp = 10.dp) {
    Box(Modifier.size(tam).clip(CircleShape).background(color))
}
