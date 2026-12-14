package com.catapult.cucharon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.catapult.cucharon.BuildConfig
import com.catapult.cucharon.datos.Ajustes
import com.catapult.cucharon.datos.Modo
import com.catapult.cucharon.datos.MotorVoz
import com.catapult.cucharon.importar.IA
import com.catapult.cucharon.importar.ServicioIA
import com.catapult.cucharon.importar.Video
import com.catapult.cucharon.importar.Voz
import com.catapult.cucharon.importar.VozGoogle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaAjustes() {
    val ctx = LocalContext.current
    val prefs by Ajustes.valor.collectAsState()
    val ambito = rememberCoroutineScope()

    var versionYtdlp by remember { mutableStateOf<String?>(null) }
    var actualizando by remember { mutableStateOf(false) }
    var mensajeYtdlp by remember { mutableStateOf("") }
    var modeloListo by remember { mutableStateOf(Voz.modeloListo(ctx)) }
    var bajandoModelo by remember { mutableStateOf<Float?>(null) }
    var mensajeVoz by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        versionYtdlp = withContext(Dispatchers.IO) { runCatching { Video.esperar(); Video.version(ctx) }.getOrNull() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = { IconButton(onClick = { Navegacion.atras() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
            )
        },
    ) { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SeccionIA()

            Seccion("Recetario") {
                OutlinedButton(onClick = { Navegacion.ir(Destino.Categorias) }) { Text("Gestionar categorías") }
            }

            Seccion("Fuentes rápidas") {
                Interruptor("Web de la receta", "Si el vídeo enlaza la receta en la web del autor, se saca de ahí, exacta.", prefs.web) {
                    Ajustes.cambiar(prefs.copy(web = it))
                }
                Interruptor("Comentarios del autor", "Comentarios fijados o escritos por quien subió el vídeo (hasta 45 s).", prefs.comentarios) {
                    Ajustes.cambiar(prefs.copy(comentarios = it))
                }
                Interruptor("Subtítulos", "Escritos o automáticos, en español si los hay.", prefs.subtitulos) {
                    Ajustes.cambiar(prefs.copy(subtitulos = it))
                }
                Interruptor("Traducir al español", "Recetas en inglés, italiano, francés... se traducen sin conexión (~30 MB por idioma la primera vez).", prefs.traducir) {
                    Ajustes.cambiar(prefs.copy(traducir = it))
                }
                Interruptor("Buscar en internet si falta", "Si el vídeo no trae la receta, busca la misma por su nombre en webs de recetas (se avisa en la receta).", prefs.buscarInternet) {
                    Ajustes.cambiar(prefs.copy(buscarInternet = it))
                }
            }

            Seccion("Escuchar el audio") {
                Text(
                    "Transcribe lo que se dice en el vídeo, sin conexión. Hace falta bajar el vídeo; tarda más.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Opciones(prefs.audio) { Ajustes.cambiar(prefs.copy(audio = it)) }
                HorizontalDivider()
                Text("Motor de voz", style = MaterialTheme.typography.bodyLarge)
                MotorVoz.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = m == prefs.motorVoz, onClick = { Ajustes.cambiar(prefs.copy(motorVoz = m)) }, role = Role.RadioButton),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = m == prefs.motorVoz, onClick = null)
                        Text(m.texto, Modifier.padding(start = 8.dp))
                    }
                }
                Text(
                    if (VozGoogle.disponible(ctx)) "Este móvil tiene la voz de Google en el dispositivo." else "Este móvil no tiene la voz de Google en el dispositivo: se usa Vosk.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Seccion("Leer el texto del vídeo") {
                Text(
                    "Lee los rótulos que salen escritos en el vídeo (OCR sin conexión). Hace falta bajar el vídeo.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Opciones(prefs.pantalla) { Ajustes.cambiar(prefs.copy(pantalla = it)) }
            }

            Seccion("Reconocimiento de voz") {
                Text(
                    if (modeloListo) "Instalado (español, ${Voz.TAMANO_MB} MB)." else "Sin instalar: se baja solo la primera vez que haga falta (${Voz.TAMANO_MB} MB).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                bajandoModelo?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
                if (mensajeVoz.isNotBlank()) Text(mensajeVoz, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    enabled = bajandoModelo == null,
                    onClick = {
                        if (modeloListo) {
                            Voz.borrarModelo(ctx); modeloListo = false; mensajeVoz = "Borrado."
                        } else ambito.launch {
                            bajandoModelo = 0f
                            mensajeVoz = try {
                                Voz.descargarModelo(ctx) { p -> bajandoModelo = p }
                                modeloListo = true
                                "Instalado."
                            } catch (e: Exception) {
                                "No se pudo descargar: ${e.message}"
                            }
                            bajandoModelo = null
                        }
                    },
                ) { Text(if (modeloListo) "Borrar" else "Descargar ahora") }
            }

            Seccion("Lector de vídeos (yt-dlp)") {
                Text("Versión: ${versionYtdlp ?: "…"}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Si TikTok, YouTube o Instagram cambian algo y deja de leer los vídeos, actualízalo aquí.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (actualizando) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (mensajeYtdlp.isNotBlank()) Text(mensajeYtdlp, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(enabled = !actualizando, onClick = {
                    ambito.launch {
                        actualizando = true
                        mensajeYtdlp = try {
                            val r = Video.actualizar(ctx)
                            versionYtdlp = withContext(Dispatchers.IO) { Video.version(ctx) }
                            if ("already" in r) "Ya estaba al día." else "Actualizado."
                        } catch (e: Exception) {
                            "No se pudo actualizar: ${e.message}"
                        }
                        actualizando = false
                    }
                }) { Text("Actualizar el lector de vídeos") }
            }

            Text(
                "Chup Chup ${BuildConfig.VERSION_NAME} · sin cuentas ni pagos. Las claves de IA se guardan solo en este móvil.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Seccion(titulo: String, contenido: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            contenido()
        }
    }
}

