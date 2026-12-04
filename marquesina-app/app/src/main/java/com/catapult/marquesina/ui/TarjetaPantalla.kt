package com.catapult.marquesina.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.Transbordo
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Tarjeta
import com.catapult.marquesina.datos.TipoMovimiento
import com.catapult.marquesina.datos.euros
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** «12,4» o «12.40» → 1240 céntimos. */
fun leerEuros(texto: String): Int? {
    val limpio = texto.trim().replace("€", "").replace(" ", "").replace(',', '.')
    val v = limpio.toBigDecimalOrNull() ?: return null
    return v.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toInt()
}

private enum class Dialogo { SALDO, RECARGA, PRECIO }

@Composable
fun TarjetaPantalla(nav: Navegador, ajustes: Ajustes, modifier: Modifier) {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val tarjeta by Preferencias.tarjeta(context).collectAsStateWithLifecycle(initialValue = null)
    var dialogo by remember { mutableStateOf<Dialogo?>(null) }
    val permisoNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val t = ahora()

    Pantalla(
        "Tarjeta", modifier,
        acciones = { IconButton(onClick = { dialogo = Dialogo.PRECIO }) { Icon(Icons.Rounded.Tune, "Precio del billete") } },
    ) { m ->
        val tj = tarjeta ?: run { Cargando(m); return@Pantalla }
        if (!tj.configurada) {
            Column(m) {
                Vacio(
                    Icons.Rounded.CreditCard, "Lleva la cuenta de tu saldo",
                    "Escribe el saldo que tiene ahora tu tarjeta. Cada vez que pagues un viaje pulsa «Pagar billete» y " +
                        "se restarán ${euros(tj.precio)}. También empieza a contar el tiempo de transbordo gratis.",
                    boton = "Poner saldo inicial", alPulsar = { dialogo = Dialogo.SALDO },
                )
            }
        } else {
            val finTransbordo = tj.transbordoDesde + ajustes.minutosTransbordo * 60_000L
            val enTransbordo = tj.transbordoDesde > 0 && finTransbordo > t
            LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item { TarjetaVisual(tj) }
                item {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= 33) permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            alcance.launch { Preferencias.pagarBillete(context); Transbordo.programar(context) }
                        },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Icon(Icons.Rounded.DirectionsBus, null, Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Pagar billete", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("−${euros(tj.precio)} y empiezan ${ajustes.minutosTransbordo} min de transbordo",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (enTransbordo) item {
                    FilledTonalButton(
                        onClick = { alcance.launch { Preferencias.usarTransbordo(context) } },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                    ) {
                        Icon(Icons.Rounded.SyncAlt, null)
                        Spacer(Modifier.width(10.dp))
                        Text("Transbordo gratis (quedan ${textoEspera(finTransbordo, t).replace("Llegando", "<1 min")})")
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { dialogo = Dialogo.RECARGA }, Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Recargar")
                        }
                        OutlinedButton(onClick = { dialogo = Dialogo.SALDO }, Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Edit, null); Spacer(Modifier.width(6.dp)); Text("Corregir")
                        }
                        OutlinedButton(
                            onClick = { alcance.launch { Preferencias.deshacerUltimo(context); Transbordo.programar(context) } },
                            enabled = tj.movimientos.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, null); Spacer(Modifier.width(6.dp)); Text("Deshacer")
                        }
                    }
                }
                if (tj.saldo < tj.precio) item {
                    AvisoError("No te llega para otro viaje: recarga la tarjeta.")
                } else if (tj.saldo < tj.precio * 5) item {
                    Text("Te quedan ${tj.saldo / tj.precio} viajes.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary)
                }
                if (tj.movimientos.isNotEmpty()) item {
                    Text("Movimientos", style = MaterialTheme.typography.titleMedium)
                }
                items(tj.movimientos.take(60), key = { "${it.fecha}${it.tipo}" }) { mv ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val (texto, icono) = when (mv.tipo) {
                            TipoMovimiento.PAGO -> "Billete" to Icons.Rounded.DirectionsBus
                            TipoMovimiento.TRANSBORDO -> "Transbordo gratis" to Icons.Rounded.SyncAlt
                            TipoMovimiento.RECARGA -> "Recarga" to Icons.Rounded.Add
                            TipoMovimiento.AJUSTE -> "Saldo fijado a mano" to Icons.Rounded.Edit
                        }
                        Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center) {
                            Icon(icono, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(texto, style = MaterialTheme.typography.bodyLarge)
                            Text(fechaMovimiento(mv.fecha), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                when (mv.tipo) {
                                    TipoMovimiento.AJUSTE -> "= ${euros(mv.saldo)}"
                                    TipoMovimiento.TRANSBORDO -> "0,00 €"
                                    else -> (if (mv.centimos > 0) "+" else "") + euros(mv.centimos)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (mv.centimos > 0 && mv.tipo == TipoMovimiento.RECARGA) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(euros(mv.saldo), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    val tj = tarjeta
    when (dialogo) {
        Dialogo.SALDO -> DialogoImporte(
            "Saldo de la tarjeta", "Lo que marca la tarjeta ahora (lo ves al validar o en una máquina).",
            if (tj?.configurada == true) euros(tj.saldo).removeSuffix(" €") else "",
            { dialogo = null },
        ) { c -> alcance.launch { Preferencias.fijarSaldo(context, c) } }
        Dialogo.RECARGA -> DialogoImporte("Recarga", "Cuánto has recargado.", "", { dialogo = null }) { c ->
            alcance.launch { Preferencias.recargar(context, c) }
        }
        Dialogo.PRECIO -> DialogoImporte(
            "Precio del billete", "Lo que se descuenta cada vez que pulsas «Pagar billete». Con la tarjeta del TUS son 0,40 €.",
            euros(tj?.precio ?: 40).removeSuffix(" €"), { dialogo = null },
        ) { c -> if (c > 0) alcance.launch { Preferencias.fijarPrecio(context, c) } }
        null -> {}
    }
}

private val formatoFecha = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.forLanguageTag("es-ES"))
private fun fechaMovimiento(ms: Long) = formatoFecha.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
private fun TarjetaVisual(tj: Tarjeta) {
    val p = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(p, lerp(p, Color.Black, 0.45f)))),
    ) {
        Column(Modifier.matchParentSize().padding(24.dp)) {
            Text("Saldo", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall)
            Text(euros(tj.saldo), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            Text(
                "${if (tj.precio > 0) (tj.saldo / tj.precio).coerceAtLeast(0) else 0} viajes · billete a ${euros(tj.precio)}",
                color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium,
            )
        }
        Icon(Icons.Rounded.DirectionsBus, null, Modifier.align(Alignment.TopEnd).padding(24.dp).size(40.dp),
            tint = Color.White.copy(alpha = 0.5f))
    }
}

@Composable
private fun DialogoImporte(
    titulo: String,
    texto: String,
    inicial: String,
    cerrar: () -> Unit,
    aceptar: (Int) -> Unit,
) {
    var valor by remember { mutableStateOf(inicial) }
    val centimos = leerEuros(valor)
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(titulo) },
        text = {
            Column {
                Text(texto)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = valor,
                    onValueChange = { valor = it },
                    suffix = { Text("€") },
                    singleLine = true,
                    isError = valor.isNotBlank() && centimos == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { centimos?.let(aceptar); cerrar() }, enabled = centimos != null) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = cerrar) { Text("Cancelar") } },
    )
}
