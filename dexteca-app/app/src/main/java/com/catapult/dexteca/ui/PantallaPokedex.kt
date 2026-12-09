package com.catapult.dexteca.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CatchingPokemon
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Pagina
import com.catapult.dexteca.datos.Seccion
import com.catapult.dexteca.descarga.Limpieza

/** Búsqueda y filtros de la Pokédex (se guardan al abrir una ficha y volver). */
class FiltroPokedex {
    var texto by mutableStateOf("")
    val tipos = mutableStateListOf<String>()
    val gens = mutableStateListOf<Int>()
    val rejilla = LazyGridState()

    fun pasa(p: Pagina): Boolean {
        if (texto.isNotBlank()) {
            val t = Almacen.clave(texto)
            val n = texto.trim().trimStart('#').toIntOrNull()
            if (!(Almacen.clave(p.titulo).contains(t) || (n != null && p.numero == n))) return false
        }
        if (tipos.isNotEmpty() && !tipos.all { it in p.tipos }) return false
        if (gens.isNotEmpty() && p.generacion !in gens) return false
        return true
    }
}

@Composable
fun PantallaPokedex(f: FiltroPokedex, nav: Navegador, irADescarga: () -> Unit, modifier: Modifier = Modifier) {
    val todos = paginasDe(Seccion.POKEMON)
    val lista = remember(todos, f.texto, f.tipos.toList(), f.gens.toList()) { todos.orEmpty().filter { f.pasa(it) } }
    Pantalla(
        "Pokédex", modifier, icono = Parte.POKEDEX.icono,
        subtitulo = todos?.let { "${it.count { p -> p.descargada }} de ${it.size} Pokémon" },
        acciones = { IconButton(onClick = { nav.abrir(Ruta.Buscar(Parte.POKEDEX)) }) { Icon(Icons.Rounded.Search, "Buscar en todo") } },
    ) { relleno ->
        if (todos != null && todos.isEmpty()) {
            Vacio(
                Icons.Rounded.CloudDownload, "Todavía no hay nada",
                "Descarga WikiDex una vez y tendrás todas las páginas, con sus imágenes, sin conexión.",
                Modifier.padding(relleno), boton = "Ir a Descarga", alPulsar = irADescarga,
            )
            return@Pantalla
        }
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp),
            Modifier.fillMaxSize(),
            state = f.rejilla,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = relleno.calculateTopPadding(), bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CampoBusqueda(f.texto, { f.texto = it }, "Nombre o número")
                    Row(Modifier.fillMaxWidth()) {
                        FilaPildoras {
                            Limpieza.TIPOS.forEach { t ->
                                PildoraTipo(t, t in f.tipos) { if (t in f.tipos) f.tipos.remove(t) else if (f.tipos.size < 2) f.tipos.add(t) }
                            }
                        }
                    }
                    FilaPildoras {
                        (1..9).forEach { g -> Pildora("Gen. $g", g in f.gens) { if (g in f.gens) f.gens.remove(g) else f.gens.add(g) } }
                    }
                }
            }
            if (lista.isEmpty() && todos != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Ningún Pokémon cumple los filtros", Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            }
            items(lista, key = { it.id }) { p ->
                TarjetaPokemon(p) { nav.abrir(Ruta.Articulo(p.id, p.titulo, Parte.POKEDEX)) }
            }
        }
    }
}

@Composable
private fun TarjetaPokemon(p: Pagina, alPulsar: () -> Unit) {
    Tarjeta(alPulsar = alPulsar, relleno = PaddingValues(8.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                p.numero?.let { "#%04d".format(it) } ?: "", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Start),
            )
            if (p.miniatura != null) ImagenLocal(p.miniatura, 72.dp)
            else Icon(
                Icons.Rounded.CatchingPokemon, null, Modifier.padding(16.dp),
                tint = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(p.titulo, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 3.dp)) {
                p.tipos.forEach { ChipTipo(it, pequeno = true) }
            }
        }
    }
}
