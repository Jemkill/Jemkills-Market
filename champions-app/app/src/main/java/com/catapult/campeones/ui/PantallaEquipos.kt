package com.catapult.campeones.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Equipo
import com.catapult.campeones.datos.Equipos
import com.catapult.campeones.datos.Showdown

@Composable
fun PantallaEquipos(nav: Navegador, textoRecibido: String?, modifier: Modifier = Modifier, alUsarTexto: () -> Unit) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val equipos = Equipos.de(ctx)
    val lista by equipos.lista.collectAsState()
    var importar by remember { mutableStateOf(textoRecibido != null) }
    LaunchedEffect(textoRecibido) { if (textoRecibido != null) importar = true }

    Pantalla(
        Parte.EQUIPOS.titulo, modifier, icono = Parte.EQUIPOS.icono,
        subtitulo = if (lista.isEmpty()) null else "${lista.size} ${if (lista.size == 1) "equipo" else "equipos"}",
        acciones = { IconButton(onClick = { importar = true }) { Icon(Icons.Rounded.ContentPaste, "Importar") } },
        boton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val e = Equipo(nombre = "Equipo ${lista.size + 1}")
                    equipos.guardar(e)
                    nav.abrir(Ruta.Equipo(e.id))
                },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Equipo nuevo") },
            )
        },
    ) { relleno ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding() + 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (lista.isEmpty()) {
                item {
                    Vacio(
                        Icons.Rounded.Groups, "Todavía no hay equipos",
                        "Crea uno con «Equipo nuevo» o importa uno copiado de Showdown, Pokepaste o cualquier web.",
                    )
                }
            }
            items(lista.sortedByDescending { it.modificado }, key = { it.id }) { e ->
                Tarjeta(Modifier.fillMaxWidth(), alPulsar = { nav.abrir(Ruta.Equipo(e.id)) }, relleno = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.nombre, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Insignia(
                            if (e.dobles) "DOBLES" else "INDIVIDUAL",
                            fondo = MaterialTheme.colorScheme.primaryContainer, color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        e.miembros.forEach { m ->
                            val p = m?.let { d.pokemonDe(it) }
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                                    .background(p?.let { colorTipo(it.tipos.first()).copy(alpha = .14f) } ?: MaterialTheme.colorScheme.surfaceContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (p != null) Sprite(d.megaPara(p, m?.objeto)?.sprite ?: p.sprite, tam = 46.dp)
                            }
                        }
                    }
                    TextoSecundario("${e.llenos.size}/6 Pokémon", Modifier.padding(top = 8.dp))
                }
            }
        }
    }

    if (importar) {
        DialogoImportar(
            textoInicial = textoRecibido ?: leerPortapapeles(ctx).takeIf { it.contains("Ability:") || it.contains(" @ ") }.orEmpty(),
            alCerrar = { importar = false; alUsarTexto() },
        ) { nombre, texto ->
            val r = Showdown.importar(texto, d)
            if (r.miembros.isEmpty()) {
                Toast.makeText(ctx, "No se ha reconocido ningún Pokémon", Toast.LENGTH_LONG).show()
                return@DialogoImportar
            }
            val e = Equipo(nombre = nombre.ifBlank { "Equipo importado" }, miembros = List(6) { r.miembros.getOrNull(it) })
            equipos.guardar(e)
            importar = false
            alUsarTexto()
            if (r.avisos.isNotEmpty()) Toast.makeText(ctx, r.avisos.joinToString("\n"), Toast.LENGTH_LONG).show()
            nav.abrir(Ruta.Equipo(e.id))
        }
    }
}

@Composable
fun DialogoImportar(
    textoInicial: String,
    titulo: String = "Importar equipo",
    explicacion: String = "Pega el equipo en formato Showdown (el que sale al pulsar «Exportar» en casi todas las webs).",
    alCerrar: () -> Unit,
    alImportar: (String, String) -> Unit,
) {
    val ctx = LocalContext.current
    var nombre by remember { mutableStateOf("") }
    var texto by remember { mutableStateOf(textoInicial) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = {
            Column {
                TextoSecundario(explicacion)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(nombre, { nombre = it }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    texto, { texto = it }, label = { Text("Texto") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
                TextButton(onClick = { texto = leerPortapapeles(ctx) }) {
                    Icon(Icons.Rounded.ContentPaste, null)
                    Text("  Pegar del portapapeles")
                }
            }
        },
        confirmButton = { TextButton(onClick = { alImportar(nombre, texto) }, enabled = texto.isNotBlank()) { Text("Importar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

fun leerPortapapeles(ctx: Context): String {
    val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return ""
    return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
}

fun copiar(ctx: Context, texto: String, aviso: String = "Copiado") {
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Equipo", texto))
    Toast.makeText(ctx, aviso, Toast.LENGTH_SHORT).show()
}
