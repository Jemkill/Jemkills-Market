package com.atajosbotones.app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import com.atajosbotones.app.logica.Avisos

/**
 * Pregunta de una rutina («Elegir de un menú» o Sí/No), como las alertas de Atajos de iOS.
 * Se abre sola si estás usando el móvil o al tocar la notificación o uno de sus botones.
 */
class PreguntaActivity : ComponentActivity() {
    private var token = -1
    private var respondida = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        token = intent.getIntExtra(EXTRA_TOKEN, -1)
        val pregunta = intent.getStringExtra(EXTRA_PREGUNTA).orEmpty()
        val opciones = intent.getStringArrayListExtra(EXTRA_OPCIONES).orEmpty()
        val elegida = intent.getIntExtra(EXTRA_ELEGIDA, -1)

        if (!Avisos.estaPendiente(token)) {
            Toast.makeText(this, "Esta pregunta ya no está activa.", Toast.LENGTH_SHORT).show()
            return finish()
        }
        // Botón de la notificación: se responde directamente.
        if (elegida >= 0) return responder(elegida)

        setContent {
            TemaAtajos {
                AlertDialog(
                    onDismissRequest = { responder(null) },
                    title = { Text(pregunta) },
                    text = {
                        Column {
                            opciones.forEachIndexed { i, opcion ->
                                OutlinedButton(onClick = { responder(i) }, modifier = Modifier.fillMaxWidth()) {
                                    Text(opcion)
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { responder(null) }) { Text("Cancelar") } },
                )
            }
        }
    }

    private fun responder(indice: Int?) {
        if (!respondida) {
            respondida = true
            Avisos.responder(token, indice)
        }
        finish()
    }

    companion object {
        private const val EXTRA_TOKEN = "token"
        private const val EXTRA_PREGUNTA = "pregunta"
        private const val EXTRA_OPCIONES = "opciones"
        private const val EXTRA_ELEGIDA = "elegida"

        fun intent(contexto: Context, token: Int, pregunta: String, opciones: List<String>, elegida: Int): Intent =
            Intent(contexto, PreguntaActivity::class.java)
                .putExtra(EXTRA_TOKEN, token)
                .putExtra(EXTRA_PREGUNTA, pregunta)
                .putStringArrayListExtra(EXTRA_OPCIONES, ArrayList(opciones))
                .putExtra(EXTRA_ELEGIDA, elegida)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
    }
}
