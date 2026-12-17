package com.catapult.cucharon.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.catapult.cucharon.extraer.ParaClaude
import com.catapult.cucharon.importar.Importador

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaImportar() {
    val ctx = LocalContext.current
    val estado by Importador.estado.collectAsState()
    var enlace by rememberSaveable { mutableStateOf("") }
    var pegandoTexto by remember { mutableStateOf(false) }
    var pegandoVarios by remember { mutableStateOf(false) }

    val elegirVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Importador.importarArchivo(ctx, uri, "video/*")
    }
    val elegirImagen = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Importador.importarArchivo(ctx, uri, "image/*")
    }

    // Si era una sola receta, al terminar directos a ella.
    LaunchedEffect(estado.recetaId) {
        val id = estado.recetaId ?: return@LaunchedEffect
        Importador.limpiar()
        Navegacion.sustituir(Destino.Ver(id))
    }

    // Que la pantalla no se apague a mitad (transcribir puede llevar un par de minutos).
    val vista = LocalView.current
    DisposableEffect(estado.activa) {
        vista.keepScreenOn = estado.activa
        onDispose { vista.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Importar receta") },
                navigationIcon = {
                    IconButton(onClick = { Navegacion.atras() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
                },
            )
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = enlace,
                onValueChange = { enlace = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Enlace del vídeo o de la web de la receta") },
                placeholder = { Text("https://vm.tiktok.com/…") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { ParaClaude.pegado(ctx)?.let { enlace = Importador.enlaceDe(it) ?: it.trim() } }) {
                        Icon(Icons.Default.ContentPaste, "Pegar")
                    }
                },
            )
            Button(
                onClick = { Importador.enlaceDe(enlace)?.let { Importador.importarEnlace(ctx, it); enlace = "" } },
                enabled = Importador.enlaceDe(enlace) != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (estado.activa) "Añadir a la cola" else "Sacar la receta") }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { elegirVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.VideoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Vídeo")
                }
                OutlinedButton(
                    onClick = { elegirImagen.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Image, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Captura")
                }
                OutlinedButton(onClick = { pegandoTexto = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Notes, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Texto")
                }
            }
            OutlinedButton(onClick = { pegandoVarios = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                Text("Varios enlaces a la vez")
            }
            Text(
                "Con una clave de IA gratis (Ajustes › IA gratis), Gemini ve el vídeo y saca la receta con sus " +
                    "cantidades; si se acaba su cupo, lo intentan las demás IAs y, si ninguna puede, el método sin IA. " +
                    "Si el autor enlaza la receta en su web, se saca de ahí, exacta. " +
                    "Puedes compartir varios vídeos seguidos o pegarlos todos juntos: se ponen en cola y siguen " +
                    "aunque bloquees el móvil.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (estado.activa || estado.registro.isNotEmpty() || estado.error != null || estado.terminadas.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (estado.activa) {
                            GatoCocinero(Modifier.fillMaxWidth(), etapa = estado.etapa)
                            Text(estado.actual, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.size(12.dp))
                                Text(estado.etapa, style = MaterialTheme.typography.titleSmall)
                            }
                            val p = estado.progreso
                            if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(Modifier.fillMaxWidth())
                            Spacer(Modifier.height(4.dp))
                        }
                        estado.registro.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        estado.error?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (estado.enCola.isNotEmpty()) {
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            Text("En cola (${estado.enCola.size})", style = MaterialTheme.typography.titleSmall)
                            estado.enCola.forEach {
                                Text("· $it", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (estado.terminadas.isNotEmpty() && estado.recetaId == null) {
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            Text("Importadas", style = MaterialTheme.typography.titleSmall)
                            estado.terminadas.forEach { (id, titulo) ->
                                Text(
                                    "✔ $titulo",
                                    Modifier.fillMaxWidth().clickable { Navegacion.ir(Destino.Ver(id)) }.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (estado.fallidas.isNotEmpty()) {
                            Text("No se pudieron importar: ${estado.fallidas.size}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (estado.activa) TextButton(onClick = { Importador.cancelar() }) { Text(if (estado.enCola.isEmpty()) "Cancelar" else "Cancelar todo") }
                            else TextButton(onClick = { Importador.limpiar() }) { Text("Cerrar") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pegandoTexto) {
        var texto by remember { mutableStateOf(ParaClaude.pegado(ctx).orEmpty()) }
        AlertDialog(
            onDismissRequest = { pegandoTexto = false },
            title = { Text("Texto de una receta") },
            text = {
                OutlinedTextField(
                    texto, { texto = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp),
                    placeholder = { Text("Pega aquí una receta copiada de WhatsApp, una web, una nota…") },
                )
            },
            confirmButton = {
                TextButton(enabled = texto.isNotBlank(), onClick = {
                    pegandoTexto = false
                    val url = Importador.enlaceDe(texto)
                    val varios = Importador.listaDeEnlaces(texto)
                    // Si solo son enlaces, se importan como enlaces.
                    if (varios.isNotEmpty()) Importador.importarVarios(ctx, varios)
                    else if (url != null && texto.trim().length < url.length + 40) Importador.importarEnlace(ctx, url)
                    else Importador.importarTexto(texto)
                }) { Text("Sacar la receta") }
            },
            dismissButton = { TextButton(onClick = { pegandoTexto = false }) { Text("Cancelar") } },
        )
    }

    if (pegandoVarios) DialogoVarios(onCerrar = { pegandoVarios = false })
}

/** Pegar muchos enlaces de golpe (uno por línea, separados por espacios o como sea). */
@Composable
private fun DialogoVarios(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    var texto by remember { mutableStateOf(ParaClaude.pegado(ctx).orEmpty().takeIf { Importador.enlaceDe(it) != null }.orEmpty()) }
    val urls = Importador.enlacesDe(texto)
    val repetidos = remember(urls) {
        val ya = Importador.clavesImportadas() + Importador.clavesEnCola()
        urls.count { Importador.claveVideo(it) in ya }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Importar varios") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    texto, { texto = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 300.dp),
                    placeholder = { Text("Pega aquí los enlaces de TikTok, YouTube, Instagram, webs…, uno por línea") },
                    trailingIcon = {
                        IconButton(onClick = {
                            ParaClaude.pegado(ctx)?.let { p -> texto = if (texto.isBlank()) p else texto.trimEnd() + "\n" + p }
                        }) { Icon(Icons.Default.ContentPaste, "Pegar") }
                    },
                )
                Text(
                    when (urls.size) {
                        0 -> "Todavía no hay ningún enlace."
                        1 -> "1 enlace."
                        else -> "${urls.size} enlaces."
                    } + if (repetidos > 0) " $repetidos ya ${if (repetidos == 1) "está" else "están"} en el recetario o en la cola: se saltan." else "",
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "Se sacan uno tras otro en segundo plano, aunque bloquees el móvil o cambies de app; la " +
                        "notificación enseña cómo va. En Xiaomi, si se para con la pantalla apagada, pon la " +
                        "batería de Chup Chup en «Sin restricciones».",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    ctx.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.fromParts("package", ctx.packageName, null),
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Abrir los ajustes de la app") }
            }
        },
        confirmButton = {
            TextButton(enabled = urls.size > repetidos, onClick = {
                Importador.importarVarios(ctx, urls)
                onCerrar()
            }) { Text(if (urls.size - repetidos > 1) "Importar ${urls.size - repetidos}" else "Importar") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } },
    )
}
