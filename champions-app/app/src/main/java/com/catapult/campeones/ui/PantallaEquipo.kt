package com.catapult.campeones.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Champions
import com.catapult.campeones.datos.Datos
import com.catapult.campeones.datos.Equipo
import com.catapult.campeones.datos.Equipos
import com.catapult.campeones.datos.Miembro
import com.catapult.campeones.datos.Seis
import com.catapult.campeones.datos.Showdown
import com.catapult.campeones.datos.Stat
import com.catapult.campeones.datos.Tipo

/** Cómo queda un miembro en combate: con su mega si lleva la piedra. */
class Calculado(val m: Miembro, d: Datos) {
    val pokemon = d.pokemonDe(m)
    val mega = pokemon?.let { d.megaPara(it, m.objeto) }
    val nombre = mega?.nombre ?: pokemon?.nombre ?: m.nombre ?: "?"
    /** El Pokémon ya no está en la regulación actual. */
    val fuera = pokemon == null
    val sprite = mega?.sprite ?: pokemon?.sprite
    val tipos = mega?.tipos ?: pokemon?.tipos.orEmpty()
    val stats: Seis = pokemon?.let { Champions.calcular(it.stats, m.puntos, m.naturaleza) } ?: Seis.CERO
    val statsMega: Seis? = mega?.let { Champions.calcular(it.stats, m.puntos, m.naturaleza) }
}

/** Avisos del equipo según las reglas del formato. */
fun avisos(e: Equipo, d: Datos): List<String> {
    val r = mutableListOf<String>()
    val llenos = e.llenos
    llenos.filter { d.pokemonDe(it) == null }.forEach {
        r += "${it.mote ?: it.nombre ?: "Un Pokémon"} ya no está en la regulación${d.regulacion?.codigo?.let { c -> " $c" }.orEmpty()}: cámbialo"
    }
    val especies = llenos.mapNotNull { d.pokemonDe(it) }
    especies.groupBy { it.dex }.filter { it.value.size > 1 }.forEach { (_, ps) ->
        r += "Pokémon repetido: ${ps.first().nombre} (no se permite repetir especie)"
    }
    llenos.mapNotNull { it.objeto }.groupBy { it }.filter { it.value.size > 1 }.forEach { (o, _) ->
        r += "Objeto repetido: ${d.nombreObjeto(o)} (no se permite repetir objeto)"
    }
    val megas = llenos.count { m -> d.pokemonDe(m)?.let { d.megaPara(it, m.objeto) } != null }
    if (megas > 1) r += "$megas megapiedras: solo se puede megaevolucionar una vez por combate"
    llenos.forEach { m ->
        val p = d.pokemonDe(m) ?: return@forEach
        val nombre = m.mote ?: p.nombre
        if (m.movimientos.size < 4) r += "$nombre: le faltan movimientos (${m.movimientos.size}/4)"
        m.movimientos.filter { it !in p.movimientos }.forEach { r += "$nombre: no aprende ${d.nombreMovimiento(it)}" }
        if (m.puntos.total < Champions.PUNTOS_TOTALES) r += "$nombre: quedan ${Champions.PUNTOS_TOTALES - m.puntos.total} puntos sin repartir"
        val o = d.objeto(m.objeto)
        if (m.objeto == null) r += "$nombre: sin objeto"
        else if (o == null || d.objetosEquipables.none { it.nombre == m.objeto })
            r += "$nombre: ${d.nombreObjeto(m.objeto)} ya no está permitido"
        if (o != null && o.megaPiedra && d.megaPara(p, o.nombre) == null) r += "$nombre: ${d.nombreObjeto(o.nombre)} no es su megapiedra"
    }
    if (llenos.size < 6) r += "El equipo tiene ${llenos.size} de 6 Pokémon"
    return r
}

