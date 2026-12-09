package com.catapult.dexteca.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Pantallas que se abren encima de las pestañas. */
sealed interface Ruta {
    /** Una página de la wiki (por número; si aún no se conoce, por título). */
    data class Articulo(val id: Long?, val titulo: String, val parte: Parte) : Ruta
    data class Buscar(val parte: Parte) : Ruta
}

class Navegador(private val pila: MutableList<Ruta>) {
    /** Posición de desplazamiento de cada página abierta, para volver a ella al regresar. */
    val posiciones = mutableMapOf<Int, Int>()
    val profundidad get() = pila.size

    fun abrir(r: Ruta) { pila.add(r) }
    fun volver() {
        if (pila.isNotEmpty()) {
            posiciones.remove(pila.size)
            pila.removeAt(pila.lastIndex)
        }
    }
    fun sustituir(r: Ruta) {
        posiciones.remove(pila.size)
        if (pila.isNotEmpty()) pila.removeAt(pila.lastIndex)
        pila.add(r)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { TemaParte(Parte.POKEDEX) { Contenido() } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Contenido() {
    var pestana by rememberSaveable { mutableStateOf(Parte.POKEDEX) }
    val pila = remember { mutableStateListOf<Ruta>() }
    val nav = remember { Navegador(pila) }
    val filtroPokedex = remember { FiltroPokedex() }
    BackHandler(enabled = pila.isNotEmpty()) { nav.volver() }
    BackHandler(enabled = pila.isEmpty() && pestana != Parte.POKEDEX) { pestana = Parte.POKEDEX }

    val arriba = pila.lastOrNull()
    if (arriba != null) {
        val parte = when (arriba) {
            is Ruta.Articulo -> arriba.parte
            is Ruta.Buscar -> arriba.parte
        }
        TemaParte(parte) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                // Cada pantalla de la pila es nueva aunque sea del mismo tipo (un enlace dentro de otra página).
                key(pila.size, arriba) {
                    when (arriba) {
                        is Ruta.Articulo -> PantallaArticulo(arriba, nav)
                        is Ruta.Buscar -> PantallaBuscar(nav, arriba.parte)
                    }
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
            val m = Modifier.fillMaxSize().padding(bottom = relleno.calculateBottomPadding())
                .consumeWindowInsets(PaddingValues(bottom = relleno.calculateBottomPadding()))
            val irADescarga = { pestana = Parte.DESCARGA }
            when (pestana) {
                Parte.POKEDEX -> PantallaPokedex(filtroPokedex, nav, irADescarga, m)
                Parte.DATOS -> PantallaSecciones(Parte.DATOS, nav, irADescarga, m)
                Parte.JUEGOS -> PantallaSecciones(Parte.JUEGOS, nav, irADescarga, m)
                Parte.DESCARGA -> PantallaDescarga(m)
            }
        }
    }
}
