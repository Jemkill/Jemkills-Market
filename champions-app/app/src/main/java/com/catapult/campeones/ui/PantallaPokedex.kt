package com.catapult.campeones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Datos
import com.catapult.campeones.datos.Favoritos
import com.catapult.campeones.datos.Pokemon
import com.catapult.campeones.datos.Rol
import com.catapult.campeones.datos.Seis
import com.catapult.campeones.datos.Stat
import com.catapult.campeones.datos.Tipo

enum class Orden(val titulo: String, val stat: Stat?) {
    DEX("Nº Pokédex", null),
    NOMBRE("Nombre", null),
    TOTAL("Total", null),
    PS("PS", Stat.PS), ATQ("Ataque", Stat.ATQ), DEF("Defensa", Stat.DEF),
    ATE("Ataque Esp.", Stat.ATE), DFE("Defensa Esp.", Stat.DFE), VEL("Velocidad", Stat.VEL),
}

/** Rosa de las insignias «MEGA», como en la web. */
val ColorMega = Color(0xFFD6338A)

/**
 * Búsqueda y filtros de una lista de Pokémon. Se crea por encima de las pantallas para que no se pierda
 * al abrir una ficha y volver.
 */
class Filtro {
    var texto by mutableStateOf("")
    val tipos = mutableStateListOf<String>()
    val gens = mutableStateListOf<Int>()
    val roles = mutableStateListOf<Rol>()
    var soloMegas by mutableStateOf(false)
    var soloFavoritos by mutableStateOf(false)
    var minimos by mutableStateOf(Seis.CERO)
    var minTotal by mutableIntStateOf(0)
    var orden by mutableStateOf(Orden.DEX)
    var verFiltros by mutableStateOf(false)
    val desplegados = mutableStateListOf<String>()

    val activos: Int
        get() = tipos.size + gens.size + roles.size + (if (soloMegas) 1 else 0) + (if (soloFavoritos) 1 else 0) +
            minimos.v.count { it > 0 } + (if (minTotal > 0) 1 else 0)

    fun limpiar() {
        tipos.clear(); gens.clear(); roles.clear()
        soloMegas = false; soloFavoritos = false
        minimos = Seis.CERO; minTotal = 0
    }

