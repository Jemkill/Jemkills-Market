package com.atajosbotones.app.tesela.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.tesela.datos.COLORES_SUGERIDOS
import com.atajosbotones.app.tesela.datos.Paleta
import com.atajosbotones.app.tesela.datos.TEMAS_RAPIDOS
import com.atajosbotones.app.tesela.datos.TemaRapido
import com.atajosbotones.app.tesela.datos.opaco
import com.atajosbotones.app.tesela.widgets.TipoWidget
import kotlin.math.roundToInt

private enum class Capa(val titulo: String) { FONDO("Fondo"), TEXTO("Texto"), ACENTO("Acento") }

/**
 * Editor de la paleta de un widget, con vista previa en vivo.
 * Se usa al colocar un widget, desde la app y para la paleta predeterminada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorWidget(
    titulo: String,
    tipo: TipoWidget,
    paletaInicial: Paleta,
    onGuardar: (Paleta) -> Unit,
    onCancelar: () -> Unit,
    textoGuardar: String = "Guardar",
    permitirCambiarVista: Boolean = false,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val contexto = LocalContext.current
    var paleta by remember { mutableStateOf(paletaInicial) }
    var capa by rememberSaveable { mutableStateOf(Capa.FONDO) }
    var tipoVista by remember { mutableStateOf(tipo) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    IconButton(onClick = onCancelar) { Icon(Icons.Filled.Close, contentDescription = "Cancelar") }
                },
            )
        },
    ) { relleno ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(relleno)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            VistaPreviaWidget(tipoVista, paleta)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tipoVista.nombre(contexto),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (permitirCambiarVista) {
                    TextButton(onClick = {
                        val todos = TipoWidget.entries
                        tipoVista = todos[(todos.indexOf(tipoVista) + 1) % todos.size]
                    }) { Text("Ver en otro widget") }
                }
            }

            Titulo("Temas rápidos")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
                items(TEMAS_RAPIDOS) { tema ->
                    FichaTema(tema, seleccionado = tema.paleta == paleta) { paleta = tema.paleta }
                }
            }

            Titulo("Colores")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Capa.entries.forEach { c ->
                    val vistaC = paleta.resuelta(contexto)
                    val color = when (c) {
                        Capa.FONDO -> vistaC.fondo
                        Capa.TEXTO -> vistaC.texto
                        Capa.ACENTO -> vistaC.acento
                    }
                    FilterChip(
                        selected = capa == c,
                        onClick = { capa = c },
                        label = { Text(c.titulo) },
                        leadingIcon = { Muestra(color, tamano = 18) },
                    )
                }
            }
            val vista = paleta.resuelta(contexto)
            val colorActual = when (capa) {
                Capa.FONDO -> vista.fondo
                Capa.TEXTO -> vista.texto
                Capa.ACENTO -> vista.acento
            }
            if (paleta.dinamico != 0) {
                Text(
                    "Con Material You los colores salen del fondo de pantalla y cambian con él. Si eliges uno a mano, " +
                        "se queda fijo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SelectorColor(colorActual) { nuevo ->
                // Elegir un color a mano deja de seguir al fondo (partiendo de los colores que se ven ahora).
                val base = paleta.resuelta(contexto).copy(dinamico = 0)
                paleta = when (capa) {
                    Capa.FONDO -> base.copy(fondo = nuevo)
                    Capa.TEXTO -> base.copy(texto = nuevo)
                    Capa.ACENTO -> base.copy(acento = nuevo)
                }
            }

            Titulo("Opacidad del fondo: ${paleta.opacidad} %")
            Slider(
                value = paleta.opacidad.toFloat(),
                onValueChange = { paleta = paleta.copy(opacidad = it.roundToInt()) },
                valueRange = 0f..100f,
            )
            Text(
                "0 % = transparente (solo texto sobre el fondo de pantalla) · 100 % = fondo opaco",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            extra()

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { paleta = paletaInicial }, modifier = Modifier.weight(1f)) {
                    Text("Deshacer cambios")
                }
                Button(onClick = { onGuardar(paleta) }, modifier = Modifier.weight(1f)) { Text(textoGuardar) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun Titulo(texto: String) {
    Text(texto, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FichaTema(tema: TemaRapido, seleccionado: Boolean, onClick: () -> Unit) {
    val p = tema.paleta.resuelta(LocalContext.current)
    OutlinedCard(
        onClick = onClick,
        border = BorderStroke(
            if (seleccionado) 2.dp else 1.dp,
            if (seleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(width = 64.dp, height = 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF9E9E9E))
                    .background(Color(p.fondo).copy(alpha = p.opacidad / 100f)),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("12", color = Color(p.texto), fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(p.acento)))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(tema.nombre, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun Muestra(color: Int, tamano: Int = 34, seleccionado: Boolean = false, onClick: (() -> Unit)? = null) {
    var m = Modifier
        .size(tamano.dp)
        .clip(CircleShape)
        .background(Color(color))
        .border(
            if (seleccionado) 3.dp else 1.dp,
            if (seleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            CircleShape,
        )
    if (onClick != null) m = m.clickable(onClick = onClick)
    Box(m)
}

/** Muestras sugeridas + matiz/saturación/brillo + código hexadecimal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorColor(color: Int, onCambio: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            COLORES_SUGERIDOS.forEach { c ->
                Muestra(c, seleccionado = opaco(c) == opaco(color)) { onCambio(c) }
            }
        }

        val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
        fun conHsv(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2]) =
            android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))

        DeslizadorEtiquetado("Matiz", hsv[0], 0f..360f) { onCambio(conHsv(h = it)) }
        DeslizadorEtiquetado("Saturación", hsv[1], 0f..1f) { onCambio(conHsv(s = it)) }
        DeslizadorEtiquetado("Brillo", hsv[2], 0f..1f) { onCambio(conHsv(v = it)) }

        var hex by remember(color) { mutableStateOf(String.format("#%06X", color and 0xFFFFFF)) }
        OutlinedTextField(
            value = hex,
            onValueChange = { escrito ->
                hex = escrito
                leerHex(escrito)?.let(onCambio)
            },
            label = { Text("Código de color (#RRGGBB)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DeslizadorEtiquetado(etiqueta: String, valor: Float, rango: ClosedFloatingPointRange<Float>, onCambio: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(92.dp))
        Slider(value = valor, onValueChange = onCambio, valueRange = rango, modifier = Modifier.weight(1f))
    }
}

private fun leerHex(texto: String): Int? {
    val limpio = texto.trim().removePrefix("#")
    if (limpio.length != 6) return null
    return limpio.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() }
}
