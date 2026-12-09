package com.catapult.campeones.ui

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Favoritos
import com.catapult.campeones.datos.Miembro
import com.catapult.campeones.datos.Pokemon
import com.catapult.campeones.datos.SetGuardado
import com.catapult.campeones.datos.Showdown

/**
 * Pestaña Favoritos: los Pokémon marcados con la estrella y, debajo de cada uno, sus sets guardados.
 * Desde aquí un set se mete en un equipo con un toque.
 */
@Composable
fun PantallaFavoritos(nav: Navegador, irAPokedex: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val favoritos = Favoritos.de(ctx)
    val favs by favoritos.pokemon.collectAsState()
    val sets by favoritos.sets.collectAsState()
    var importar by remember { mutableStateOf(false) }
    var anadir by remember { mutableStateOf<Miembro?>(null) }

    // Pokémon con estrella o con algún set, en orden de Pokédex.
    val conSets = sets.mapNotNull { d.pokemonDe(it.miembro) }
    val marcados = favs.mapNotNull { d.pokemonDe(Miembro(it.id, nombre = it.nombre)) }
    val pokemon = (marcados + conSets).distinctBy { it.id }.sortedBy { it.dex }
    val huerfanos = sets.filter { d.pokemonDe(it.miembro) == null }

    Pantalla(
        Parte.FAVORITOS.titulo, modifier, icono = Parte.FAVORITOS.icono,
        subtitulo = if (pokemon.isEmpty()) null else "${pokemon.size} Pokémon · ${sets.size} sets guardados",
        acciones = { IconButton(onClick = { importar = true }) { Icon(Icons.Rounded.ContentPaste, "Importar set") } },
    ) { relleno ->
        if (pokemon.isEmpty() && huerfanos.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(relleno)) {
                Vacio(
                    Icons.Rounded.StarBorder, "Sin favoritos todavía",
                    "Pulsa la estrella en la ficha de un Pokémon o guarda uno de sus sets. También puedes importar un set " +
                        "copiado de Showdown con el botón de arriba.",
                    boton = "Ir a la Pokédex", alPulsar = irAPokedex,
                )
            }
            return@Pantalla
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding() + 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(pokemon, key = { it.id }) { p ->
                TarjetaFavorito(
                    p,
                    sets.filter { d.pokemonDe(it.miembro)?.id == p.id },
                    marcado = favs.any { it.id == p.id || it.nombre == p.nombre },
                    nav = nav,
                    alAnadir = { anadir = it },
                )
            }
            if (huerfanos.isNotEmpty()) {
                item {
                    Tarjeta(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = MaterialTheme.colorScheme.error)
                            Text("  Ya no están en la regulación", fontWeight = FontWeight.Bold)
                        }
                        huerfanos.forEach { s ->
                            Text(
                                "${s.nombre} · ${s.miembro.nombre ?: "?"}",
                                Modifier.fillMaxWidth().clickable { nav.abrir(Ruta.Set(s.id)) }.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (importar) {
        DialogoImportar(
            textoInicial = leerPortapapeles(ctx).takeIf { it.contains("Ability:") || it.contains(" @ ") }.orEmpty(),
            titulo = "Importar sets",
            explicacion = "Pega uno o varios Pokémon en formato Showdown. Cada uno se guarda como un set en Favoritos.",
            alCerrar = { importar = false },
        ) { nombre, texto ->
            val r = Showdown.importar(texto, d)
            if (r.miembros.isEmpty()) {
                Toast.makeText(ctx, "No se ha reconocido ningún Pokémon", Toast.LENGTH_LONG).show()
                return@DialogoImportar
            }
            r.miembros.forEach { m ->
                val n = if (nombre.isNotBlank() && r.miembros.size == 1) nombre else nombreSetPorDefecto(m, d)
                favoritos.guardarSet(SetGuardado(nombre = n, miembro = m), d.pokemonDe(m))
            }
            importar = false
            Toast.makeText(ctx, if (r.miembros.size == 1) "Set guardado" else "${r.miembros.size} sets guardados", Toast.LENGTH_SHORT).show()
            if (r.avisos.isNotEmpty()) Toast.makeText(ctx, r.avisos.joinToString("\n"), Toast.LENGTH_LONG).show()
        }
    }
    anadir?.let { m -> DialogoAnadirAEquipo(m, nav) { anadir = null } }
}

@Composable
private fun TarjetaFavorito(
    p: Pokemon,
    sets: List<SetGuardado>,
    marcado: Boolean,
    nav: Navegador,
    alAnadir: (Miembro) -> Unit,
) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val favoritos = Favoritos.de(ctx)
    Tarjeta(Modifier.fillMaxWidth(), relleno = PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { nav.abrir(Ruta.Ficha(p.id)) }.padding(start = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(colorTipo(p.tipos.first()).copy(alpha = .14f)), contentAlignment = Alignment.Center) {
                Sprite(p.sprite, tam = 60.dp)
            }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(p.nombre, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(4.dp))
                FilaTipos(p.tipos, pequeno = true)
            }
            IconButton(onClick = { favoritos.marcar(p, !marcado) }) {
                Icon(
                    if (marcado) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    if (marcado) "Quitar de favoritos" else "Marcar como favorito",
                    tint = if (marcado) Parte.FAVORITOS.color else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        sets.sortedBy { it.nombre }.forEach { s ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
            FilaSet(s, Modifier.clickable { nav.abrir(Ruta.Set(s.id)) }.padding(start = 16.dp, top = 10.dp, bottom = 10.dp)) {
                IconButton(onClick = { alAnadir(s.miembro) }) {
                    Icon(Icons.Rounded.GroupAdd, "Añadir a un equipo", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
        Row(Modifier.padding(horizontal = 4.dp)) {
            TextButton(onClick = {
                val s = SetGuardado(
                    nombre = "Set ${sets.size + 1}",
                    miembro = Miembro(p.id, nombre = p.nombre, habilidad = p.habilidades.firstOrNull()?.nombre),
                )
                favoritos.guardarSet(s, p)
                nav.abrir(Ruta.Set(s.id))
            }) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Text(" Nuevo set")
            }
            val sugeridos = d.sets[p.id].orEmpty()
            if (sugeridos.isNotEmpty()) {
                TextButton(onClick = { nav.abrir(Ruta.Ficha(p.id)) }) { Text("Sets sugeridos (${sugeridos.size})") }
            }
        }
    }
}

/** Una línea de set: nombre, objeto · habilidad · naturaleza, y los movimientos. */
@Composable
fun FilaSet(s: SetGuardado, modifier: Modifier = Modifier, accion: (@Composable () -> Unit)? = null) {
    val d = LocalDatos.current
    val m = s.miembro
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.nombre, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextoSecundario(
                listOfNotNull(m.objeto?.let { d.nombreObjeto(it) }, m.habilidad?.let { d.nombreHabilidad(it) }, d.nombreNaturaleza(m.naturaleza))
                    .joinToString(" · "),
                maxLineas = 1,
            )
            if (m.movimientos.isNotEmpty()) {
                Text(
                    m.movimientos.joinToString(" / ") { d.nombreMovimiento(it) },
                    fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        accion?.invoke()
    }
}

/** Tarjeta de un set guardado con la imagen de su Pokémon (para elegirlo desde un equipo). */
@Composable
fun TarjetaSetGuardado(s: SetGuardado, alPulsar: () -> Unit) {
    val d = LocalDatos.current
    val p = d.pokemonDe(s.miembro)
    Tarjeta(Modifier.fillMaxWidth(), alPulsar = alPulsar, relleno = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                    .background((p?.let { colorTipo(it.tipos.first()) } ?: MaterialTheme.colorScheme.error).copy(alpha = .14f)),
                contentAlignment = Alignment.Center,
            ) { if (p != null) Sprite(d.megaPara(p, s.miembro.objeto)?.sprite ?: p.sprite, tam = 48.dp) }
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(p?.nombre ?: "${s.miembro.nombre} (ya no está en la regulación)", fontSize = 12.sp,
                    color = if (p == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                FilaSet(s)
            }
        }
    }
}
