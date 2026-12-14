package com.catapult.campeones.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
    /** Editar un set guardado en Favoritos. */
    data class Set(val setId: String) : Ruta
    /** Editar uno de los dos Pokémon de la calculadora de daño. */
    data class CalcLado(val lado: Int) : Ruta
}

/** Parte de la app a la que pertenece cada pantalla (para pintarla con su color). */
private fun parteDe(r: Ruta, pestana: Parte): Parte = when (r) {
    is Ruta.Ficha -> if (pestana == Parte.FAVORITOS) Parte.FAVORITOS else Parte.POKEDEX
    is Ruta.Set -> Parte.FAVORITOS
    is Ruta.Equipo, is Ruta.Miembro, is Ruta.Elegir -> Parte.EQUIPOS
    is Ruta.CalcLado -> Parte.CALCULADORA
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Contenido(textoRecibido: androidx.compose.runtime.MutableState<String?>) {
    var pestana by rememberSaveable { mutableStateOf(Parte.POKEDEX) }
    val pila = remember { mutableStateListOf<Ruta>() }
    val nav = remember { Navegador(pila) }
    // La búsqueda y la posición de la Pokédex se guardan aquí para no perderlas al abrir una ficha.
    val filtroPokedex = remember { Filtro() }
    val filtroElegir = remember { Filtro().apply { verFiltros = true } }
    val rejilla = rememberLazyGridState()
    val calculadora = remember { EstadoCalc() }
    BackHandler(enabled = pila.isNotEmpty()) { nav.volver() }
    BackHandler(enabled = pila.isEmpty() && pestana != Parte.POKEDEX) { pestana = Parte.POKEDEX }

    // Un equipo compartido desde otra app se abre en la pestaña de equipos, en el diálogo de importar.
    val recibido = textoRecibido.value
    LaunchedEffect(recibido) {
        if (recibido != null) {
            pestana = Parte.EQUIPOS
            pila.clear()
        }
    }

    val arriba = pila.lastOrNull()
    if (arriba != null) {
        TemaParte(parteDe(arriba, pestana)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                when (arriba) {
                    is Ruta.Ficha -> PantallaFicha(arriba.pokemonId, nav)
                    is Ruta.Equipo -> PantallaEquipo(arriba.equipoId, nav)
                    is Ruta.Miembro -> PantallaMiembro(arriba.equipoId, arriba.hueco, nav)
                    is Ruta.Elegir -> PantallaElegirPokemon(arriba.equipoId, arriba.hueco, nav, filtroElegir)
                    is Ruta.Set -> PantallaSet(arriba.setId, nav)
                    is Ruta.CalcLado -> PantallaCalcLado(calculadora, arriba.lado, nav)
                }
            }
        }
        return
    }

    TemaParte(pestana) {
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Parte.entries.forEach { p ->
                        NavigationBarItem(
                            selected = pestana == p, onClick = { pestana = p },
                            icon = { Icon(p.icono, null) }, label = { Text(p.titulo) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = p.color.copy(alpha = .22f),
                                selectedIconColor = p.color,
                                selectedTextColor = p.color,
                            ),
                        )
                    }
                }
            },
        ) { relleno ->
            // Solo se descuenta lo de abajo (la barra de pestañas): la barra de estado la gestiona cada pantalla.
            val m = Modifier.fillMaxSize().padding(bottom = relleno.calculateBottomPadding())
                .consumeWindowInsets(PaddingValues(bottom = relleno.calculateBottomPadding()))
            when (pestana) {
                Parte.POKEDEX -> PantallaPokedex(filtroPokedex, rejilla, m) { nav.abrir(Ruta.Ficha(it.id)) }
                Parte.FAVORITOS -> PantallaFavoritos(nav, irAPokedex = { pestana = Parte.POKEDEX }, modifier = m)
                Parte.EQUIPOS -> PantallaEquipos(nav, textoRecibido.value, m) { textoRecibido.value = null }
                Parte.CALCULADORA -> PantallaCalculadora(calculadora, nav, m)
            }
        }
    }
}