@Composable
fun PantallaEquipo(equipoId: String, nav: Navegador) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val equipos = Equipos.de(ctx)
    val lista by equipos.lista.collectAsState()
    val e = lista.firstOrNull { it.id == equipoId } ?: return
    var menu by remember { mutableStateOf(false) }
    var renombrar by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    var exportar by remember { mutableStateOf(false) }
    val calc = remember(e) { e.miembros.map { m -> m?.let { Calculado(it, d) } } }

    Pantalla(
        e.nombre, nav = nav, grande = false, alPulsarTitulo = { renombrar = true },
        subtitulo = "${e.llenos.size}/6 · ${if (e.dobles) "Dobles" else "Individual"}",
        acciones = {
                    IconButton(onClick = {
                        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, e.nombre)
                            .putExtra(Intent.EXTRA_TEXT, Showdown.exportar(e, d))
                        ctx.startActivity(Intent.createChooser(i, "Compartir equipo"))
                    }) { Icon(Icons.Rounded.Share, "Compartir") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Más") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Cambiar nombre") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; renombrar = true })
                            DropdownMenuItem(text = { Text("Ver texto (Showdown)") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { menu = false; exportar = true })
                            DropdownMenuItem(text = { Text("Duplicar") }, leadingIcon = { Icon(Icons.Rounded.FileCopy, null) }, onClick = {
                                menu = false
                                val copia = e.copy(id = java.util.UUID.randomUUID().toString(), nombre = "${e.nombre} (copia)")
                                equipos.guardar(copia)
                                nav.sustituir(Ruta.Equipo(copia.id))
                            })
                            DropdownMenuItem(text = { Text("Borrar equipo") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; borrar = true })
                        }
                    }
                },
    ) { relleno ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding(), bottom = relleno.calculateBottomPadding() + 32.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    Pildora("Dobles (VGC)", e.dobles) { equipos.guardar(e.copy(dobles = true)) }
                    Pildora("Individual", !e.dobles) { equipos.guardar(e.copy(dobles = false)) }
                }
            }
            items(3) { fila ->
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0..1) {
                        val hueco = fila * 2 + col
                        TarjetaHueco(calc[hueco], Modifier.weight(1f)) {
                            val c = calc[hueco]
                            nav.abrir(if (c == null || c.fuera) Ruta.Elegir(e.id, hueco) else Ruta.Miembro(e.id, hueco))
                        }
                    }
                }
            }
            item {
                Text(
                    if (e.dobles) "Dobles: llevas 6 y eliges 4 · nivel 50" else "Individual: llevas 6 y eliges 3 · nivel 50",
                    Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val llenos = calc.filterNotNull()
            val av = avisos(e, d)
            if (av.isNotEmpty() && llenos.isNotEmpty()) {
                item { Seccion("Revisar") }
                items(av) { a ->
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, null, Modifier.padding(end = 6.dp).width(18.dp), tint = MaterialTheme.colorScheme.tertiary)
                        Text(a, fontSize = 13.sp)
                    }
                }
            }
            if (llenos.isNotEmpty()) {
                item {
                    Column {
                        Seccion("Debilidades del equipo")
                        Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(14.dp)) {
                        TextoSecundario("Para cada tipo de ataque: cuántos son débiles (rojo) y cuántos lo resisten o son inmunes (verde). Con megapiedra se cuenta la mega.")
                        Spacer(Modifier.height(8.dp))
                        TablaEquipoDefensa(llenos)
                        }
                    }
                }
                item {
                    Column {
                        Seccion("Cobertura ofensiva")
                        Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(14.dp)) {
                        TextoSecundario("Cuántos Pokémon del equipo tienen un ataque supereficaz contra cada tipo.")
                        Spacer(Modifier.height(8.dp))
                        TablaCobertura(llenos, d)
                        }
                    }
                }
                item {
                    Column {
                        Seccion("Velocidad")
                        Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(14.dp)) {
                        val orden = llenos.sortedByDescending { (it.statsMega ?: it.stats)[Stat.VEL] }
                        orden.forEach { c ->
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Sprite(c.sprite, tam = 32.dp)
                                Text(c.m.mote ?: c.nombre, Modifier.weight(1f).padding(start = 8.dp))
                                if (c.statsMega != null && c.statsMega[Stat.VEL] != c.stats[Stat.VEL]) {
                                    TextoSecundario("${c.stats[Stat.VEL]} → ", Modifier.padding(end = 2.dp))
                                }
                                Text("${(c.statsMega ?: c.stats)[Stat.VEL]}", fontWeight = FontWeight.Bold)
                            }
                        }
                        TextoSecundario("Velocidad real a nivel 50 con sus puntos y naturaleza (sin Viento Afín, Espacio Raro ni objetos).", Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }

    if (renombrar) {
        var texto by remember { mutableStateOf(e.nombre) }
        AlertDialog(
            onDismissRequest = { renombrar = false },
            title = { Text("Nombre del equipo") },
            text = { OutlinedTextField(texto, { texto = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { equipos.guardar(e.copy(nombre = texto.ifBlank { e.nombre })); renombrar = false }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { renombrar = false }) { Text("Cancelar") } },
        )
    }
    if (borrar) {
        AlertDialog(
            onDismissRequest = { borrar = false },
            title = { Text("¿Borrar «${e.nombre}»?") },
            text = { Text("No se puede deshacer.") },
            confirmButton = { TextButton(onClick = { borrar = false; nav.volver(); equipos.borrar(e.id) }) { Text("Borrar") } },
            dismissButton = { TextButton(onClick = { borrar = false }) { Text("Cancelar") } },
        )
    }
    if (exportar) {
        val texto = remember(e) { Showdown.exportar(e, d) }
        AlertDialog(
            onDismissRequest = { exportar = false },
            title = { Text("Texto del equipo") },
            text = {
                OutlinedTextField(
                    texto, {}, readOnly = true, modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                )
            },
            confirmButton = { TextButton(onClick = { copiar(ctx, texto); exportar = false }) { Text("Copiar") } },
            dismissButton = { TextButton(onClick = { exportar = false }) { Text("Cerrar") } },
        )
    }
}

@Composable
private fun TarjetaHueco(c: Calculado?, modifier: Modifier, alPulsar: () -> Unit) {
    val d = LocalDatos.current
    Card(
        modifier.heightIn(min = 150.dp).clickable(onClick = alPulsar),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (c == null) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        if (c == null) {
            Box(Modifier.fillMaxWidth().heightIn(min = 150.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Añadir", color = MaterialTheme.colorScheme.primary)
                }
            }
            return@Card
        }
        if (c.fuera) {
            Column(Modifier.fillMaxWidth().heightIn(min = 150.dp).padding(12.dp), verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                Text(c.m.mote ?: c.nombre, fontWeight = FontWeight.Bold)
                Text("Ya no está en la regulación. Toca para cambiarlo.", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
            return@Card
        }
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(colorTipo(c.tipos.first()).copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                    Sprite(c.sprite, tam = 50.dp)
                }
                Column(Modifier.padding(start = 6.dp)) {
                    Text(c.m.mote ?: c.nombre, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    FilaTipos(c.tipos, pequeno = true)
                }
            }
            c.m.objeto?.let { Text(d.nombreObjeto(it), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            c.m.movimientos.forEach { mv ->
                Text("• ${d.nombreMovimiento(mv)}", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TablaEquipoDefensa(llenos: List<Calculado>) {
    val filas = Tipo.entries.map { t ->
        val mult = llenos.map { Tipo.eficacia(t, it.tipos) }
        Triple(t, mult.count { it > 1 }, mult.count { it < 1 })
    }
    Rejilla(filas) { (t, debiles, resisten) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipTipo(t.clave, Modifier.width(82.dp), pequeno = true)
            Numero(debiles, Color(0xFFE53935), Modifier.padding(start = 8.dp))
            Numero(resisten, Color(0xFF43A047), Modifier.padding(start = 6.dp))
            if (debiles >= 3 && debiles > resisten) Icon(Icons.Rounded.WarningAmber, "Peligro", Modifier.padding(start = 4.dp).width(16.dp), tint = Color(0xFFE53935))
        }
    }
}

@Composable
private fun TablaCobertura(llenos: List<Calculado>, d: Datos) {
    val filas = Tipo.entries.map { t ->
        t to llenos.count { c ->
            c.m.movimientos.mapNotNull { d.movimientos[it] }
                .filter { it.categoria != "status" && it.potencia != null }
                .any { m -> (Tipo.de(m.tipo)?.let { Tipo.eficacia(it, t) } ?: 1.0) > 1.0 }
        }
    }
    Rejilla(filas) { (t, n) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipTipo(t.clave, Modifier.width(82.dp), pequeno = true)
            Numero(n, if (n == 0) Color(0xFFE53935) else Color(0xFF43A047), Modifier.padding(start = 8.dp))
        }
    }
    val sinCubrir = filas.filter { it.second == 0 }.map { it.first.nombre }
    if (sinCubrir.isNotEmpty()) TextoSecundario("Sin ataque supereficaz contra: ${sinCubrir.joinToString(", ")}", Modifier.padding(top = 6.dp))
}

@Composable
private fun Numero(n: Int, color: Color, modifier: Modifier = Modifier) {
    Text(
        n.toString(), modifier.width(22.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
        color = if (n == 0) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .5f) else color,
    )
}

/** Dos columnas de filas. */
@Composable
private fun <T> Rejilla(elementos: List<T>, celda: @Composable (T) -> Unit) {
    Column {
        elementos.chunked(2).forEach { par ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                par.forEach { Box(Modifier.weight(1f)) { celda(it) } }
                if (par.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
