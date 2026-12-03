package com.atajosbotones.app.shh.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.shh.logica.CentroControl

@Composable
fun TemaModoSilencio(contenido: @Composable () -> Unit) {
    val contexto = LocalContext.current
    val oscuro = isSystemInDarkTheme()
    val esquema = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (oscuro) dynamicDarkColorScheme(contexto) else dynamicLightColorScheme(contexto)
        oscuro -> darkColorScheme(primary = Color(0xFF9FA8DA), secondary = Color(0xFFB39DDB))
        else -> lightColorScheme(primary = Color(0xFF303F9F), secondary = Color(0xFF5E35B1))
    }
    MaterialTheme(colorScheme = esquema, content = contenido)
}

/**
 * Abre el menú lateral de la app. Lo pone la MainActivity; las pantallas de Shh lo muestran en su
 * cabecera cuando no tienen botón de volver.
 */
val LocalAbrirMenu = staticCompositionLocalOf<(() -> Unit)?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Cabecera(
    titulo: String,
    alVolver: (() -> Unit)? = null,
    acciones: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = { Text(titulo) },
        navigationIcon = {
            val abrirMenu = LocalAbrirMenu.current
            if (alVolver != null) {
                IconButton(onClick = alVolver) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                }
            } else if (abrirMenu != null) {
                IconButton(onClick = abrirMenu) {
                    Icon(Icons.Filled.Menu, contentDescription = "Menú")
                }
            }
        },
        actions = { acciones() },
        windowInsets = WindowInsets(0, 0, 0, 0),
    )
}

/** Tarjeta de un paso con su estado (concedido o pendiente). */
@Composable
fun TarjetaPaso(
    titulo: String,
    descripcion: String,
    concedido: Boolean?,
    modifier: Modifier = Modifier,
    acciones: @Composable () -> Unit = {},
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (concedido == false) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (concedido) {
                    true -> Icon(Icons.Filled.CheckCircle, contentDescription = "Concedido", tint = MaterialTheme.colorScheme.primary)
                    false -> Icon(Icons.Filled.Warning, contentDescription = "Pendiente", tint = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
                if (concedido != null) Spacer(Modifier.width(8.dp))
                Text(titulo, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.size(6.dp))
            Text(descripcion, style = MaterialTheme.typography.bodyMedium)
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) { acciones() }
        }
    }
}

@Composable
fun DialogoTexto(
    titulo: String,
    inicial: String,
    etiqueta: String,
    confirmar: String,
    alCerrar: () -> Unit,
    alConfirmar: (String) -> Unit,
) {
    var texto by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = {
            OutlinedTextField(value = texto, onValueChange = { texto = it }, label = { Text(etiqueta) }, singleLine = true)
        },
        confirmButton = {
            TextButton(enabled = texto.isNotBlank(), onClick = { alConfirmar(texto.trim()) }) { Text(confirmar) }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
fun DialogoInfo(titulo: String, texto: String, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(texto) } },
        confirmButton = { TextButton(onClick = alCerrar) { Text("Entendido") } },
    )
}

@Composable
fun DialogoConfirmar(titulo: String, texto: String, confirmar: String, alCerrar: () -> Unit, alConfirmar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = { Text(texto) },
        confirmButton = { TextButton(onClick = alConfirmar) { Text(confirmar) } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

fun mensajeCentroControl(resultado: CentroControl.Resultado): String? = when (resultado) {
    CentroControl.Resultado.ANADIDO -> "Añadido al Centro de control."
    CentroControl.Resultado.YA_ESTABA -> "Ya estaba en el Centro de control."
    CentroControl.Resultado.RECHAZADO -> "No se añadió. Puedes hacerlo a mano:"
    CentroControl.Resultado.NO_DISPONIBLE -> null
}

const val INSTRUCCIONES_HYPEROS =
    "En móviles Xiaomi, Redmi y POCO (HyperOS / MIUI) hace falta además:\n\n" +
        "• Ajustes restringidos: como la app se instala fuera de Play, Android bloquea el «Acceso a notificaciones». " +
        "Ve a Ajustes › Apps › Administrar apps › Clic Clac, toca el menú ⋮ (arriba a la derecha) y elige " +
        "«Permitir ajustes restringidos». Si no aparece, intenta primero activar el acceso a notificaciones para que " +
        "el sistema muestre el aviso y vuelve a mirar el menú.\n\n" +
        "• Inicio automático: en Ajustes › Apps › Administrar apps › Clic Clac activa «Inicio automático» " +
        "(o en la app Seguridad › Permisos › Inicio automático).\n\n" +
        "• Batería sin restricciones: en la misma pantalla de la app, entra en «Ahorro de batería» y elige " +
        "«Sin restricciones».\n\n" +
        "• Opcional: en la vista de apps recientes, mantén pulsada la tarjeta de Clic Clac y toca el candado " +
        "para que no se cierre al limpiar la memoria."
