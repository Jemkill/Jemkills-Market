package com.atajosbotones.app.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.atajosbotones.app.tema.AjustesTema
import com.atajosbotones.app.tema.TemaApp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Tema de todas las pantallas Compose: el que se elige en Ajustes › Apariencia ([TemaApp]). */
@Composable
fun TemaAtajos(contenido: @Composable () -> Unit) {
    val oscuro = isSystemInDarkTheme()
    val contexto = LocalContext.current
    val flujo = remember { TemaApp.ajustes(contexto) }
    val ajustes by flujo.collectAsState()
    val colores = TemaApp.esquema(contexto, ajustes ?: AjustesTema(), oscuro)
    MaterialTheme(colorScheme = colores, content = contenido)
}

/** Cambia cada vez que el usuario vuelve a la app (para releer permisos concedidos fuera). */
@Composable
fun rememberAlVolver(): Int {
    var contador by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { contador++ }
    return contador
}

@Composable
fun Tarjeta(
    titulo: String,
    modifier: Modifier = Modifier,
    destacada: Boolean = false,
    contenido: @Composable () -> Unit = {},
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = if (destacada) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            contenido()
        }
    }
}

@Composable
fun TextoSecundario(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun TituloSeccion(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Diálogo con una lista de opciones; al tocar una se elige y se cierra. */
@Composable
fun <T> DialogoOpciones(
    titulo: String,
    opciones: List<T>,
    texto: (T) -> String,
    alElegir: (T) -> Unit,
    alCerrar: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(opciones) { o ->
                    Text(
                        texto(o),
                        Modifier
                            .fillMaxWidth()
                            .clickable { alElegir(o) }
                            .padding(vertical = 14.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}
