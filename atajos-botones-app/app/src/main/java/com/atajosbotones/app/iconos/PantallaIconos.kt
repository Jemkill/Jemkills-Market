package com.atajosbotones.app.iconos

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver

/** Apartado «Iconos» del menú lateral: crear y editar iconos con imagen propia. */
@Composable
fun PantallaIconos() {
    val c = LocalContext.current
    val alVolver = rememberAlVolver()
    val lista = remember(alVolver) { Iconos.lista(c) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Tarjeta("Iconos a tu gusto") {
                TextoSecundario(
                    "Pon en la pantalla de inicio la imagen que quieras para abrir una app o uno de tus atajos, " +
                        "como en Atajos de iOS. Elige la foto, encuádrala, dale forma y nombre, y colócala como " +
                        "widget 1×1 o como acceso directo.",
                )
                Button(onClick = { EditorIconoActivity.abrir(c) }) { Text("Nuevo icono") }
                TextoSecundario(
                    "También puedes empezar desde la pantalla de inicio: mantenla pulsada › Widgets › Catapult › «Icono».",
                )
            }
        }
        items(lista, key = { it.id }) { i -> FilaIcono(i, alVolver) }
    }
}

@Composable
private fun FilaIcono(i: Icono, alVolver: Int) {
    val c = LocalContext.current
    val imagen = remember(i.id, alVolver) { Iconos.imagenFinal(c, i.id)?.asImageBitmap() }
    val donde = remember(i.id, alVolver) {
        val w = Iconos.widgetsDe(c, i.id).size
        val partes = buildList {
            if (w == 1) add("1 widget") else if (w > 1) add("$w widgets")
            if (Iconos.accesoFijado(c, i.id)) add("acceso directo")
        }
        if (partes.isEmpty()) "Sin colocar" else "En el inicio: " + partes.joinToString(" y ")
    }
    Card(Modifier.fillMaxWidth().clickable { EditorIconoActivity.abrir(c, i.id) }) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (imagen != null) Image(imagen, contentDescription = null, modifier = Modifier.size(52.dp))
            else Spacer(Modifier.size(52.dp))
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(i.etiqueta, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (i.destino) {
                        Destino.APP -> "Abre la app «${i.destinoNombre}»"
                        Destino.ATAJO -> "Ejecuta el atajo «${i.destinoNombre}»"
                        Destino.NADA -> "Sin elegir qué abre"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(donde, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
