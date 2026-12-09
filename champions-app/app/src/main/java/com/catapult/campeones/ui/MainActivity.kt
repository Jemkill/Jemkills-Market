package com.catapult.campeones.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CatchingPokemon
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.catapult.campeones.datos.Datos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pantallas que se abren encima de las pestañas. */
sealed interface Ruta {
    data class Ficha(val pokemonId: Int) : Ruta
    data class Equipo(val equipoId: String) : Ruta
    data class Miembro(val equipoId: String, val hueco: Int) : Ruta
    /** Elegir el Pokémon de un hueco del equipo. */
    data class Elegir(val equipoId: String, val hueco: Int) : Ruta
}

class Navegador(private val pila: MutableList<Ruta>) {
    fun abrir(r: Ruta) { pila.add(r) }
    fun volver() { if (pila.isNotEmpty()) pila.removeAt(pila.lastIndex) }
    /** Cambia la pantalla de arriba por otra (al elegir Pokémon se pasa directamente a editarlo). */
    fun sustituir(r: Ruta) { volver(); abrir(r) }
}

class MainActivity : ComponentActivity() {

    /** Texto recibido con «Compartir» desde otra app (un equipo en formato Showdown). */
    private val textoRecibido = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        leerIntent(intent)
        setContent { TemaCampeones { Raiz(textoRecibido) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leerIntent(intent)
    }

    private fun leerIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_TEXT)?.let { textoRecibido.value = it }
    }
}

@Composable
private fun Raiz(textoRecibido: androidx.compose.runtime.MutableState<String?>) {
    val ctx = LocalContext.current
    var datos by remember { mutableStateOf<Datos?>(null) }
    LaunchedEffect(Unit) { datos = withContext(Dispatchers.IO) { Datos.cargar(ctx.applicationContext) } }
    val d = datos
    if (d == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    CompositionLocalProvider(LocalDatos provides d) { Contenido(textoRecibido) }
}

@Composable
private fun Contenido(textoRecibido: androidx.compose.runtime.MutableState<String?>) {
    var pestana by rememberSaveable { mutableStateOf(0) }
    val pila = remember { mutableStateListOf<Ruta>() }
    val nav = remember { Navegador(pila) }
    BackHandler(enabled = pila.isNotEmpty()) { nav.volver() }

    // Un equipo compartido desde otra app se abre en la pestaña de equipos, en el diálogo de importar.
    val recibido = textoRecibido.value
    LaunchedEffect(recibido) {
        if (recibido != null) {
            pestana = 1
            pila.clear()
        }
    }

    val arriba = pila.lastOrNull()
    if (arriba != null) {
        when (arriba) {
            is Ruta.Ficha -> PantallaFicha(arriba.pokemonId, nav)
            is Ruta.Equipo -> PantallaEquipo(arriba.equipoId, nav)
            is Ruta.Miembro -> PantallaMiembro(arriba.equipoId, arriba.hueco, nav)
            is Ruta.Elegir -> PantallaElegirPokemon(arriba.equipoId, arriba.hueco, nav)
        }
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = pestana == 0, onClick = { pestana = 0 },
                    icon = { Icon(Icons.Rounded.CatchingPokemon, null) }, label = { Text("Pokédex") },
                )
                NavigationBarItem(
                    selected = pestana == 1, onClick = { pestana = 1 },
                    icon = { Icon(Icons.Rounded.Groups, null) }, label = { Text("Equipos") },
                )
            }
        },
    ) { relleno ->
        Box(Modifier.padding(relleno)) {
            if (pestana == 0) PantallaPokedex(alElegir = { nav.abrir(Ruta.Ficha(it.id)) })
            else PantallaEquipos(nav, textoRecibido.value) { textoRecibido.value = null }
        }
    }
}
