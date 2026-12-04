package com.catapult.marquesina.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Linea
import com.catapult.marquesina.datos.Parada
import com.catapult.marquesina.datos.Repositorio
import java.text.Normalizer

/** Quita tildes y pasa a minúsculas para comparar («dávila» = «DAVILA»). */
fun normalizar(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Busca paradas por número, nombre o dirección. Todas las palabras tienen que aparecer. */
fun buscarParadas(paradas: Collection<Parada>, texto: String, maximo: Int = 60): List<Parada> {
    val q = normalizar(texto.trim())
    if (q.isEmpty()) return emptyList()
    q.toIntOrNull()?.let { n ->
        return paradas.filter { it.numero.toString().startsWith(q) }.sortedBy { if (it.numero == n) 0 else it.numero }.take(maximo)
    }
    val palabras = q.split(Regex("\\s+"))
    return paradas.filter { p ->
        val t = normalizar("${p.nombre} ${p.direccion} ${p.sentido}")
        palabras.all { it in t }
    }.sortedBy { normalizar(it.nombre).indexOf(palabras.first()).let { i -> if (i < 0) 999 else i } }.take(maximo)
}

@Composable
fun BuscarPantalla(nav: Navegador) {
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    var texto by rememberSaveable { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }

    val datos = red
    val paradas = remember(datos, texto) { datos?.let { buscarParadas(it.paradas.values, texto) }.orEmpty() }
    val lineas = remember(datos, texto) {
        val q = normalizar(texto.trim())
        if (q.isEmpty() || datos == null) emptyList<Linea>()
        else datos.lineas.filter { normalizar(it.etiqueta) == q || normalizar(it.etiqueta).startsWith(q) || q.length > 2 && q in normalizar(it.nombre) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Surface(
                Modifier.fillMaxWidth().padding(12.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { nav.volver() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
                    TextField(
                        value = texto,
                        onValueChange = { texto = it },
                        placeholder = { Text("Parada, número, calle o línea") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f).focusRequester(foco),
                    )
                    if (texto.isNotEmpty()) IconButton(onClick = { texto = "" }) { Icon(Icons.Rounded.Close, "Borrar") }
                }
            }
            when {
                datos == null -> Cargando()
                texto.isBlank() -> Vacio(Icons.Rounded.Search, "Busca una parada",
                    "Escribe el número que aparece en el poste, el nombre de la parada, una calle o una línea.")
                paradas.isEmpty() && lineas.isEmpty() -> Vacio(Icons.Rounded.Search, "Sin resultados",
                    "Prueba con otra palabra o con el número de la parada.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(lineas, key = { "l" + it.etiqueta }) { l ->
                        ListItem(
                            leadingContent = { InsigniaLinea(l.etiqueta) },
                            headlineContent = { Text("Línea ${l.etiqueta}") },
                            supportingContent = { Text(capitalizar(l.nombre)) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { nav.volver(); nav.abrir(Ruta.Linea(l.etiqueta)) },
                        )
                    }
                    items(paradas, key = { "p${it.numero}" }) { p ->
                        ListItem(
                            leadingContent = { Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(p.nombre) },
                            supportingContent = {
                                Text("Parada ${p.numero}" + (p.sentido.takeIf { it.isNotBlank() }?.let { " · hacia $it" } ?: "") +
                                    (datos.lineasPorParada[p.numero]?.takeIf { it.isNotEmpty() }?.let { " · " + it.joinToString(" ") } ?: ""))
                            },
                            trailingContent = { BotonFavorito(p.numero) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { nav.volver(); nav.abrir(Ruta.Parada(p.numero)) },
                        )
                    }
                }
            }
        }
    }
}
