package com.catapult.espoti.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.catapult.espoti.BuildConfig
import com.catapult.espoti.seguridad.RegistroErrores
import com.catapult.espoti.spotify.Spotify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PantallaAjustes(avisar: (String) -> Unit) {
    // Se cuenta cada vuelta a la pantalla para releer estados que cambian fuera (batería, cuenta…).
    var vuelta by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        vuelta++
        onPauseOrDispose { }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item { Cabecera("Ajustes", "Espoti ${BuildConfig.VERSION_NAME}") }
        item { SeccionSpotify(vuelta, avisar) }
        item { SeccionBateria(vuelta) }
        item { SeccionErrores(vuelta, avisar) }
    }
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            contenido()
        }
    }
}

@Composable
private fun Nota(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ---------- Spotify ----------

@Composable
private fun SeccionSpotify(vuelta: Int, avisar: (String) -> Unit) {
    val contexto = LocalContext.current
    var clientId by remember { mutableStateOf(Spotify.clientId(contexto)) }
    var conectado by remember(vuelta) { mutableStateOf(Spotify.conectado(contexto)) }
    var verPasos by remember { mutableStateOf(clientId.isBlank()) }

    Seccion("Cuenta de Spotify") {
        if (conectado) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Conectada", Modifier.padding(start = 8.dp))
            }
            Nota("Ya puedes traer tus listas desde Listas › Traer listas de Spotify.")
            OutlinedButton(onClick = { Spotify.desconectar(contexto); conectado = false; avisar("Cuenta desconectada") }) {
                Text("Desconectar")
            }
        } else {
            Nota("Solo hace falta para leer tus listas directamente. Sin conectar puedes importarlas desde un archivo CSV.")
            Row(
                Modifier.fillMaxWidth().clickable { verPasos = !verPasos },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Cómo conseguir el Client ID", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                Icon(if (verPasos) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
            }
            if (verPasos) {
                Nota(
                    "1. Entra en developer.spotify.com con tu cuenta y pulsa «Create app».\n" +
                        "2. Pon cualquier nombre y descripción. En «Redirect URIs» escribe exactamente:\n" +
                        "     ${Spotify.REDIRECCION}\n" +
                        "3. Marca «Web API», acepta y guarda.\n" +
                        "4. Copia el «Client ID» y pégalo aquí abajo.\n" +
                        "5. Si al conectar da error de permiso: en la app de Spotify › «User Management» añade tu correo.",
                )
                TextButton(onClick = {
                    abrir(contexto, Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard")))
                }) { Text("Abrir developer.spotify.com") }
            }
            OutlinedTextField(
                value = clientId,
                onValueChange = { clientId = it.trim() },
                label = { Text("Client ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = clientId.length >= 20,
                onClick = {
                    Spotify.guardarClientId(contexto, clientId)
                    if (!abrir(contexto, Spotify.intentInicioSesion(contexto))) avisar("No hay navegador para iniciar sesión.")
                },
            ) { Text("Conectar con Spotify") }
        }
    }
}

// ---------- Batería ----------

@SuppressLint("BatteryLife")
@Composable
private fun SeccionBateria(vuelta: Int) {
    val contexto = LocalContext.current
    val sinRestricciones = remember(vuelta) {
        contexto.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(contexto.packageName) == true
    }
    val esXiaomi = remember { android.os.Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco") }
    Seccion("Que el sistema no la cierre") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (sinRestricciones) Icons.Rounded.CheckCircle else Icons.Rounded.BatteryAlert,
                contentDescription = null,
                tint = if (sinRestricciones) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            )
            Text(
                if (sinRestricciones) "Batería sin restricciones" else "El ahorro de batería puede cortar la música",
                Modifier.padding(start = 8.dp),
            )
        }
        if (!sinRestricciones) {
            Button(onClick = {
                val pedir = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${contexto.packageName}"))
                if (!abrir(contexto, pedir)) abrir(contexto, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }) { Text("Quitar restricciones de batería") }
        }
        if (esXiaomi) {
            Nota("En Xiaomi (HyperOS/MIUI) además: activa «Inicio automático» y en Ahorro de batería elige «Sin restricciones».")
            OutlinedButton(onClick = {
                val autoinicio = Intent().setComponent(
                    ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
                )
                if (!abrir(contexto, autoinicio)) abrirFichaApp(contexto)
            }) { Text("Inicio automático") }
        }
        TextButton(onClick = { abrirFichaApp(contexto) }) { Text("Ficha de la app en Ajustes") }
    }
}

// ---------- Informe de errores ----------

@Composable
private fun SeccionErrores(vuelta: Int, avisar: (String) -> Unit) {
    val contexto = LocalContext.current
    var salidas by remember { mutableStateOf<List<RegistroErrores.Salida>>(emptyList()) }
    var fallos by remember { mutableStateOf<List<RegistroErrores.Fallo>>(emptyList()) }
    var abierto by remember { mutableStateOf<String?>(null) }
    var recarga by remember { mutableIntStateOf(0) }
    LaunchedEffect(vuelta, recarga) {
        val (s, f) = withContext(Dispatchers.IO) { RegistroErrores.salidas(contexto) to RegistroErrores.fallos(contexto) }
        salidas = s
        fallos = f
    }
    val problemas = salidas.filter { it.motivo !in setOf("Se cerró sola (normal)", "Se actualizó o cambió la app") }

    Seccion("Informe de cierres") {
        Nota("Si la app se cierra o se queda colgada, aquí queda apuntado por qué. Puedes compartir el informe.")
        if (problemas.isEmpty() && fallos.isEmpty()) {
            Text("Sin cierres inesperados. 👍")
        }
        problemas.take(8).forEach { s ->
            Column(Modifier.fillMaxWidth().clickable(enabled = s.traza != null) { abierto = s.traza }) {
                Text("${RegistroErrores.fecha(s.fecha)} · ${s.motivo}", fontWeight = FontWeight.Medium)
                if (s.detalle.isNotBlank() || s.enPrimerPlano) {
                    Nota(listOfNotNull(s.detalle.takeIf { it.isNotBlank() }, if (s.enPrimerPlano) "estaba en uso" else null).joinToString(" · "))
                }
            }
        }
        if (fallos.isNotEmpty()) {
            HorizontalDivider()
            Text("Errores guardados por Espoti", fontWeight = FontWeight.Medium)
            fallos.forEach { f ->
                Column(Modifier.fillMaxWidth().clickable { abierto = f.texto }.padding(vertical = 4.dp)) {
                    Text(RegistroErrores.fecha(f.fecha))
                    Nota(f.resumen)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val texto = RegistroErrores.informeCompleto(contexto)
                val enviar = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Informe de Espoti")
                    .putExtra(Intent.EXTRA_TEXT, texto)
                abrir(contexto, Intent.createChooser(enviar, "Compartir informe"))
            }) { Text("Compartir informe") }
            if (fallos.isNotEmpty()) {
                OutlinedButton(onClick = {
                    RegistroErrores.borrarFallos(contexto); recarga++; avisar("Errores borrados")
                }) { Text("Borrar") }
            }
        }
    }

    abierto?.let { texto ->
        AlertDialog(
            onDismissRequest = { abierto = null },
            confirmButton = { TextButton(onClick = { abierto = null }) { Text("Cerrar") } },
            text = {
                LazyColumn {
                    items(texto.lines()) { linea ->
                        Text(linea, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
            },
        )
    }
}

// ---------- Utilidades ----------

/** Abre una pantalla de otra app sin cerrarse si no existe (cada fabricante cambia las suyas). */
private fun abrir(contexto: Context, intent: Intent): Boolean =
    try {
        contexto.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

private fun abrirFichaApp(contexto: Context) {
    abrir(contexto, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null)))
}
