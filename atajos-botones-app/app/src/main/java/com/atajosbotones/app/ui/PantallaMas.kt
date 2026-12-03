package com.atajosbotones.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.buscador.AjustesActivity
import com.atajosbotones.app.buscador.SearchActivity
import com.atajosbotones.app.escudo.EscudoActivity
import com.atajosbotones.app.escudo.EscudoVpn
import com.atajosbotones.app.escudo.Registro

/** Las otras dos partes de la app: el Buscador y Escudo (bloqueo de anuncios). */
@Composable
fun PantallaMas() {
    val contexto = LocalContext.current
    // Se relee al volver a la pantalla (el escudo se enciende y apaga desde fuera).
    rememberAlVolver()
    val escudoActivo = EscudoVpn.activo

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Tarjeta("Buscador") {
            TextoSecundario(
                "Busca apps, contactos, documentos y ajustes al estilo de Spotlight. Se abre deslizando hacia " +
                    "abajo en la pantalla de inicio, con su propio icono, desde Ajustes rápidos o como asistente.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    contexto.startActivity(Intent(contexto, SearchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Abrir") }
                OutlinedButton(onClick = {
                    contexto.startActivity(Intent(contexto, AjustesActivity::class.java))
                }) { Text("Ajustes del Buscador") }
            }
        }

        Tarjeta("Escudo · bloqueo de anuncios") {
            TextoSecundario(
                if (escudoActivo) {
                    "Activo: ${Registro.bloqueadas.get()} anuncios y rastreadores bloqueados desde que se encendió."
                } else {
                    "Apagado. Bloquea anuncios y rastreadores en todas las apps y en cualquier red (WiFi o datos) " +
                        "con una VPN local que solo filtra el DNS."
                },
            )
            TextoSecundario(
                "Mientras está encendido también mantiene viva la app: si el sistema para la accesibilidad, se " +
                    "reactiva en segundos (con el permiso de ADB).",
            )
            Button(onClick = { contexto.startActivity(Intent(contexto, EscudoActivity::class.java)) }) {
                Text(if (escudoActivo) "Abrir Escudo" else "Configurar y encender")
            }
        }
    }
}
