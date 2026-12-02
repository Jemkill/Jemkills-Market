package com.atajosbotones.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.queFalta
import com.atajosbotones.app.logica.Compartir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Se abre al tocar un archivo «.clicclac» (WhatsApp, Telegram, Archivos…), al compartirlo con
 * Clic Clac o desde Ajustes › Importar. Enseña lo que trae y pide confirmación antes de guardarlo.
 */
class ImportarActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri = archivo(intent)
        setContent {
            TemaAtajos {
                Surface(Modifier.fillMaxSize()) {
                    PantallaImportar(uri, alTerminar = { finish() })
                }
            }
        }
    }

    private fun archivo(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        else -> intent?.data
    }
}

private sealed interface Estado {
    data object Leyendo : Estado
    data object NoValido : Estado
    data class Vista(val paquete: Compartir.Paquete, val appsQueFaltan: List<String>) : Estado
    data object Guardando : Estado
    data class Hecho(val resultado: Compartir.Resultado) : Estado
}

@Composable
private fun PantallaImportar(uri: Uri?, alTerminar: () -> Unit) {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    var estado by remember { mutableStateOf<Estado>(Estado.Leyendo) }

    LaunchedEffect(uri) {
        estado = withContext(Dispatchers.IO) {
            val p = uri?.let { Compartir.leer(contexto, it) }
            if (p == null) Estado.NoValido else Estado.Vista(p, Compartir.appsQueFaltan(contexto, p))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Importar en Clic Clac", style = MaterialTheme.typography.headlineSmall)

        when (val e = estado) {
            Estado.Leyendo, Estado.Guardando -> Box(Modifier.padding(32.dp).align(Alignment.CenterHorizontally)) {
                CircularProgressIndicator()
            }

            Estado.NoValido -> {
                Text("Este archivo no es de Clic Clac o está dañado.")
                Button(onClick = alTerminar) { Text("Cerrar") }
            }

            is Estado.Vista -> {
                val p = e.paquete
                TextoSecundario(
                    "Revisa lo que hace antes de importarlo e importa solo archivos de personas de confianza.",
                )
                if (p.atajos.isNotEmpty()) {
                    TituloSeccion("Atajos de botones (${p.atajos.size})")
                    p.atajos.forEach { m ->
                        Tarjeta(m.nombre.ifBlank { "Atajo" }) {
                            Text(m.disparador?.descripcion ?: "Sin combinación", color = MaterialTheme.colorScheme.primary)
                            TextoSecundario(m.pasos.joinToString(" → ") { it.descripcion }.ifBlank { "Sin pasos" })
                        }
                    }
                }
                if (p.rutinas.isNotEmpty()) {
                    TituloSeccion("Rutinas (${p.rutinas.size})")
                    p.rutinas.forEach { r ->
                        Tarjeta(r.nombre.ifBlank { "Rutina" }) {
                            Text(r.disparador?.descripcion ?: "Sin disparador", color = MaterialTheme.colorScheme.primary)
                            TextoSecundario(r.pasos.joinToString(" → ") { it.descripcion }.ifBlank { "Sin pasos" })
                            (r.disparador?.queFalta ?: r.pasos.queFalta())?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    TextoSecundario(
                        "Las rutinas se importan desactivadas: ábrelas en la pestaña Rutinas, completa lo que falte " +
                            "(tu ubicación, tu Wi-Fi o tu Bluetooth) y actívalas.",
                    )
                }
                if (e.appsQueFaltan.isNotEmpty()) {
                    Tarjeta("Apps que no tienes instaladas", destacada = true) {
                        Text(
                            e.appsQueFaltan.joinToString(", ") +
                                ". Esos pasos no harán nada hasta que las instales.",
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = alTerminar) { Text("Cancelar") }
                    Button(onClick = {
                        estado = Estado.Guardando
                        alcance.launch {
                            estado = try {
                                Estado.Hecho(Compartir.importar(app, p))
                            } catch (_: Exception) {
                                Estado.NoValido
                            }
                        }
                    }) { Text("Importar") }
                }
            }

            is Estado.Hecho -> {
                val r = e.resultado
                val partes = listOfNotNull(
                    if (r.atajos > 0) "${r.atajos} ${if (r.atajos == 1) "atajo" else "atajos"}" else null,
                    if (r.rutinas > 0) "${r.rutinas} ${if (r.rutinas == 1) "rutina" else "rutinas"}" else null,
                )
                Text("Importado: ${partes.joinToString(" y ")}.", fontWeight = FontWeight.SemiBold)
                if (r.atajosDesactivados.isNotEmpty()) {
                    Tarjeta("Atajos importados desactivados") {
                        r.atajosDesactivados.forEach { Text(it) }
                        TextoSecundario("Ábrelos, cámbiales lo necesario y actívalos.")
                    }
                }
                if (r.rutinas > 0) {
                    Tarjeta("Rutinas: revísalas y actívalas") {
                        if (r.porCompletar.isEmpty()) {
                            Text("Están desactivadas hasta que tú las actives en la pestaña Rutinas.")
                        } else {
                            r.porCompletar.forEach { Text(it) }
                        }
                    }
                }
                Button(onClick = {
                    contexto.startActivity(
                        Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    )
                    alTerminar()
                }) { Text("Abrir Clic Clac") }
            }
        }
    }
}
