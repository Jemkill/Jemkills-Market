package com.catapult.campeones.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.ui.draw.clip
import com.catapult.campeones.datos.Favoritos
import com.catapult.campeones.datos.SetGuardado
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Champions
import com.catapult.campeones.datos.Datos
import com.catapult.campeones.datos.Equipo
import com.catapult.campeones.datos.Equipos
import com.catapult.campeones.datos.Miembro
import com.catapult.campeones.datos.Naturalezas
import com.catapult.campeones.datos.Pokemon
import com.catapult.campeones.datos.Seis
import com.catapult.campeones.datos.SetSugerido
import com.catapult.campeones.datos.Showdown
import com.catapult.campeones.datos.Stat
import com.catapult.campeones.datos.Tipo

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaFicha(pokemonId: Int, nav: Navegador) {
    val d = LocalDatos.current
    val p = d.pokemon(pokemonId) ?: return
    // 0 = forma normal; 1.. = cada mega.
    var forma by rememberSaveable(pokemonId) { mutableStateOf(0) }
    val f = p.megas.getOrNull(forma - 1)
    val tipos = f?.tipos ?: p.tipos
    val stats = f?.stats ?: p.stats
    val habilidades = if (f != null && f.habilidades.isNotEmpty()) f.habilidades else p.habilidades
    var filtroMov by rememberSaveable(pokemonId) { mutableStateOf("") }
    var anadir by remember { mutableStateOf<Miembro?>(null) }

    val ctx = LocalContext.current
    val favoritos = Favoritos.de(ctx)
    val favs by favoritos.pokemon.collectAsState()
    val esFavorito = favs.any { it.id == p.id || it.nombre == p.nombre }
    var guardarSet by remember { mutableStateOf<SetSugerido?>(null) }

    Pantalla(
        f?.nombre ?: p.nombre, nav = nav, grande = false,
        subtitulo = "#${p.dex.toString().padStart(4, '0')} · Gen ${p.generacion}",
        acciones = {
            IconButton(onClick = {
                favoritos.marcar(p, !esFavorito)
                Toast.makeText(ctx, if (esFavorito) "Quitado de Favoritos" else "Añadido a Favoritos", Toast.LENGTH_SHORT).show()
            }) {
                Icon(
                    if (esFavorito) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (esFavorito) "Quitar de favoritos" else "Añadir a favoritos",
                    tint = if (esFavorito) Parte.FAVORITOS.color else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { anadir = Miembro(p.id, nombre = p.nombre, habilidad = p.habilidades.firstOrNull()?.nombre) }) {
                Icon(Icons.Rounded.GroupAdd, "Añadir a un equipo")
            }
        },
    ) { relleno ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding(), bottom = relleno.calculateBottomPadding() + 24.dp)) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(200.dp).clip(CircleShape).background(colorTipo(tipos.first()).copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                        Sprite(f?.sprite ?: p.sprite, tam = 180.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    FilaTipos(tipos)
                    if (p.megas.isNotEmpty()) {
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = forma == 0, onClick = { forma = 0 }, label = { Text("Normal") })
                            p.megas.forEachIndexed { i, m ->
                                FilterChip(selected = forma == i + 1, onClick = { forma = i + 1 }, label = { Text(m.nombre.removePrefix("${p.nombre} ")) })
                            }
                        }
                    }
                }
            }

            item { Seccion("Estadísticas base") }
            item {
                Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(14.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        Text("a nivel ${Champions.NIVEL}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                    }
                    Stat.entries.forEach { s ->
                        // Mínimo: 0 puntos y naturaleza en contra; máximo: 32 puntos y naturaleza a favor.
                        val min = Champions.calcular(stats, Seis.CERO, naturalezaQueBaja(s))[s]
                        val max = Champions.calcular(stats, Seis(List(6) { Champions.PUNTOS_MAXIMOS }), naturalezaQueSube(s))[s]
                        BarraStat(s, stats[s], extra = "$min–$max")
                    }
                    Row(Modifier.padding(top = 4.dp)) {
                        Text("Total", Modifier.width(40.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stats.total.toString(), fontWeight = FontWeight.Bold)
                    }
                    TextoSecundario(
                        "En Champions no hay IVs ni EVs: se reparten ${Champions.PUNTOS_TOTALES} puntos (hasta ${Champions.PUNTOS_MAXIMOS} por estadística) y cada punto suma 1. El rango va de 0 puntos con naturaleza en contra a 32 con naturaleza a favor.",
                        Modifier.padding(top = 6.dp),
                    )
                }
            }

            item { Seccion("Defensas") }
            item { Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(14.dp)) { TablaDefensas(tipos) } }

            item { Seccion("Habilidades") }
            items(habilidades) { h ->
                Tarjeta(Modifier.fillMaxWidth().padding(vertical = 4.dp), relleno = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(d.nombreHabilidad(h.nombre), fontWeight = FontWeight.SemiBold)
                        if (d.nombreHabilidad(h.nombre) != h.nombre) Text("  ${h.nombre}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (h.oculta) Text("  · oculta", fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary)
                    }
                    TextoSecundario(d.descripcionHabilidad(h))
                }
            }

            val sets = d.sets[p.id].orEmpty()
            if (sets.isNotEmpty()) {
                item { Seccion("Sets sugeridos") }
                items(sets) { s -> TarjetaSet(p, s, alGuardar = { guardarSet = s }) { anadir = miembroDeSet(p, s, d) } }
            }

            item {
                Column {
                    Seccion("Movimientos (${p.movimientos.size})")
                    CampoBusqueda(filtroMov, { filtroMov = it }, "Filtrar por nombre o tipo")
                    Spacer(Modifier.height(6.dp))
                }
            }
            val q = Datos.normalizar(filtroMov)
            val movs = p.movimientos.mapNotNull { d.movimientos[it] }
                .filter { m -> q.isEmpty() || Datos.normalizar(d.nombreMovimiento(m.nombre) + m.nombre + nombreTipo(m.tipo) + nombreCategoria(m.categoria)).contains(q) }
                .sortedBy { d.nombreMovimiento(it.nombre) }
            items(movs, key = { it.nombre }) { m -> FilaMovimiento(m.nombre) }
        }
    }

    anadir?.let { m -> DialogoAnadirAEquipo(m, nav) { anadir = null } }
    guardarSet?.let { s ->
        DialogoNombre("Guardar en favoritos", s.nombre, "Guardar") { nombre ->
            guardarSet = null
            if (nombre != null) {
                favoritos.guardarSet(SetGuardado(nombre = nombre, miembro = miembroDeSet(p, s, d)), p)
                Toast.makeText(ctx, "Guardado en Favoritos", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private fun naturalezaQueSube(s: Stat) = Naturalezas.todas.firstOrNull { Naturalezas.efecto(it)?.first == s } ?: "Hardy"
private fun naturalezaQueBaja(s: Stat) = Naturalezas.todas.firstOrNull { Naturalezas.efecto(it)?.second == s } ?: "Hardy"

fun miembroDeSet(p: Pokemon, s: SetSugerido, d: Datos) = Miembro(
    pokemonId = p.id,
    nombre = p.nombre,
    objeto = s.objeto?.takeIf { o -> d.objeto(o) != null },
    habilidad = s.habilidad ?: p.habilidades.firstOrNull()?.nombre,
    naturaleza = s.naturaleza,
    movimientos = s.movimientos.filter { it in d.movimientos }.take(4),
    puntos = Showdown.ajustarPuntos(s.puntos),
)

@Composable
fun FilaMovimiento(nombre: String, modifier: Modifier = Modifier, siempreDescripcion: Boolean = false, alPulsar: (() -> Unit)? = null) {
    val d = LocalDatos.current
    val m = d.movimientos[nombre] ?: return
    var abierto by remember { mutableStateOf(false) }
    val pulsable = when {
        alPulsar != null -> Modifier.clickable(onClick = alPulsar)
        // Dentro de una lista para elegir, el toque lo recoge la lista.
        siempreDescripcion -> Modifier
        else -> Modifier.clickable { abierto = !abierto }
    }
    Column(modifier.fillMaxWidth().then(pulsable).padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.nombreMovimiento(nombre), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                    ChipTipo(m.tipo, pequeno = true)
                    ChipCategoria(m.categoria)
                    if (m.prioridad != 0) Text("Prioridad ${if (m.prioridad > 0) "+" else ""}${m.prioridad}", fontSize = 10.sp, color = MaterialTheme.colorScheme.tertiary)
                    if (m.objetivo in setOf("allAdjacentFoes", "allAdjacent")) Text("En área", fontSize = 10.sp, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(m.potencia?.toString() ?: "—", fontWeight = FontWeight.Bold)
                Text("${m.precision?.let { "$it %" } ?: "—"} · ${m.pp ?: "?"} PP", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (abierto || siempreDescripcion) TextoSecundario(d.descripcionMovimiento(nombre), Modifier.padding(top = 4.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TablaDefensas(tipos: List<String>) {
    val grupos = Tipo.entries.groupBy { Tipo.eficacia(it, tipos) }
    val filas = listOf(4.0 to "×4", 2.0 to "×2", 0.5 to "×½", 0.25 to "×¼", 0.0 to "×0")
    Column {
        filas.forEach { (mult, etiqueta) ->
            val ts = grupos[mult].orEmpty()
            if (ts.isNotEmpty()) {
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        etiqueta, Modifier.width(40.dp), fontWeight = FontWeight.Bold,
                        color = if (mult > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ts.forEach { ChipTipo(it.clave, pequeno = true) }
                    }
                }
            }
        }
    }
}

@Composable
fun TarjetaSet(p: Pokemon, s: SetSugerido, alGuardar: () -> Unit, alAnadir: () -> Unit) {
    val d = LocalDatos.current
    Tarjeta(Modifier.fillMaxWidth().padding(vertical = 4.dp), relleno = PaddingValues(0.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.nombre, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = alGuardar) { Icon(Icons.Rounded.StarBorder, "Guardar en favoritos", tint = Parte.FAVORITOS.color) }
                FilledTonalButton(onClick = alAnadir, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(Icons.Rounded.Add, null)
                    Text("Equipo")
                }
            }
            val lineas = listOfNotNull(
                s.objeto?.let { "Objeto: ${d.nombreObjeto(it)}" },
                s.habilidad?.let { "Habilidad: ${d.nombreHabilidad(it)}" },
                "Naturaleza: ${d.nombreNaturaleza(s.naturaleza)}${textoNaturaleza(s.naturaleza)}",
                "Puntos: " + Stat.entries.filter { s.puntos[it] > 0 }.joinToString(" / ") { "${s.puntos[it]} ${it.corto}" },
            )
            lineas.forEach { TextoSecundario(it) }
            Spacer(Modifier.height(4.dp))
            s.movimientos.forEach { Text("• ${d.nombreMovimiento(it)}", fontSize = 14.sp) }
        }
    }
}

fun textoNaturaleza(n: String): String {
    val e = Naturalezas.efecto(n) ?: return " (neutra)"
    return " (+${e.first.corto} −${e.second.corto})"
}

/** Elegir a qué equipo va un Pokémon (o crear uno nuevo) y abrirlo. */
@Composable
fun DialogoAnadirAEquipo(m: Miembro, nav: Navegador, alCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val equipos = Equipos.de(ctx)
    val lista by equipos.lista.collectAsState()
    fun meter(e: Equipo) {
        val hueco = e.miembros.indexOfFirst { it == null }
        if (hueco < 0) {
            Toast.makeText(ctx, "«${e.nombre}» ya tiene 6 Pokémon", Toast.LENGTH_SHORT).show()
            return
        }
        val p = d.pokemonDe(m)
        if (p != null && e.llenos.any { d.pokemonDe(it)?.dex == p.dex }) {
            Toast.makeText(ctx, "Ojo: «${e.nombre}» ya tiene un ${p.nombre}", Toast.LENGTH_SHORT).show()
        }
        equipos.guardar(e.copy(miembros = e.miembros.toMutableList().also { it[hueco] = m }))
        alCerrar()
        nav.abrir(Ruta.Equipo(e.id))
        nav.abrir(Ruta.Miembro(e.id, hueco))
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Añadir a un equipo") },
        text = {
            LazyColumn {
                item {
                    Text(
                        "+ Equipo nuevo", Modifier.fillMaxWidth().clickable { meter(Equipo()) }.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                    )
                }
                items(lista.sortedByDescending { it.modificado }, key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().clickable { meter(e) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.nombre, fontWeight = FontWeight.SemiBold)
                            TextoSecundario("${e.llenos.size}/6")
                        }
                        e.llenos.take(6).forEach { mm -> Sprite(d.pokemonDe(mm)?.sprite, tam = 28.dp) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}
