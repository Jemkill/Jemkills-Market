package com.catapult.cucharon.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.IntentCompat
import com.catapult.cucharon.importar.IA
import com.catapult.cucharon.importar.Importador

/** Pantallas de la app. Navegación sencilla con una pila. */
sealed interface Destino {
    data object Lista : Destino
    data object Importar : Destino
    data object Ajustes : Destino
    data object Categorias : Destino
    data class Ver(val id: String) : Destino
    /** id nulo: receta nueva escrita a mano. */
    data class Editar(val id: String?) : Destino
}

object Navegacion {
    val pila = mutableStateListOf<Destino>(Destino.Lista)
    fun ir(d: Destino) { pila.add(d) }
    fun atras() { if (pila.size > 1) pila.removeAt(pila.lastIndex) }
    fun sustituir(d: Destino) { if (pila.size > 1) pila[pila.lastIndex] = d else pila.add(d) }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) recibir(intent)
        setContent { TemaCucharon { App() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recibir(intent)
    }

    /** Lo que llega con «Compartir» desde TikTok, YouTube, la galería... */
    private fun recibir(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val tipo = intent.type.orEmpty()
        if (tipo.startsWith("image/") || tipo.startsWith("video/")) {
            val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
            Importador.importarArchivo(this, uri, tipo)
        } else {
            val texto = listOfNotNull(intent.getStringExtra(Intent.EXTRA_TEXT), intent.getStringExtra(Intent.EXTRA_SUBJECT)).joinToString(" ")
            if (texto.isBlank()) return
            val url = Importador.enlaceDe(texto)
            // Un enlace (con o sin «Mira este vídeo…») o una receta copiada como texto.
            if (url != null && texto.trim().length < url.length + 120) Importador.importarEnlace(this, url)
            else Importador.importarTexto(texto)
        }
        if (Navegacion.pila.lastOrNull() != Destino.Importar) Navegacion.ir(Destino.Importar)
    }
}

@Composable
private fun App() {
    val bienvenidaVista by IA.bienvenidaVista.collectAsState()
    if (!bienvenidaVista) {
        PantallaBienvenida()
        return
    }
    BackHandler(enabled = Navegacion.pila.size > 1) { Navegacion.atras() }
    when (val d = Navegacion.pila.last()) {
        Destino.Lista -> PantallaLista()
        Destino.Importar -> PantallaImportar()
        Destino.Ajustes -> PantallaAjustes()
        Destino.Categorias -> PantallaCategorias()
        is Destino.Ver -> PantallaReceta(d.id)
        is Destino.Editar -> PantallaEditar(d.id)
    }
}