    /** Cambia con cualquier filtro (para recalcular la lista y volver arriba). */
    val clave: String
        get() = "$texto|${tipos.toList()}|${gens.toList()}|${roles.toList()}|$soloMegas|$soloFavoritos|$minimos|$minTotal|$orden"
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

/** La lista filtrada y ordenada. */
@Composable
fun resultados(f: Filtro): List<Pokemon> {
    val d = LocalDatos.current
    val ctx = LocalContext.current
    val favs by Favoritos.de(ctx).pokemon.collectAsState()
    val indices = remember(d) { d.pokemon.associate { it.id to indice(it, d) } }
    val roles = remember(d) { d.pokemon.associate { it.id to Rol.de(it, d.sets[it.id].orEmpty()) } }
    return remember(f.clave, favs) {
        val q = Datos.normalizar(f.texto)
        // Si lo escrito es un movimiento (en inglés o español), también salen los que lo aprenden.
        val movs = if (q.length < 3) emptySet() else d.movimientos.keys.filter {
            Datos.normalizar(it).contains(q) || Datos.normalizar(d.nombreMovimiento(it)).contains(q)
        }.toSet()
        val numero = q.trimStart('0')
        val idsFav = favs.map { it.id }.toSet()
        val nombresFav = favs.mapNotNull { it.nombre }.toSet()
        d.pokemon.asSequence()
            .filter { q.isEmpty() || indices[it.id]!!.contains(q) || it.dex.toString() == numero || it.movimientos.any { m -> m in movs } }
            .filter { !f.soloMegas || it.tieneMega }
            .filter { !f.soloFavoritos || it.id in idsFav || it.nombre in nombresFav }
            .filter { p -> f.tipos.all { t -> t in p.tipos || p.formas.any { fm -> fm.mega && t in fm.tipos } } }
            .filter { f.gens.isEmpty() || it.generacion in f.gens }
            .filter { p -> f.roles.all { it in roles[p.id].orEmpty() } }
            .filter { p -> Stat.entries.all { p.stats[it] >= f.minimos[it] } && p.stats.total >= f.minTotal }
            .toList()
            .let { l ->
                when (f.orden) {
                    Orden.DEX -> l
                    Orden.NOMBRE -> l.sortedBy { it.nombre }
                    Orden.TOTAL -> l.sortedByDescending { it.stats.total }
                    else -> l.sortedByDescending { it.stats[f.orden.stat!!] }
                }
            }
    }
}

/** La pestaña Pokédex: cabecera de la regulación, buscador con filtros y rejilla de tarjetas. */
@Composable
fun PantallaPokedex(f: Filtro, estado: LazyGridState, modifier: Modifier = Modifier, alElegir: (Pokemon) -> Unit) {
    val d = LocalDatos.current
    val ctx = LocalContext.current
    val favs by Favoritos.de(ctx).pokemon.collectAsState()
    val lista = resultados(f)
    var clavePrevia by remember { mutableStateOf(f.clave) }
    LaunchedEffect(f.clave) {
        if (f.clave != clavePrevia) { clavePrevia = f.clave; if (estado.firstVisibleItemIndex > 1) estado.scrollToItem(1) }
    }

    Pantalla(
        Parte.POKEDEX.titulo, modifier, icono = Parte.POKEDEX.icono,
        subtitulo = d.regulacion?.codigo?.let { "Regulación $it · ${d.pokemon.size} Pokémon" },
    ) { relleno ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            state = estado,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding() + 4.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "regulacion") { TarjetaRegulacion() }
            item(span = { GridItemSpan(maxLineSpan) }, key = "buscador") {
                Column(Modifier.padding(top = 6.dp)) {
                    BarraBusqueda(f, "Buscar por nombre, tipo, nº, movimiento o habilidad")
                    if (f.verFiltros) PanelFiltros(f, Modifier.padding(top = 10.dp))
                    Text(
                        "Mostrando ${lista.size} Pokémon",
                        Modifier.padding(top = 12.dp, start = 2.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (lista.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "vacio") {
                    Vacio(
                        Icons.Rounded.SearchOff, "Ningún Pokémon", "Prueba con otra búsqueda o quita algún filtro.",
                        boton = if (f.activos > 0) "Quitar filtros" else null, alPulsar = { f.limpiar() },
                    )
                }
            }
            items(lista, key = { it.id }) { p ->
                TarjetaPokemon(p, f.orden, favs.any { it.id == p.id || it.nombre == p.nombre }) { alElegir(p) }
            }
        }
    }
}

/** Buscador, botón «Filtros» con el número de filtros activos y desplegable para ordenar, como en la web. */
@Composable
fun BarraBusqueda(f: Filtro, pista: String) {
    var menuOrden by remember { mutableStateOf(false) }
    Column {
        CampoBusqueda(f.texto, { f.texto = it }, pista)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonBarra("Filtros", Icons.Rounded.Tune, activo = f.verFiltros || f.activos > 0, contador = f.activos) {
                f.verFiltros = !f.verFiltros
            }
            Box {
                BotonBarra(f.orden.titulo, Icons.Rounded.ExpandMore, activo = f.orden != Orden.DEX, iconoDetras = true) { menuOrden = true }
                DropdownMenu(expanded = menuOrden, onDismissRequest = { menuOrden = false }) {
                    Orden.entries.forEach { o ->
                        DropdownMenuItem(
                            text = { Text(o.titulo, fontWeight = if (o == f.orden) FontWeight.Bold else null) },
                            onClick = { f.orden = o; menuOrden = false },
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (f.activos > 0) TextButton(onClick = { f.limpiar() }) { Text("Quitar filtros") }
        }
    }
}

@Composable
private fun BotonBarra(
    texto: String,
    icono: ImageVector,
    activo: Boolean,
    contador: Int = 0,
    iconoDetras: Boolean = false,
    alPulsar: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val color = if (activo) cs.onPrimaryContainer else cs.onSurface
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (activo) cs.primaryContainer else cs.surfaceContainerLowest)
            .border(1.dp, if (activo) cs.primary.copy(alpha = .5f) else cs.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(onClick = alPulsar)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!iconoDetras) Icon(icono, null, Modifier.size(18.dp), tint = color)
        Text(texto, Modifier.padding(horizontal = 5.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
        if (contador > 0) Insignia("$contador")
        if (iconoDetras) Icon(icono, null, Modifier.size(18.dp), tint = color)
    }
}

/** Panel de filtros: tipos a la vista y el resto en apartados plegables (como el selector del creador de la web). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelFiltros(f: Filtro, modifier: Modifier = Modifier) {
    fun abierto(k: String) = k in f.desplegados
    fun cambiar(k: String, si: Boolean) { if (si) f.desplegados.add(k) else f.desplegados.remove(k) }
    Tarjeta(modifier.fillMaxWidth(), relleno = PaddingValues(12.dp)) {
        Etiqueta("TIPO")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Tipo.entries.forEach { t ->
                val sel = t.clave in f.tipos
                PildoraTipo(t.clave, sel) { if (sel) f.tipos.remove(t.clave) else if (f.tipos.size < 2) f.tipos.add(t.clave) }
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pildora("✦ Con mega", f.soloMegas) { f.soloMegas = !f.soloMegas }
            Pildora("★ Favoritos", f.soloFavoritos) { f.soloFavoritos = !f.soloFavoritos }
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Desplegable("Rol", Icons.Rounded.Category, abierto("rol"), { cambiar("rol", it) }, activos = f.roles.size) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Rol.entries.forEach { r ->
                        val sel = r in f.roles
                        Pildora(r.nombre, sel) { if (sel) f.roles.remove(r) else f.roles.add(r) }
                    }
                }
                TextoSecundario(
                    "Como en la web: según sus estadísticas base y los movimientos de sus sets más usados.",
                    Modifier.padding(top = 6.dp),
                )
            }
            Desplegable("Generación", Icons.Rounded.History, abierto("gen"), { cambiar("gen", it) }, activos = f.gens.size) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..9).forEach { g ->
                        val sel = g in f.gens
                        Pildora("Gen $g", sel) { if (sel) f.gens.remove(g) else f.gens.add(g) }
                    }
                }
            }
            val nStats = f.minimos.v.count { it > 0 } + (if (f.minTotal > 0) 1 else 0)
            Desplegable("Estadística base mínima", Icons.Rounded.BarChart, abierto("stat"), { cambiar("stat", it) }, activos = nStats) {
                Stat.entries.forEach { s ->
                    DeslizadorMinimo(s.corto, f.minimos[s], 200) { f.minimos = f.minimos.con(s, it) }
                }
                DeslizadorMinimo("Total", f.minTotal, 720, paso = 10) { f.minTotal = it }
            }
        }
    }
}

/** Rótulo pequeño en mayúsculas, como los de la web («TIPO», «REGLAS»…). */
@Composable
fun Etiqueta(t: String, modifier: Modifier = Modifier) {
    Text(
        t, modifier.padding(bottom = 6.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DeslizadorMinimo(nombre: String, valor: Int, max: Int, paso: Int = 5, alCambiar: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(nombre, Modifier.width(44.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = valor.toFloat(),
            onValueChange = { alCambiar(Math.round(it / paso) * paso) },
            valueRange = 0f..max.toFloat(),
            modifier = Modifier.weight(1f),
        )
        Text(if (valor == 0) "—" else "≥ $valor", Modifier.width(52.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Tarjeta de la rejilla: imagen grande sobre un círculo del color de su tipo, nombre, número y tipos. */
@Composable
fun TarjetaPokemon(p: Pokemon, orden: Orden, favorito: Boolean, alPulsar: () -> Unit) {
    val c = colorTipo(p.tipos.first())
    Tarjeta(alPulsar = alPulsar, relleno = PaddingValues(10.dp)) {
        Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.tieneMega) Insignia("✦ MEGA", fondo = ColorMega.copy(alpha = .15f), color = ColorMega)
            Spacer(Modifier.weight(1f))
            if (favorito) Icon(Icons.Rounded.Star, "Favorito", Modifier.size(18.dp), tint = Parte.FAVORITOS.color)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1.25f), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize(.8f).aspectRatio(1f).clip(CircleShape).background(c.copy(alpha = .14f)))
            Sprite(p.sprite, tam = 104.dp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.nombre, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("#${p.dex.toString().padStart(3, '0')}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { FilaTipos(p.tipos, pequeno = true) }
            valorOrden(p, orden)?.let { Text(it, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

private fun valorOrden(p: Pokemon, orden: Orden): String? = when {
    orden.stat != null -> "${orden.stat.corto} ${p.stats[orden.stat]}"
    orden == Orden.TOTAL -> "Total ${p.stats.total}"
    else -> null
}

/** Tarjeta pequeña para el selector del creador de equipos: imagen, nombre y puntitos de sus tipos (como en la web). */
@Composable
fun TarjetaPokemonMini(p: Pokemon, orden: Orden, alPulsar: () -> Unit) {
    Tarjeta(alPulsar = alPulsar, relleno = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sprite(p.sprite, tam = 44.dp)
            Column(Modifier.padding(start = 6.dp).weight(1f)) {
                Text(p.nombre, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                    p.tipos.forEach { PuntoTipo(it) }
                    if (p.tieneMega) Text(" ✦", fontSize = 10.sp, color = ColorMega)
                    valorOrden(p, orden)?.let {
                        Spacer(Modifier.weight(1f))
                        Text(it, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
