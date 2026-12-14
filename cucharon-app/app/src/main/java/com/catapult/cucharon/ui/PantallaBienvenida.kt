package com.catapult.cucharon.ui

import android.content.ClipboardManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.catapult.cucharon.R
import com.catapult.cucharon.importar.IA
import com.catapult.cucharon.importar.ServicioIA
import kotlinx.coroutines.launch

/**
 * Sale al abrir la app mientras no haya clave de Gemini (también al actualizar desde una versión sin IA):
 * explica para qué hace falta y guía paso a paso para conseguirla y pegarla.
 */
@Composable
fun PantallaBienvenida() {
    val ctx = LocalContext.current
    val enlaces = LocalUriHandler.current
    val ambito = rememberCoroutineScope()
    var clave by remember { mutableStateOf(IA.clave(ServicioIA.GEMINI).orEmpty()) }
    var probando by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf("") }
    var lista by remember { mutableStateOf(false) }

    Scaffold { relleno ->
        Column(
            Modifier.fillMaxSize().padding(relleno).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Image(
                painterResource(R.drawable.ic_launcher_imagen), contentDescription = null,
                modifier = Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)).align(Alignment.CenterHorizontally),
            )
            Text(
                "Bienvenido a Chup Chup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Text(
                "Comparte un vídeo de cocina de TikTok, YouTube o Instagram con Chup Chup y te saca la receta: " +
                    "ingredientes con sus cantidades y los pasos, en español.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                "Para que la saque bien hace falta una clave gratuita de Gemini, la IA de Google, que «ve» el vídeo. " +
                    "Se hace una sola vez, tarda un par de minutos y no pide tarjeta.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Paso(1, "Abre la web de Google AI Studio con este botón.") {
                Button(onClick = { enlaces.openUri(ServicioIA.GEMINI.webClave) }) { Text("Abrir Google AI Studio") }
            }
            Paso(2, "Entra con tu cuenta de Google y acepta las condiciones si te las pide.")
            Paso(3, "Pulsa «Create API key» (Crear clave de API). Si pregunta por un proyecto, deja el que propone.")
            Paso(4, "Copia la clave que aparece (empieza por «AIza») y vuelve a Chup Chup.")
            Paso(5, "Pégala aquí y pruébala.") {
                OutlinedTextField(
                    value = clave, onValueChange = { clave = it.trim(); mensaje = ""; lista = false },
                    label = { Text("Clave de Gemini") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val texto = ctx.getSystemService(ClipboardManager::class.java)?.primaryClip
                            ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty()
                        if (texto.isNotBlank()) { clave = texto; mensaje = ""; lista = false }
                        else mensaje = "No hay nada copiado."
                    }) { Text("Pegar") }
                    Button(enabled = clave.isNotBlank() && !probando, onClick = {
                        ambito.launch {
                            probando = true
                            mensaje = try {
                                IA.probar(ServicioIA.GEMINI, clave)
                                IA.guardarClave(ServicioIA.GEMINI, clave)
                                lista = true
                                "✔ ¡Lista! Ya puedes compartir vídeos con Chup Chup."
                            } catch (e: Exception) {
                                "✖ ${e.message}. Revisa que la has copiado entera."
                            }
                            probando = false
                        }
                    }) { Text("Guardar y probar") }
                }
                if (probando) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (mensaje.isNotBlank()) Text(
                    mensaje, style = MaterialTheme.typography.bodyMedium,
                    color = if (lista) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }

            if (lista) {
                Button(onClick = { IA.marcarBienvenida() }, modifier = Modifier.fillMaxWidth()) { Text("Empezar") }
            } else {
                TextButton(onClick = { IA.marcarBienvenida() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Ahora no")
                }
            }
            Text(
                "Sin clave la app funciona, pero saca las recetas mucho peor. Puedes ponerla cuando quieras en " +
                    "Ajustes › IA gratis, donde también hay servicios de reserva (Groq, OpenRouter, Cerebras, Mistral) " +
                    "por si se acaba el cupo diario de Gemini. La clave se guarda solo en este móvil.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Paso(numero: Int, texto: String, extra: (@Composable () -> Unit)? = null) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$numero", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(texto, style = MaterialTheme.typography.bodyLarge)
                extra?.invoke()
            }
        }
    }
}
