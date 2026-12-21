package com.catapult.seeker.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.catapult.seeker.datos.Tipo

/** Qué pantalla se ve. Sin librería de navegación: son cuatro. */
sealed interface Pantalla {
    data object Lista : Pantalla
    data class Detalle(val id: String) : Pantalla
    data class Editar(val id: String?, val tipo: Tipo, val enlace: String? = null) : Pantalla
    data object Ajustes : Pantalla
}

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_DESEO = "deseo"
    }

    private var pila by mutableStateOf<List<Pantalla>>(listOf(Pantalla.Lista))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) abrirDesde(intent)
        setContent { TemaSeeker { Raiz() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        abrirDesde(intent)
    }

    /** Notificación (abre el deseo) o «Compartir» desde otra app (añade el enlace). */
    private fun abrirDesde(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_DESEO)?.let { pila = listOf(Pantalla.Lista, Pantalla.Detalle(it)); return }
        if (intent.action == Intent.ACTION_SEND) {
            val texto = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val enlace = Regex("""https?://\S+""").find(texto)?.value
            pila = listOf(Pantalla.Lista, Pantalla.Editar(null, Tipo.PRODUCTO, enlace ?: texto.trim().ifBlank { null }))
        }
    }

    private fun ir(p: Pantalla) { pila = pila + p }
    private fun atras() { if (pila.size > 1) pila = pila.dropLast(1) else finish() }

    @Composable
    private fun Raiz() {
        val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(Unit) { permiso.launch(Manifest.permission.POST_NOTIFICATIONS) }
        BackHandler(enabled = pila.size > 1) { atras() }

        when (val p = pila.last()) {
            Pantalla.Lista -> PantallaLista(
                abrir = { ir(Pantalla.Detalle(it)) },
                nuevo = { ir(Pantalla.Editar(null, it)) },
                ajustes = { ir(Pantalla.Ajustes) },
            )
            is Pantalla.Detalle -> PantallaDetalle(
                id = p.id,
                atras = ::atras,
                editar = { d -> ir(Pantalla.Editar(d.id, d.tipo)) },
            )
            is Pantalla.Editar -> PantallaEditor(
                id = p.id,
                tipo = p.tipo,
                enlaceInicial = p.enlace,
                atras = ::atras,
                guardado = { id ->
                    // Al crear uno nuevo se va a su ficha; al editar se vuelve a ella.
                    pila = if (p.id == null) pila.dropLast(1) + Pantalla.Detalle(id) else pila.dropLast(1)
                },
            )
            Pantalla.Ajustes -> PantallaAjustes(atras = ::atras)
        }
    }
}
