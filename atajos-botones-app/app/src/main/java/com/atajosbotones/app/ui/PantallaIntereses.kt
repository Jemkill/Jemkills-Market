package com.atajosbotones.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.lanzadera.Noticias

/**
 * Los intereses de las noticias de la pantalla −1 (la de la izquierda de la pantalla de inicio). Cada interés es una
 * búsqueda en Google Noticias; «Portada» son las noticias principales de España.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaIntereses() {
    val contexto = LocalContext.current
    var temas by remember { mutableStateOf(Noticias.temas(contexto)) }
    var nuevo by remember { mutableStateOf("") }

    fun guardar(l: List<String>) {
        temas = l
        Noticias.ponerTemas(contexto, l)
    }

    fun anadir() {
        val t = nuevo.trim()
        if (t.isNotEmpty() && temas.none { it.equals(t, ignoreCase = true) }) guardar(temas + t)
        nuevo = ""
    }

    val conPortada = temas.any { it.equals(Noticias.PORTADA, ignoreCase = true) }
    val propios = temas.filterNot { it.equals(Noticias.PORTADA, ignoreCase = true) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Noticias de la pantalla −1") {
            TextoSecundario(
                "Desliza a la derecha en la primera página de la pantalla de inicio para verlas, con foto, como en " +
                    "Google Discover. Salen de Google Noticias según lo que elijas aquí (sin cuenta de Google) y solo se " +
                    "buscan al abrir esa pantalla.",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Noticias principales")
                    TextoSecundario("Lo más importante de España ahora mismo")
                }
                Switch(checked = conPortada, onCheckedChange = { si ->
                    guardar(if (si) listOf(Noticias.PORTADA) + propios else propios.ifEmpty { listOf(Noticias.PORTADA) })
                })
            }
        }

        Tarjeta("Tus intereses") {
            if (propios.isEmpty()) TextoSecundario("Aún no has elegido ninguno: añade los tuyos o toca alguno de abajo.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                propios.forEach { t ->
                    InputChip(
                        selected = true,
                        onClick = { guardar((temas - t).ifEmpty { listOf(Noticias.PORTADA) }) },
                        label = { Text(t) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Quitar") },
                    )
                }
            }
            OutlinedTextField(
                value = nuevo,
                onValueChange = { nuevo = it },
                label = { Text("Añadir un interés (p. ej. Pokémon Champions)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { anadir() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { anadir() }, enabled = nuevo.isNotBlank()) { Text("Añadir") }
        }

        Tarjeta("Sugerencias") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Noticias.SUGERIDOS.forEach { t ->
                    val elegido = temas.any { it.equals(t, ignoreCase = true) }
                    FilterChip(
                        selected = elegido,
                        onClick = {
                            guardar(
                                if (elegido) (temas.filterNot { it.equals(t, ignoreCase = true) }).ifEmpty { listOf(Noticias.PORTADA) }
                                else temas + t,
                            )
                        },
                        label = { Text(t) },
                    )
                }
            }
            TextoSecundario("Con muchos intereses salen menos noticias de cada uno (unas 20 en total).")
        }
    }
}
