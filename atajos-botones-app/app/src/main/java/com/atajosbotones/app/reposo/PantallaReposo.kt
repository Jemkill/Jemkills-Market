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
        if (si) guardar(a.copy(calendario = true))
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Reposo") {
            TextoSecundario(
                "Como el modo StandBy del iPhone: con el móvil cargando, en horizontal, quieto y bloqueado, se " +
                    "enciende un reloj grande. Un toque lo quita y pide desbloquear; desenchufar o girar el móvil, también.",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Usar el modo reposo", Modifier.weight(1f))
                Switch(checked = a.activo, onCheckedChange = { guardar(a.copy(activo = it)) })
            }
            Button(onClick = { Reposo.abrir(contexto, prueba = true) }) { Text("Probar ahora") }
        }

        Tarjeta("Diseño") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Diseno.entries.forEach { d ->
                    FilterChip(selected = a.diseno == d, onClick = { guardar(a.copy(diseno = d)) }, label = { Text(d.nombre) })
                }
            }
            TextoSecundario(a.diseno.explicacion)
        }

        Tarjeta("Colores") {
            Text("Reloj", style = MaterialTheme.typography.labelLarge)
            Muestras(a.colorReloj) { guardar(a.copy(colorReloj = it)) }
            Text("Textos", style = MaterialTheme.typography.labelLarge)
            Muestras(a.colorAcento) { guardar(a.copy(colorAcento = it)) }
            Interruptor(
                "Modo noche",
                "De 23:00 a 7:00, todo en rojo tenue y con el brillo al mínimo para no deslumbrar.",
                a.modoNoche,
            ) { guardar(a.copy(modoNoche = it)) }
            Interruptor("Segundos", null, a.segundos) { guardar(a.copy(segundos = it)) }
        }

        Tarjeta("Mascotas pixel art") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mascota.entries.forEach { m ->
                    FilterChip(selected = a.mascota == m, onClick = { guardar(a.copy(mascota = m)) }, label = { Text(m.nombre) })
                }
            }
            TextoSecundario("Pasean por la parte de abajo. Como el móvil está cargando, no gastan batería.")
        }

        Tarjeta("Qué se muestra") {
            Interruptor("Próxima alarma", "La de cualquier app de reloj.", a.alarma) { guardar(a.copy(alarma = it)) }
            Interruptor(
                "Agenda",
                if (calendarioConcedido) "Eventos de hoy y mañana de todos tus calendarios." else "Pide el permiso del calendario.",
                a.calendario && calendarioConcedido,
            ) { si ->
                if (si && !calendarioConcedido) pedirCalendario.launch(Manifest.permission.READ_CALENDAR)
                else guardar(a.copy(calendario = si))
            }
            Interruptor(
                "Notificaciones",
                if (accesoNotificaciones) "Las que tienes pendientes, agrupadas por app."
                else "Usa el acceso a notificaciones de Shh: actívalo en Permisos.",
                a.notificaciones,
            ) { guardar(a.copy(notificaciones = it)) }
            Interruptor(
                "Ocultar el contenido",
                "Solo la app y cuántas hay («WhatsApp · 3»): la pantalla se ve sin desbloquear.",
                a.ocultarContenido,
            ) { guardar(a.copy(ocultarContenido = it)) }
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
