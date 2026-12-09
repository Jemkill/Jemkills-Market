package com.catapult.campeones.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Datos
import com.catapult.campeones.datos.Pokemon
import com.catapult.campeones.datos.Stat
import com.catapult.campeones.datos.Tipo

enum class Orden(val titulo: String, val stat: Stat?) {
    DEX("Nº de Pokédex", null),
    NOMBRE("Nombre", null),
    TOTAL("Total de stats", null),
    PS("PS", Stat.PS), ATQ("Ataque", Stat.ATQ), DEF("Defensa", Stat.DEF),
    ATE("Ataque Esp.", Stat.ATE), DFE("Defensa Esp.", Stat.DFE), VEL("Velocidad", Stat.VEL),
}

/** Texto donde buscar: nombre, tipos y habilidades en inglés y español. */
private fun indice(p: Pokemon, d: Datos): String = Datos.normalizar(
    buildString {
        append(p.nombre).append(' ').append(p.nombreShowdown.orEmpty()).append(' ')
        p.formas.forEach { append(it.nombre).append(' ') }
        (p.tipos + p.formas.flatMap { it.tipos }).distinct().forEach { append(it).append(' ').append(nombreTipo(it)).append(' ') }
        (p.habilidades + p.formas.flatMap { it.habilidades }).forEach {
            append(it.nombre).append(' ').append(d.nombreHabilidad(it.nombre)).append(' ')
        }
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaPokedex(modifier: Modifier = Modifier, conBarraEstado: Boolean = true, alElegir: (Pokemon) -> Unit) {
    val d = LocalDatos.current
    val indices = remember(d) { d.pokemon.associate { it.id to indice(it, d) } }
    var busqueda by rememberSaveable { mutableStateOf("") }
    var orden by rememberSaveable { mutableStateOf(Orden.DEX) }
    var verFiltros by rememberSaveable { mutableStateOf(false) }
    var soloMegas by rememberSaveable { mutableStateOf(false) }
    val tipos = remember { mutableStateListOf<String>() }
    val gens = remember { mutableStateListOf<Int>() }
    var menuOrden by remember { mutableStateOf(false) }

    val lista = remember(busqueda, orden, soloMegas, tipos.toList(), gens.toList()) {
        val q = Datos.normalizar(busqueda)
        // Si lo escrito es un movimiento (en inglés o español), también salen los que lo aprenden.
        val movs = if (q.length < 3) emptySet() else d.movimientos.keys.filter {
            Datos.normalizar(it).contains(q) || Datos.normalizar(d.nombreMovimiento(it)).contains(q)
        }.toSet()
        d.pokemon.asSequence()
            .filter { q.isEmpty() || indices[it.id]!!.contains(q) || it.dex.toString() == q || it.movimientos.any { m -> m in movs } }
            .filter { !soloMegas || it.tieneMega }
            .filter { p -> tipos.all { t -> t in p.tipos || p.formas.any { f -> f.mega && t in f.tipos } } }
            .filter { gens.isEmpty() || it.generacion in gens }
            .toList()
            .let { l ->
                when (orden) {
                    Orden.DEX -> l
                    Orden.NOMBRE -> l.sortedBy { it.nombre }
                    Orden.TOTAL -> l.sortedByDescending { it.stats.total }
                    else -> l.sortedByDescending { it.stats[orden.stat!!] }
                }
            }
    }
    val estadoLista = rememberLazyListState()
    LaunchedEffect(orden, busqueda, soloMegas, tipos.size, gens.size) { estadoLista.scrollToItem(0) }
    val numFiltros = tipos.size + gens.size + (if (soloMegas) 1 else 0)

    Column(modifier.fillMaxSize().then(if (conBarraEstado) Modifier.statusBarsPadding() else Modifier)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CampoBusqueda(busqueda, { busqueda = it }, "Nombre, tipo, habilidad o movimiento", Modifier.weight(1f))
            IconButton(onClick = { verFiltros = !verFiltros }) {
                BadgedBox(badge = { if (numFiltros > 0) Badge { Text("$numFiltros") } }) { Icon(Icons.Rounded.FilterList, "Filtros") }
            }
            Column {
                IconButton(onClick = { menuOrden = true }) { Icon(Icons.Rounded.Sort, "Ordenar") }
                DropdownMenu(expanded = menuOrden, onDismissRequest = { menuOrden = false }) {
                    Orden.entries.forEach { o ->
                        DropdownMenuItem(
                            text = { Text(o.titulo, fontWeight = if (o == orden) FontWeight.Bold else null) },
                            onClick = { orden = o; menuOrden = false },
                        )
                    }
                }
            }
        }
        if (verFiltros) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Tipo.entries.forEach { t ->
                        val sel = t.clave in tipos
                        Text(
                            t.nombre,
                            modifier = Modifier
                                .clip50()
                                .then(if (sel) Modifier.fondo(colorTipo(t.clave)) else Modifier.borde(colorTipo(t.clave)))
                                .clickable { if (sel) tipos.remove(t.clave) else if (tipos.size < 2) tipos.add(t.clave) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            color = if (sel) Color.White else colorTipo(t.clave),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    FilterChip(selected = soloMegas, onClick = { soloMegas = !soloMegas }, label = { Text("Con mega") })
                    (1..9).forEach { g ->
                        FilterChip(
                            selected = g in gens, onClick = { if (g in gens) gens.remove(g) else gens.add(g) },
                            label = { Text("Gen $g") },
                        )
                    }
                }
                if (numFiltros > 0) TextButton(onClick = { tipos.clear(); gens.clear(); soloMegas = false }) { Text("Quitar filtros") }
            }
        }
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${lista.size} Pokémon" + if (orden != Orden.DEX) " · por ${orden.titulo.lowercase()}" else "",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EtiquetaRegulacion()
        }
        LazyColumn(state = estadoLista, contentPadding = PaddingValues(bottom = 16.dp)) {
            items(lista, key = { it.id }) { p -> FilaPokemon(p, orden) { alElegir(p) } }
        }
    }
}

@Composable
fun FilaPokemon(p: Pokemon, orden: Orden = Orden.DEX, alPulsar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Sprite(p.sprite, tam = 60.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.nombre, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (p.tieneMega) {
                    Text(
                        "MEGA", Modifier.padding(start = 6.dp).clip50().fondo(MaterialTheme.colorScheme.tertiaryContainer)
                            .padding(horizontal = 5.dp), fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            FilaTipos(p.tipos, pequeno = true)
        }
        Column(horizontalAlignment = Alignment.End) {
            val stat = orden.stat
            val (titulo, valor) = if (stat != null) stat.corto to p.stats[stat] else "Total" to p.stats.total
            Text(valor.toString(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(if (orden == Orden.DEX || orden == Orden.NOMBRE) "#${p.dex.toString().padStart(4, '0')}" else titulo, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
