package com.catapult.campeones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** «2026-12-02» → «02/12/2026». */
fun fecha(iso: String?): String {
    val p = iso?.split("-") ?: return "?"
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
}

/** Las reglas vienen en inglés de la web; las conocidas se traducen y el resto se deja tal cual. */
private fun traducirRegla(r: String): String = when {
    r.startsWith("Doubles", true) -> "Combates dobles"
    r.startsWith("Singles", true) -> "Combates individuales"
    r.startsWith("Bring 6, Pick 4", true) -> "Llevas 6 y eliges 4"
    r.startsWith("Bring 6, Pick 3", true) -> "Llevas 6 y eliges 3"
    r.startsWith("Level 50", true) -> "Todos a nivel 50"
    r.startsWith("Stat Points", true) -> "Puntos de estadística (sin IVs ni EVs)"
    r.startsWith("Mega Evolution", true) -> "Megaevolución permitida"
    r.startsWith("No duplicate Pok", true) -> "Sin Pokémon repetidos"
    r.startsWith("No duplicate held items", true) || r.startsWith("No duplicate items", true) -> "Sin objetos repetidos"
    Regex("(\\d+)-minute game timer", RegexOption.IGNORE_CASE).find(r) != null ->
        "Tiempo de partida: ${Regex("(\\d+)").find(r)!!.value} minutos"
    else -> r
}

/** Etiqueta con la regulación de los datos; al tocarla, todos los detalles. */
@Composable
fun EtiquetaRegulacion(modifier: Modifier = Modifier) {
    val reg = LocalDatos.current.regulacion ?: return
    var abierto by remember { mutableStateOf(false) }
    Row(modifier.clickable { abierto = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Regulación ${reg.codigo ?: "?"}", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
        )
        Icon(Icons.Rounded.Info, "Detalles", Modifier.padding(start = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
    }
    if (abierto) DialogoRegulacion { abierto = false }
}

@Composable
fun DialogoRegulacion(alCerrar: () -> Unit) {
    val reg = LocalDatos.current.regulacion ?: return
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Regulación ${reg.codigo ?: ""}") },
        text = {
            Column {
                reg.temporada?.let { Text(it, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(6.dp))
                Text("Temporada: ${fecha(reg.inicio)} – ${fecha(reg.finTemporada)}", fontSize = 14.sp)
                Text("La regulación dura hasta el ${fecha(reg.finRegulacion)}", fontSize = 14.sp)
                if (reg.reglas.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Reglas", fontWeight = FontWeight.SemiBold)
                    reg.reglas.forEach { Text("• ${traducirRegla(it)}", fontSize = 14.sp) }
                }
                Spacer(Modifier.height(10.dp))
                TextoSecundario(
                    "Datos sacados de championslab.xyz el ${fecha(reg.actualizado)}. Cuando salga una regulación " +
                        "nueva, se actualizan desde GitHub › Actions › «Campeones – actualizar datos» y llega un APK nuevo.",
                )
            }
        },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Cerrar") } },
    )
}

/** Cabecera de la Pokédex con la temporada y la regulación, como la de la web. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TarjetaRegulacion() {
    val d = LocalDatos.current
    val reg = d.regulacion ?: return
    var abierto by remember { mutableStateOf(false) }
    Tarjeta(Modifier.fillMaxWidth(), alPulsar = { abierto = true }, relleno = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(reg.temporada ?: "Regulación ${reg.codigo}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                TextoSecundario("Desde el ${fecha(reg.inicio)}")
            }
            Icon(Icons.Rounded.Info, "Detalles", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dato("Fin de temporada", fecha(reg.finTemporada), Modifier.weight(1f))
            Dato("Regulación hasta", fecha(reg.finRegulacion), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dato("Pokémon", "${d.pokemon.size} en el roster", Modifier.weight(1f))
            Dato("Megaevoluciones", "${d.pokemon.sumOf { it.megas.size }} disponibles", Modifier.weight(1f))
        }
        if (reg.reglas.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Etiqueta("REGLAS")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                reg.reglas.forEach { r ->
                    Text(
                        traducirRegla(r),
                        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
    if (abierto) DialogoRegulacion { abierto = false }
}

@Composable
private fun Dato(titulo: String, valor: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(titulo.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(valor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