@Composable
private fun Interruptor(titulo: String, detalle: String, valor: Boolean, cambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge)
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = valor, onCheckedChange = cambiar)
    }
}

@Composable
private fun Opciones(actual: Modo, elegir: (Modo) -> Unit) {
    Column {
        Modo.entries.forEach { m ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = m == actual, onClick = { elegir(m) }, role = Role.RadioButton).padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = m == actual, onClick = null)
                Text(m.texto, Modifier.padding(start = 8.dp))
            }
        }
    }
}


/** Claves de los servicios de IA gratis, en el orden en que se prueban. */
@Composable
private fun SeccionIA() {
    val claves by IA.claves.collectAsState()
    Seccion("IA gratis (lo que mejor saca las recetas)") {
        Text(
            "Con una clave gratuita (sin tarjeta), una IA entiende el vídeo como una persona: cantidades, pasos y " +
                "sin las muletillas del creador. Se prueban en este orden y, si a una se le acaba el cupo gratis, " +
                "se pasa a la siguiente. Con la de Gemini basta; las demás son de reserva. Sin ninguna, se usa el " +
                "método sin IA (mucho peor). Lo que se envía son el vídeo y sus textos públicos.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = { IA.verBienvenida() }) { Text("Guía paso a paso para la clave de Gemini") }
        ServicioIA.entries.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider()
            FilaClave(s, claves[s].orEmpty())
        }
    }
}

@Composable
private fun FilaClave(s: ServicioIA, guardada: String) {
    val ambito = rememberCoroutineScope()
    val enlaces = LocalUriHandler.current
    var texto by remember(guardada) { mutableStateOf(guardada) }
    var ver by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf("") }
    var probando by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(s.nombre + if (guardada.isNotBlank()) "  ✔" else "", style = MaterialTheme.typography.bodyLarge)
        Text(s.detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = texto, onValueChange = { texto = it; mensaje = "" },
            label = { Text("Clave") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (ver) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { TextButton(onClick = { ver = !ver }) { Text(if (ver) "Ocultar" else "Ver") } },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(enabled = !probando, onClick = {
                IA.guardarClave(s, texto)
                if (texto.isBlank()) mensaje = "Quitada."
                else ambito.launch {
                    probando = true
                    mensaje = try { IA.probar(s, texto.trim()) } catch (e: Exception) { "✖ ${e.message}" }
                    probando = false
                }
            }) { Text(if (texto.isBlank() && guardada.isNotBlank()) "Quitar" else "Guardar y probar") }
            TextButton(onClick = { enlaces.openUri(s.webClave) }) { Text("Conseguir clave") }
        }
        if (probando) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (mensaje.isNotBlank()) Text(mensaje, style = MaterialTheme.typography.bodySmall)
    }
}
