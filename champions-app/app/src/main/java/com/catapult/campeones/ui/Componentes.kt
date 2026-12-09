package com.catapult.campeones.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Esqueleto de pantalla: barra superior grande que se encoge al desplazar (como en P*** TUS).
 * En las pantallas principales lleva el icono de su parte; en las demás, el botón de volver.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pantalla(
    titulo: String,
    modifier: Modifier = Modifier,
    nav: Navegador? = null,
    icono: ImageVector? = null,
    subtitulo: String? = null,
    grande: Boolean = true,
    alPulsarTitulo: (() -> Unit)? = null,
    acciones: @Composable RowScope.() -> Unit = {},
    boton: @Composable () -> Unit = {},
    contenido: @Composable (PaddingValues) -> Unit,
) {
    val comportamiento = if (grande) TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    else TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(comportamiento.nestedScrollConnection),
        floatingActionButton = boton,
        topBar = {
            val tituloC: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (alPulsarTitulo != null) Modifier.clickable(onClick = alPulsarTitulo) else Modifier,
                ) {
                    if (icono != null && nav == null) {
                        Box(
                            Modifier.padding(end = 12.dp).size(36.dp).clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icono, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                    }
                    Column {
                        Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subtitulo != null) {
                            Text(
                                subtitulo, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            val volver: @Composable () -> Unit = {
                if (nav != null) IconButton(onClick = { nav.volver() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
            }
            val colores = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            )
            if (grande) LargeTopAppBar(title = tituloC, navigationIcon = volver, actions = acciones, scrollBehavior = comportamiento, colors = colores)
            else TopAppBar(title = tituloC, navigationIcon = volver, actions = acciones, scrollBehavior = comportamiento, colors = colores)
        },
    ) { relleno -> contenido(relleno) }
}

/** Tarjeta clara con borde fino (el estilo de Mi dieta). */
@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    alPulsar: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    borde: Color = MaterialTheme.colorScheme.outlineVariant,
    relleno: PaddingValues = PaddingValues(16.dp),
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val forma = RoundedCornerShape(18.dp)
    val colores = CardDefaults.cardColors(containerColor = color)
    if (alPulsar != null) {
        Card(onClick = alPulsar, modifier = modifier, shape = forma, colors = colores, border = BorderStroke(1.dp, borde)) {
            Column(Modifier.padding(relleno), content = contenido)
        }
    } else {
        Card(modifier = modifier, shape = forma, colors = colores, border = BorderStroke(1.dp, borde)) {
            Column(Modifier.padding(relleno), content = contenido)
        }
    }
}

/** Pantalla vacía con un icono grande, título, explicación y un botón opcional. */
@Composable
fun Vacio(
    icono: ImageVector,
    titulo: String,
    texto: String,
    modifier: Modifier = Modifier,
    boton: String? = null,
    alPulsar: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(icono, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            texto, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (boton != null) Button(onClick = alPulsar) { Text(boton) }
    }
}

/** Píldora de tipo para filtrar, como en la web: con borde de su color y rellena al elegirla. */
@Composable
fun PildoraTipo(clave: String, elegida: Boolean, alPulsar: () -> Unit) {
    val c = colorTipo(clave)
    Text(
        nombreTipo(clave),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (elegida) c else c.copy(alpha = .08f))
            .border(1.dp, c.copy(alpha = if (elegida) 1f else .6f), RoundedCornerShape(50))
            .clickable(onClick = alPulsar)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = if (elegida) Color.White else c,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Píldora neutra para filtros que no son tipos (generación, rol…). */
@Composable
fun Pildora(texto: String, elegida: Boolean, alPulsar: () -> Unit) {
    val p = MaterialTheme.colorScheme.primary
    Text(
        texto,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (elegida) p else MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, if (elegida) p else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            .clickable(onClick = alPulsar)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        color = if (elegida) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Apartado plegable con icono y título (como «Rol» o «Estadística base» en el creador de la web). */
@Composable
fun Desplegable(
    titulo: String,
    icono: ImageVector,
    abierto: Boolean,
    alCambiar: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activos: Int = 0,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { alCambiar(!abierto) }.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icono, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(titulo, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (activos > 0) Insignia("$activos", Modifier.padding(end = 6.dp))
            Icon(if (abierto) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(abierto) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), content = contenido)
        }
    }
}

/** Etiqueta pequeña rellena (contadores, «MEGA»…). */
@Composable
fun Insignia(
    texto: String,
    modifier: Modifier = Modifier,
    fondo: Color = MaterialTheme.colorScheme.primary,
    color: Color = MaterialTheme.colorScheme.onPrimary,
) {
    Text(
        texto,
        modifier.clip(RoundedCornerShape(50)).background(fondo).padding(horizontal = 7.dp, vertical = 1.dp),
        color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}

/** Puntito del color de un tipo (en las tarjetas pequeñas del selector, como en la web). */
@Composable
fun PuntoTipo(clave: String) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(colorTipo(clave)))
}
