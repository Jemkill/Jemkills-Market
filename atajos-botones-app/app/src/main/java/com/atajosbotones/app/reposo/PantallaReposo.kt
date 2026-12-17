package com.atajosbotones.app.reposo

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.atajosbotones.app.shh.logica.Permisos
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver

@Composable
fun PantallaReposo() {
    val contexto = LocalContext.current
    val alVolver = rememberAlVolver()
    var a by remember(alVolver) { mutableStateOf(PrefsReposo.leer(contexto)) }
    var calendarioConcedido by remember(alVolver) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(contexto, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val accesoNotificaciones = remember(alVolver) { Permisos.accesoNotificaciones(contexto) }

    fun guardar(nuevo: AjustesReposo) {
        a = nuevo
        PrefsReposo.guardar(contexto, nuevo)
        Reposo.alCambiarAjustes()
    }

    val pedirCalendario = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { si ->
        calendarioConcedido = si
    }

    var fotos by remember { mutableStateOf(PrefsReposo.fotos(contexto)) }
    val elegirFotos = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uris.forEach {
            try {
                contexto.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
        val todas = (fotos + uris.map { it.toString() }).distinct()
        fotos = todas
        PrefsReposo.guardarFotos(contexto, todas)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Reposo") {
            TextoSecundario(
                "Como StandBy del iPhone: con el móvil cargando, en horizontal, quieto y bloqueado, se enciende a " +
                    "pantalla completa. Desliza a un lado para pasar entre widgets, fotos y reloj, y arriba o abajo para " +
                    "cambiar de widget o de estilo de reloj. Mantén pulsado para salir (pide desbloquear); desenchufar o " +
                    "girar el móvil también lo quita.",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Usar el modo reposo", Modifier.weight(1f))
                Switch(checked = a.activo, onCheckedChange = { guardar(a.copy(activo = it)) })
            }
            Button(onClick = { Reposo.abrir(contexto, prueba = true) }) { Text("Probar ahora") }
        }

        Tarjeta("Colores") {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                Interruptor(
                    "Material You",
                    "Los colores de tu fondo de pantalla, como el resto de Catapult. Lo que cambies abajo manda.",
                    a.materialYou,
                ) { guardar(a.copy(materialYou = it)); a = PrefsReposo.leer(contexto) }
            }
            if (!a.materialYou) {
                Text("Color principal", style = MaterialTheme.typography.labelLarge)
                TextoSecundario("Lo siguen el reloj digital, el segundero, los títulos y el círculo de hoy si no les pones otro.")
                Muestras(a.color) { guardar(a.copy(color = it)) }
            }
            var abierto by remember { mutableStateOf<ColorReposo?>(null) }
            ColorReposo.entries.groupBy { it.grupo }.forEach { (grupo, lista) ->
                Text(grupo, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                lista.forEach { k ->
                    val propio = a.colores.containsKey(k)
                    Row(
                        Modifier.fillMaxWidth().clickable { abierto = if (abierto == k) null else k }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(k.nombre)
                            if (!propio) TextoSecundario(if (k.principal) "Como el principal" else "De serie")
                        }
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(Color(a.col(k)))
                                .border(1.dp, Color.Gray, CircleShape),
                        )
                    }
                    if (abierto == k) {
                        com.atajosbotones.app.tema.SelectorColor(a.col(k)) { nuevo ->
                            // El fondo de las notificaciones guarda su transparencia.
                            val c = if (k == ColorReposo.AVISO_FONDO) (nuevo and 0x00FFFFFF) or 0xF0000000.toInt() else nuevo or 0xFF000000.toInt()
                            guardar(a.copy(colores = a.colores + (k to c)))
                        }
                        if (propio) {
                            androidx.compose.material3.TextButton(onClick = { guardar(a.copy(colores = a.colores - k)) }) {
                                Text(if (k.principal) "Volver al principal" else "Volver al de serie")
                            }
                        }
                    }
                }
            }
            if (a.colores.isNotEmpty()) {
                androidx.compose.material3.OutlinedButton(onClick = { guardar(a.copy(colores = emptyMap())) }) { Text("Restablecer todos los colores") }
            }
        }

        Tarjeta("Modo noche") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModoNoche.entries.forEach { m ->
                    FilterChip(selected = a.noche == m, onClick = { guardar(a.copy(noche = m)) }, label = { Text(m.nombre) })
                }
            }
            TextoSecundario(a.noche.explicacion + " Todo pasa a rojo tenue y el brillo baja al mínimo.")
        }

        Tarjeta("Widgets") {
            TextoSecundario("Dos pilas, una a cada lado; cada una se desliza arriba y abajo. Toca para poner o quitar (en el orden en que los tocas).")
            Text("Izquierda", style = MaterialTheme.typography.labelLarge)
            Pila(a.pilaIzq) { guardar(a.copy(pilaIzq = it)) }
            Text("Derecha", style = MaterialTheme.typography.labelLarge)
            Pila(a.pilaDer) { guardar(a.copy(pilaDer = it)) }
            if (!calendarioConcedido) {
                TextoSecundario("Calendario y Agenda necesitan leer tu calendario.")
                Button(onClick = { pedirCalendario.launch(Manifest.permission.READ_CALENDAR) }) { Text("Permitir el calendario") }
            }
            TextoSecundario("El Tiempo sale de los widgets de Catapult (Widgets › Tiempo) y Música, del acceso a notificaciones.")
        }

        Tarjeta("Fotos") {
            TextoSecundario(
                if (fotos.isEmpty()) "Elige las fotos que quieres ver; Catapult solo puede abrir esas."
                else "${fotos.size} fotos. Toca la pantalla o desliza arriba para pasar a la siguiente.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { elegirFotos.launch(arrayOf("image/*")) }) { Text(if (fotos.isEmpty()) "Elegir fotos" else "Añadir más") }
                if (fotos.isNotEmpty()) {
                    androidx.compose.material3.OutlinedButton(onClick = {
                        fotos.forEach {
                            try {
                                contexto.contentResolver.releasePersistableUriPermission(
                                    android.net.Uri.parse(it), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            } catch (_: Exception) {
                            }
                        }
                        fotos = emptyList()
                        PrefsReposo.guardarFotos(contexto, emptyList())
                    }) { Text("Quitarlas") }
                }
            }
            Text("Cambiar cada", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 s", 60 to "1 min", 300 to "5 min", 900 to "15 min").forEach { (seg, nombre) ->
                    FilterChip(selected = a.cadaFoto == seg, onClick = { guardar(a.copy(cadaFoto = seg)) }, label = { Text(nombre) })
                }
            }
        }

        Tarjeta("Mascotas pixel art") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mascota.entries.forEach { m ->
                    FilterChip(selected = a.mascota == m, onClick = { guardar(a.copy(mascota = m)) }, label = { Text(m.nombre) })
                }
            }
            TextoSecundario("Pasean por abajo en los widgets y el reloj. Como el móvil está cargando, no gastan batería.")
        }

        Tarjeta("Notificaciones") {
            Interruptor(
                "Enseñar las que llegan",
                if (accesoNotificaciones) "A pantalla completa, con el icono de la app; toca para abrirla. Lo que dicen se ve igual que en la pantalla de bloqueo (Pantalla de bloqueo › Enseñar lo que dicen)."
                else "Usa el acceso a notificaciones de Shh: actívalo en Permisos.",
                a.notificaciones,
            ) { guardar(a.copy(notificaciones = it)) }
        }
    }
}

@Composable
private fun Pila(lista: List<WidgetReposo>, alCambiar: (List<WidgetReposo>) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WidgetReposo.entries.forEach { w ->
            val i = lista.indexOf(w)
            FilterChip(
                selected = i >= 0,
                onClick = {
                    if (i >= 0) {
                        if (lista.size > 1) alCambiar(lista - w)
                    } else {
                        alCambiar(lista + w)
                    }
                },
                label = { Text(if (i >= 0) "${i + 1}. ${w.nombre}" else w.nombre) },
            )
        }
    }
}

@Composable
private fun Interruptor(titulo: String, explicacion: String?, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo)
            if (explicacion != null) TextoSecundario(explicacion)
        }
        Switch(checked = valor, onCheckedChange = alCambiar)
    }
}

@Composable
private fun Muestras(elegido: Int, alElegir: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        COLORES_REPOSO.forEach { (_, color) ->
            val sel = color == elegido
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else Color.DarkGray, CircleShape)
                    .clickable { alElegir(color) },
            )
        }
    }
}
