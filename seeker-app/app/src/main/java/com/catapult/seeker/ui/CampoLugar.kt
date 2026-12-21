package com.catapult.seeker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.catapult.seeker.buscar.Lugares
import kotlinx.coroutines.delay

/**
 * Campo de origen o destino: se escribe la ciudad o el aeropuerto («tokio», «santander») y se elige de la
 * lista; también vale escribir el código directamente. [codigo] es lo que se guarda (TYO, SDR…).
 */
@Composable
fun CampoLugar(etiqueta: String, ejemplo: String, codigo: String, cambiar: (String) -> Unit, modifier: Modifier = Modifier) {
    var texto by remember { mutableStateOf(codigo) }
    var nombre by remember { mutableStateOf<String?>(null) }
    var sugerencias by remember { mutableStateOf<List<Lugares.Lugar>>(emptyList()) }
    var elegido by remember { mutableStateOf(true) }

    // El nombre del código ya guardado («TYO» → «Tokio»), para que se vea qué es.
    LaunchedEffect(codigo) {
        // Si cambia desde fuera (botón de intercambiar), se enseña el nuevo código.
        if (codigo.isNotEmpty() && codigo != texto.trim().uppercase()) { texto = codigo; elegido = true; sugerencias = emptyList() }
        if (codigo.length == 3) nombre = Lugares.porCodigo(codigo)?.let { "${it.nombre} · ${it.detalle}" }
    }
    LaunchedEffect(texto) {
        if (elegido || texto.trim().length < 2) { sugerencias = emptyList(); return@LaunchedEffect }
        delay(300)
        sugerencias = runCatching { Lugares.buscar(texto) }.getOrDefault(emptyList())
    }

    Column(modifier) {
        OutlinedTextField(
            texto,
            { t ->
                texto = t; elegido = false; nombre = null
                // Tres letras: puede ser ya el código; si no existe, se avisa al guardar.
                cambiar(if (t.trim().length == 3) t.trim().uppercase() else "")
            },
            Modifier.fillMaxWidth(),
            label = { Text(etiqueta) },
            placeholder = { Text(ejemplo) },
            supportingText = nombre?.let { { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        if (sugerencias.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Column {
                    sugerencias.forEachIndexed { i, l ->
                        if (i > 0) HorizontalDivider()
                        ListItem(
                            headlineContent = { Text(l.corto) },
                            supportingContent = { Text(l.detalle, style = MaterialTheme.typography.bodySmall) },
                            leadingContent = { Icon(if (l.esCiudad) Icons.Filled.LocationCity else Icons.Filled.FlightTakeoff, null) },
                            modifier = Modifier.clickable {
                                elegido = true
                                sugerencias = emptyList()
                                nombre = "${l.nombre} · ${l.detalle}"
                                cambiar(l.codigo)
                                texto = l.codigo
                            },
                        )
                    }
                }
            }
        }
    }
}
