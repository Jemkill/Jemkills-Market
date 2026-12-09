package com.catapult.campeones.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Champions
import com.catapult.campeones.datos.Equipos
import com.catapult.campeones.datos.Miembro
import com.catapult.campeones.datos.Naturalezas
import com.catapult.campeones.datos.Objeto
import com.catapult.campeones.datos.Stat

private enum class Dialogo { HABILIDAD, OBJETO, NATURALEZA, SETS, MOV0, MOV1, MOV2, MOV3 }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaMiembro(equipoId: String, hueco: Int, nav: Navegador) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val equipos = Equipos.de(ctx)
    val lista by equipos.lista.collectAsState()
    val e = lista.firstOrNull { it.id == equipoId } ?: return
    val m = e.miembros.getOrNull(hueco) ?: return
    val p = d.pokemonDe(m)
    if (p == null) {
        // Ya no está en la regulación: se elige otro para ese hueco.
        LaunchedEffect(Unit) { nav.sustituir(Ruta.Elegir(equipoId, hueco)) }
        return
    }
    val c = Calculado(m, d)
    var dialogo by remember { mutableStateOf<Dialogo?>(null) }
    var quitar by remember { mutableStateOf(false) }

    fun cambiar(nuevo: Miembro) = equipos.guardar(e.copy(miembros = e.miembros.toMutableList().also { it[hueco] = nuevo }))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(c.nombre) },
                navigationIcon = { IconButton(onClick = nav::volver) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") } },
                actions = {
                    IconButton(onClick = { nav.abrir(Ruta.Ficha(p.id)) }) { Icon(Icons.Rounded.Info, "Ficha") }
                    IconButton(onClick = { nav.sustituir(Ruta.Elegir(equipoId, hueco)) }) { Icon(Icons.Rounded.SwapHoriz, "Cambiar Pokémon") }
                    IconButton(onClick = { quitar = true }) { Icon(Icons.Rounded.Delete, "Quitar del equipo") }
                },
            )
        },
    ) { relleno ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding(), bottom = relleno.calculateBottomPadding() + 32.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sprite(c.sprite, tam = 110.dp)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(c.nombre, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        FilaTipos(c.tipos)
                        if (c.mega != null) TextoSecundario("Megaevoluciona con ${d.nombreObjeto(m.objeto.orEmpty())}", Modifier.padding(top = 4.dp))
                        if (d.sets[p.id].orEmpty().isNotEmpty()) {
                            FilledTonalButton(onClick = { dialogo = Dialogo.SETS }, modifier = Modifier.padding(top = 8.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                                Text("  Cargar set sugerido")
                            }
                        }
                    }
                }
            }

            item {
                Column {
                    Seccion("Configuración")
                    val habilidad = m.habilidad
                    Opcion("Habilidad", habilidad?.let { d.nombreHabilidad(it) } ?: "Elegir") { dialogo = Dialogo.HABILIDAD }
                    if (c.mega != null) {
                        c.mega.habilidades.firstOrNull()?.let {
                            TextoSecundario("Al megaevolucionar pasa a tener ${d.nombreHabilidad(it.nombre)}", Modifier.padding(start = 4.dp, bottom = 4.dp))
                        }
                    }
                    Opcion("Objeto", m.objeto?.let { d.nombreObjeto(it) } ?: "Ninguno") { dialogo = Dialogo.OBJETO }
                    Opcion("Naturaleza", d.nombreNaturaleza(m.naturaleza) + textoNaturaleza(m.naturaleza)) { dialogo = Dialogo.NATURALEZA }
                }
            }

            item { Seccion("Movimientos") }
            items(4) { i ->
                val mv = m.movimientos.getOrNull(i)
                val dlg = Dialogo.entries[Dialogo.MOV0.ordinal + i]
                Column {
                    if (mv == null) {
                        Opcion("Movimiento ${i + 1}", "Elegir") { dialogo = dlg }
                    } else {
                        Row(Modifier.fillMaxWidth().clickable { dialogo = dlg }, verticalAlignment = Alignment.CenterVertically) {
                            FilaMovimiento(mv, Modifier.weight(1f), alPulsar = { dialogo = dlg })
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (mv !in p.movimientos) TextoSecundario("⚠ No lo aprende en Champions")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
                    }
                }
            }

            item {
                Column {
                    val usados = m.puntos.total
                    val quedan = Champions.PUNTOS_TOTALES - usados
                    Seccion("Puntos de estadística") {
                        Text(
                            "$usados / ${Champions.PUNTOS_TOTALES}", fontWeight = FontWeight.Bold,
                            color = if (quedan == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        )
                    }
                    TextoSecundario("Hasta ${Champions.PUNTOS_MAXIMOS} por estadística; cada punto suma 1 a nivel ${Champions.NIVEL}. A la derecha, la estadística final${if (c.statsMega != null) " (y con la mega)" else ""}.")
                    Spacer(Modifier.height(6.dp))
                    val efecto = Naturalezas.efecto(m.naturaleza)
                    Stat.entries.forEach { s ->
                        val valor = m.puntos[s]
                        fun poner(n: Int) {
                            val maximo = minOf(Champions.PUNTOS_MAXIMOS, valor + quedan)
                            cambiar(m.copy(puntos = m.puntos.con(s, n.coerceIn(0, maximo))))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                s.corto + when (s) { efecto?.first -> "+"; efecto?.second -> "−"; else -> "" },
                                Modifier.width(42.dp), fontSize = 13.sp,
                                color = when (s) {
                                    efecto?.first -> MaterialTheme.colorScheme.primary
                                    efecto?.second -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (efecto != null && (s == efecto.first || s == efecto.second)) FontWeight.Bold else null,
                            )
                            IconButton(onClick = { poner(valor - 1) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Remove, "Menos") }
                            Slider(
                                value = valor.toFloat(),
                                onValueChange = { poner(Math.round(it)) },
                                valueRange = 0f..Champions.PUNTOS_MAXIMOS.toFloat(),
                                steps = Champions.PUNTOS_MAXIMOS - 1,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { poner(valor + 1) }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, "Más") }
                            Text(valor.toString(), Modifier.width(24.dp), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Column(Modifier.width(56.dp), horizontalAlignment = Alignment.End) {
                                Text(c.stats[s].toString(), fontWeight = FontWeight.Bold)
                                c.statsMega?.let { sm -> if (sm[s] != c.stats[s]) Text("M: ${sm[s]}", fontSize = 11.sp, color = MaterialTheme.colorScheme.tertiary) }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        OutlinedButton(onClick = { cambiar(m.copy(puntos = com.catapult.campeones.datos.Seis.CERO)) }) { Text("Poner a 0") }
                    }
                }
            }
        }
    }

    when (dialogo) {
        Dialogo.HABILIDAD -> {
            val habs = p.habilidades
            DialogoLista("Habilidad", habs, { d.nombreHabilidad(it.nombre) + " " + it.nombre }, { dialogo = null }, {
                cambiar(m.copy(habilidad = it.nombre)); dialogo = null
            }) { h ->
                Column {
                    Text(d.nombreHabilidad(h.nombre) + if (h.oculta) "  · oculta" else "", fontWeight = FontWeight.SemiBold)
                    TextoSecundario(d.descripcionHabilidad(h))
                }
            }
        }
        Dialogo.OBJETO -> {
            val propias = d.megapiedrasDe(p)
            val resto = d.objetosEquipables.filter { !it.megaPiedra }
            val opciones: List<Objeto?> = listOf<Objeto?>(null) + propias + resto
            val usados = e.llenos.filterIndexed { _, mm -> mm !== m }.mapNotNull { it.objeto }.toSet()
            DialogoLista("Objeto", opciones, { o -> o?.let { d.nombreObjeto(it.nombre) + " " + it.nombre } ?: "ninguno" }, { dialogo = null }, {
                cambiar(m.copy(objeto = it?.nombre)); dialogo = null
            }) { o ->
                if (o == null) Text("Ninguno", fontWeight = FontWeight.SemiBold)
                else Column {
                    Row {
                        Text(d.nombreObjeto(o.nombre), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (o.nombre in usados) Text("ya en el equipo", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                    }
                    TextoSecundario(d.descripcionObjeto(o), maxLineas = 3)
                }
            }
        }
        Dialogo.NATURALEZA -> {
            DialogoLista("Naturaleza", Naturalezas.todas, { d.nombreNaturaleza(it) + " " + it }, { dialogo = null }, {
                cambiar(m.copy(naturaleza = it)); dialogo = null
            }) { n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d.nombreNaturaleza(n), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    val ef = Naturalezas.efecto(n)
                    if (ef == null) TextoSecundario("neutra") else {
                        Text("+${ef.first.corto}", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        Text("  −${ef.second.corto}", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
            }
        }
        Dialogo.SETS -> {
            val sets = d.sets[p.id].orEmpty()
            DialogoLista("Sets sugeridos", sets, { it.nombre }, { dialogo = null }, {
                cambiar(miembroDeSet(p, it, d).copy(mote = m.mote)); dialogo = null
            }) { s ->
                Column {
                    Text(s.nombre, fontWeight = FontWeight.SemiBold)
                    TextoSecundario(listOfNotNull(s.objeto?.let { d.nombreObjeto(it) }, s.habilidad?.let { d.nombreHabilidad(it) }, d.nombreNaturaleza(s.naturaleza)).joinToString(" · "))
                    TextoSecundario(s.movimientos.joinToString(" / ") { d.nombreMovimiento(it) })
                }
            }
        }
        Dialogo.MOV0, Dialogo.MOV1, Dialogo.MOV2, Dialogo.MOV3 -> {
            val i = dialogo!!.ordinal - Dialogo.MOV0.ordinal
            val otros = m.movimientos.filterIndexed { j, _ -> j != i }.toSet()
            val opciones: List<String?> = listOf<String?>(null) + p.movimientos.filter { it !in otros }
                .sortedBy { d.nombreMovimiento(it) }
            DialogoLista(
                "Movimiento ${i + 1}", opciones,
                { mv -> mv?.let { val x = d.movimientos[it]; d.nombreMovimiento(it) + " " + it + " " + nombreTipo(x?.tipo.orEmpty()) + " " + nombreCategoria(x?.categoria.orEmpty()) } ?: "quitar" },
                { dialogo = null },
                { mv ->
                    val nuevos = m.movimientos.toMutableList()
                    when {
                        mv == null -> if (i < nuevos.size) nuevos.removeAt(i)
                        i < nuevos.size -> nuevos[i] = mv
                        else -> nuevos.add(mv)
                    }
                    cambiar(m.copy(movimientos = nuevos)); dialogo = null
                },
            ) { mv ->
                if (mv == null) Text("Quitar movimiento", color = MaterialTheme.colorScheme.error)
                else FilaMovimiento(mv, siempreDescripcion = true)
            }
        }
        null -> {}
    }

    if (quitar) {
        AlertDialog(
            onDismissRequest = { quitar = false },
            title = { Text("¿Quitar a ${c.nombre} del equipo?") },
            confirmButton = {
                TextButton(onClick = {
                    quitar = false
                    nav.volver()
                    equipos.guardar(e.copy(miembros = e.miembros.toMutableList().also { it[hueco] = null }))
                }) { Text("Quitar") }
            },
            dismissButton = { TextButton(onClick = { quitar = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Opcion(titulo: String, valor: String, alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, Modifier.width(110.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaElegirPokemon(equipoId: String, hueco: Int, nav: Navegador) {
    val ctx = LocalContext.current
    val equipos = Equipos.de(ctx)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Elegir Pokémon") },
                navigationIcon = { IconButton(onClick = nav::volver) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") } },
            )
        },
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) {
            PantallaPokedex(conBarraEstado = false) { p ->
                val e = equipos.equipo(equipoId) ?: return@PantallaPokedex
                val anterior = e.miembros.getOrNull(hueco)
                val nuevo = Miembro(pokemonId = p.id, nombre = p.nombre, habilidad = p.habilidades.firstOrNull()?.nombre,
                    // Al cambiar de Pokémon se conserva lo que sirva (naturaleza y puntos).
                    naturaleza = anterior?.naturaleza ?: "Hardy", puntos = anterior?.puntos ?: com.catapult.campeones.datos.Seis.CERO)
                equipos.guardar(e.copy(miembros = e.miembros.toMutableList().also { it[hueco] = nuevo }))
                nav.sustituir(Ruta.Miembro(equipoId, hueco))
            }
        }
    }
}
