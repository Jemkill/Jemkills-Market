package com.atajosbotones.app.shh.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.datos.DIAS_CORTOS
import com.atajosbotones.app.datos.TODOS_LOS_DIAS
import com.atajosbotones.app.diablo.Consola
import com.atajosbotones.app.shh.logica.BloqueoApps
import com.atajosbotones.app.ui.DialogoApps
import com.atajosbotones.app.ui.SelectorDias
import com.atajosbotones.app.ui.SelectorHora
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TemaAtajos
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shh › «Apps sin notificaciones»: lista de reglas app + horario (necesita Shizuku). */
class BloqueoAppsActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemaAtajos {
                Scaffold(topBar = { TopAppBar(title = { Text("Apps sin notificaciones") }) }) { r ->
                    Column(Modifier.padding(r)) { PantallaBloqueo() }
                }
            }
        }
    }
}

private fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

private fun describir(r: BloqueoApps.Regla): String {
    val dias = if (r.dias == TODOS_LOS_DIAS) "Todos los días" else r.dias.sorted().joinToString(" ") { DIAS_CORTOS[it - 1] }
    val horas = if (r.desde == r.hasta) "todo el día" else "${hhmm(r.desde)} – ${hhmm(r.hasta)}"
    return "$dias · $horas"
}

@Composable
private fun PantallaBloqueo() {
    val c = LocalContext.current
    val alVolver = rememberAlVolver()
    val ambito = rememberCoroutineScope()
    var reglas by remember { mutableStateOf(BloqueoApps.reglas(c)) }
    val shizuku = remember(alVolver) { Consola.estado(c) }
    var elegirApp by remember { mutableStateOf(false) }
    var nueva by remember { mutableStateOf<BloqueoApps.Regla?>(null) }

    fun guardar(lista: List<BloqueoApps.Regla>) {
        reglas = lista
        BloqueoApps.guardar(c, lista)
        ambito.launch { withContext(Dispatchers.IO) { BloqueoApps.revisar(c) } }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Cómo funciona") {
            TextoSecundario(
                "Durante el horario, la app no puede mostrar ninguna notificación (ni sonar ni vibrar). Al " +
                    "terminar, se le devuelven. A diferencia del modo Shh, no mira contactos: corta la app entera.",
            )
            if (!BloqueoApps.disponible) TextoSecundario("⚠ Necesita Android 13 o superior.")
            if (shizuku != Consola.Estado.LISTO) {
                TextoSecundario("⚠ Necesita Shizuku en marcha (el mismo del #ModoDiablo).")
                Button(onClick = { if (shizuku == Consola.Estado.SIN_PERMISO) Consola.pedirPermiso() else Consola.abrirShizuku(c) }) {
                    Text(if (shizuku == Consola.Estado.SIN_PERMISO) "Dar permiso a Catapult" else "Abrir Shizuku")
                }
            }
        }
        Tarjeta("Reglas") {
            if (reglas.isEmpty()) TextoSecundario("Ninguna todavía.")
            reglas.forEachIndexed { i, r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.etiqueta + if (BloqueoApps.activa(r)) "  · ahora sin notificaciones" else "")
                        TextoSecundario(describir(r))
                    }
                    IconButton(onClick = { guardar(reglas.filterIndexed { j, _ -> j != i }) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Quitar")
                    }
                }
            }
            OutlinedButton(onClick = { elegirApp = true }) { Text("Añadir app") }
        }
    }

    if (elegirApp) {
        DialogoApps(
            alElegir = { paquete, etiqueta ->
                elegirApp = false
                nueva = BloqueoApps.Regla(paquete, etiqueta, 22 * 60, 8 * 60, TODOS_LOS_DIAS)
            },
            alCerrar = { elegirApp = false },
        )
    }
    nueva?.let { n ->
        AlertDialog(
            onDismissRequest = { nueva = null },
            title = { Text(n.etiqueta) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectorHora("Desde", n.desde) { nueva = n.copy(desde = it) }
                    SelectorHora("Hasta", n.hasta) { nueva = n.copy(hasta = it) }
                    TextoSecundario("Si «desde» y «hasta» son iguales, todo el día.")
                    SelectorDias(n.dias) { nueva = n.copy(dias = it) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = n.dias.isNotEmpty(),
                    onClick = {
                        guardar(reglas + n)
                        nueva = null
                    },
                ) { Text("Añadir") }
            },
            dismissButton = { TextButton(onClick = { nueva = null }) { Text("Cancelar") } },
        )
    }
}
