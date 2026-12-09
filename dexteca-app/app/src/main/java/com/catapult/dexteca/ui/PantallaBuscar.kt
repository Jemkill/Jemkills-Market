package com.catapult.dexteca.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Pagina
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Buscador de todas las páginas descargadas, de cualquier sección. */
@Composable
fun PantallaBuscar(nav: Navegador, parte: Parte) {
    val ctx = LocalContext.current
    val a = remember { Almacen.de(ctx) }
    var texto by rememberSaveable { mutableStateOf("") }
    var resultados by remember { mutableStateOf<List<Pagina>>(emptyList()) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    LaunchedEffect(texto) {
        delay(150)
        resultados = withContext(Dispatchers.IO) { a.buscar(texto) }
    }

    Pantalla("Buscar en todo", nav = nav, grande = false) { relleno ->
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(top = relleno.calculateTopPadding(), bottom = 16.dp),
        ) {
            item {
                CampoBusqueda(texto, { texto = it }, "Pokémon, movimiento, objeto, guía…", Modifier.padding(16.dp).focusRequester(foco))
            }
            items(resultados, key = { it.id }) { p ->
                FilaPagina(p, alPulsar = { nav.abrir(Ruta.Articulo(p.id, p.titulo, parteDe(p.seccion))) }) {
                    Text(p.seccion.titulo, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (texto.isNotBlank() && resultados.isEmpty()) {
                item {
                    Text(
                        "No hay ninguna página descargada con ese nombre.", Modifier.padding(horizontal = 20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { nav.abrir(Ruta.Articulo(null, texto.trim(), parte)) }, Modifier.padding(horizontal = 8.dp)) {
                        Text("Bajar «${texto.trim()}» de WikiDex ahora")
                    }
                }
            }
        }
    }
}
