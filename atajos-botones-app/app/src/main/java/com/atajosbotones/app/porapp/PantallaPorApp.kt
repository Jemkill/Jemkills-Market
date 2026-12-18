package com.atajosbotones.app.porapp

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.lanzadera.Consola
import com.atajosbotones.app.ui.DialogoApps
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver

@Composable
fun PantallaPorApp() {
    val contexto = LocalContext.current
    val alVolver = rememberAlVolver()
    var lista by remember(alVolver) { mutableStateOf(AjustesPorApp.todos(contexto)) }
    val puedeEscribir = remember(alVolver) { Settings.System.canWrite(contexto) }
    val shizuku = remember(alVolver) { Consola.listo(contexto) }
    var eligiendo by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<AjustesPorApp.Ajuste?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Ajustes por app") {
            TextoSecundario(
                "Al abrir una app cambian solos la rotación, el brillo o el modo oscuro; al salir (a otra app sin ajustes " +
                    "o a la pantalla de inicio), vuelven a como los tenías. Lo avisa el servicio de accesibilidad: no gasta nada.",
            )
            if (!puedeEscribir) {
                TextoSecundario("La rotación y el brillo necesitan «Modificar ajustes del sistema».")
                Button(onClick = {
                    contexto.startActivity(
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + contexto.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Permitirlo") }
            }
            if (!shizuku) TextoSecundario("El modo oscuro necesita Shizuku en marcha.")
            Button(onClick = { eligiendo = true }) { Text("Añadir una app") }
        }
        lista.forEach { a ->
            Tarjeta(a.etiqueta) {
                Column(Modifier.fillMaxWidth().clickable { editando = a }) {
                    TextoSecundario(a.resumen())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editando = a }) { Text("Cambiar") }
                    TextButton(onClick = {
                        AjustesPorApp.quitar(contexto, a.paquete)
                        lista = AjustesPorApp.todos(contexto)
                    }) { Text("Quitar") }
                }
            }
        }
    }

    if (eligiendo) {
        DialogoApps(
            alElegir = { paquete, etiqueta ->
                eligiendo = false
                editando = AjustesPorApp.de(contexto, paquete) ?: AjustesPorApp.Ajuste(paquete, etiqueta)
            },
            alCerrar = { eligiendo = false },
        )
    }
    editando?.let { a ->
        Editor(a, alCerrar = { editando = null }) { nuevo ->
            AjustesPorApp.guardar(contexto, nuevo)
            lista = AjustesPorApp.todos(contexto)
            editando = null
        }
    }
}

@Composable
private fun Editor(a: AjustesPorApp.Ajuste, alCerrar: () -> Unit, alGuardar: (AjustesPorApp.Ajuste) -> Unit) {
    var rot by remember { mutableIntStateOf(a.rotacion) }
    var brillo by remember { mutableIntStateOf(a.brillo) }
    var nivel by remember { mutableFloatStateOf((if (a.brillo > 0) a.brillo else 60).toFloat()) }
    var oscuro by remember { mutableIntStateOf(a.oscuro) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(a.etiqueta) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Rotación", style = MaterialTheme.typography.labelLarge)
                Opciones(listOf("No tocar") + AjustesPorApp.ROTACIONES, rot + 1) { rot = it - 1 }
                Text("Brillo", style = MaterialTheme.typography.labelLarge)
                Opciones(listOf("No tocar", "Automático", "Fijo"), if (brillo == AjustesPorApp.NO_TOCAR) 0 else if (brillo == AjustesPorApp.BRILLO_AUTO) 1 else 2) {
                    brillo = when (it) {
                        0 -> AjustesPorApp.NO_TOCAR
                        1 -> AjustesPorApp.BRILLO_AUTO
                        else -> nivel.toInt()
                    }
                }
                if (brillo > 0) {
                    Text("${nivel.toInt()} %")
                    Slider(value = nivel, onValueChange = { nivel = it; brillo = it.toInt().coerceAtLeast(1) }, valueRange = 1f..100f)
                }
                Text("Modo oscuro", style = MaterialTheme.typography.labelLarge)
                Opciones(listOf("No tocar") + AjustesPorApp.OSCURO, oscuro + 1) { oscuro = it - 1 }
            }
        },
        confirmButton = { TextButton(onClick = { alGuardar(a.copy(rotacion = rot, brillo = brillo, oscuro = oscuro)) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun Opciones(nombres: List<String>, elegido: Int, alElegir: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        nombres.forEachIndexed { i, n -> FilterChip(selected = i == elegido, onClick = { alElegir(i) }, label = { Text(n) }) }
    }
}
