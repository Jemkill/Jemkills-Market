package com.catapult.espoti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.catapult.espoti.reproductor.Mando
import kotlinx.coroutines.delay

/** Mientras suena, se pide la posición cada medio segundo (solo con la pantalla visible). */
@Composable
private fun SeguirPosicion(mando: Mando) {
    LaunchedEffect(mando.sonando) {
        while (mando.sonando) {
            mando.actualizarPosicion()
            delay(500)
        }
    }
}

@Composable
fun MiniReproductor(mando: Mando, onAbrir: () -> Unit) {
    val item = mando.actual ?: return
    SeguirPosicion(mando)
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onAbrir).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Caratula(item.mediaMetadata.artworkUri, 44.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(item.mediaMetadata.title?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    Text(
                        item.mediaMetadata.artist?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = mando::playPausa) {
                    Icon(if (mando.sonando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (mando.sonando) "Pausa" else "Reproducir")
                }
                IconButton(onClick = mando::siguiente) { Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente") }
            }
            val progreso = if (mando.duracionMs > 0) (mando.posicionMs.toFloat() / mando.duracionMs).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(progress = { progreso }, modifier = Modifier.fillMaxWidth().height(2.dp))
        }
    }
}

@Composable
fun ReproductorCompleto(mando: Mando, onCerrar: () -> Unit) {
    val item = mando.actual
    var verCola by remember { mutableStateOf(false) }
    SeguirPosicion(mando)
    Box(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {} // que los toques no pasen a la pantalla de debajo
            .systemBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCerrar) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Cerrar") }
                Text("Sonando", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { verCola = !verCola }) {
                    Icon(Icons.Rounded.QueueMusic, contentDescription = "Cola", tint = if (verCola) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
            if (item == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("No suena nada") }
            } else {
                if (verCola) {
                    Cola(mando, Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(0.3f))
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                        Caratula(item.mediaMetadata.artworkUri, 600.dp, Modifier.fillMaxSize(), redondeo = 16.dp)
                    }
                    Spacer(Modifier.weight(0.3f))
                }
                Text(
                    item.mediaMetadata.title?.toString().orEmpty(), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(item.mediaMetadata.artist, item.mediaMetadata.albumTitle).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                BarraTiempo(mando)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = mando::cambiarAleatorio) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Aleatorio", tint = if (mando.aleatorio) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = mando::anterior, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(36.dp))
                    }
                    FilledIconButton(onClick = mando::playPausa, modifier = Modifier.size(72.dp)) {
                        Icon(if (mando.sonando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (mando.sonando) "Pausa" else "Reproducir", modifier = Modifier.size(40.dp))
                    }
                    IconButton(onClick = mando::siguiente, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(36.dp))
                    }
                    IconButton(onClick = mando::cambiarRepetir) {
                        Icon(
                            if (mando.repetir == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repetir",
                            tint = if (mando.repetir != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BarraTiempo(mando: Mando) {
    // Mientras se arrastra se muestra la posición del dedo, no la de la música.
    var arrastrando by remember { mutableStateOf(false) }
    var valor by remember { mutableFloatStateOf(0f) }
    val duracion = mando.duracionMs.coerceAtLeast(1)
    val mostrado = if (arrastrando) valor else (mando.posicionMs.toFloat() / duracion).coerceIn(0f, 1f)
    Column(Modifier.padding(top = 12.dp)) {
        Slider(
            value = mostrado,
            onValueChange = { arrastrando = true; valor = it },
            onValueChangeFinished = {
                mando.buscar((valor * duracion).toLong())
                arrastrando = false
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(duracionTexto((mostrado * duracion).toLong()), style = MaterialTheme.typography.bodySmall)
            Text(duracionTexto(mando.duracionMs), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Cola(mando: Mando, modifier: Modifier) {
    val estado = rememberLazyListState(initialFirstVisibleItemIndex = mando.indiceCola.coerceAtLeast(0))
    LazyColumn(modifier.fillMaxWidth(), state = estado) {
        itemsIndexed(mando.cola) { i, item ->
            val esActual = i == mando.indiceCola
            Row(
                Modifier.fillMaxWidth().clickable { mando.irA(i) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Caratula(item.mediaMetadata.artworkUri, 40.dp)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(
                        item.mediaMetadata.title?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (esActual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (esActual) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        item.mediaMetadata.artist?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
