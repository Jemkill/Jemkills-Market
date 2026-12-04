package com.catapult.marquesina.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Repositorio
import com.catapult.marquesina.widget.WidgetFavoritos

/** Pantallas que se abren encima de las pestañas. */
sealed interface Ruta {
    data class Parada(val numero: Int) : Ruta
    data class Linea(val etiqueta: String) : Ruta
    data class EditarFavorito(val numero: Int) : Ruta
    data object Buscar : Ruta
    data object Ajustes : Ruta
    /** Elegir en el mapa la parada de origen o de destino del planificador. */
    data class ElegirParada(val paraDestino: Boolean) : Ruta
}

enum class Pestana(val titulo: String, val icono: ImageVector) {
    FAVORITOS("Favoritos", Icons.Rounded.Star),
    CERCA("Cerca", Icons.Rounded.NearMe),
    VIAJE("Viaje", Icons.Rounded.Directions),
    LINEAS("Líneas", Icons.Rounded.Route),
    TARJETA("Tarjeta", Icons.Rounded.CreditCard),
}

/** Lo que hace falta para moverse: abrir pantallas y volver. */
class Navegador(private val pila: MutableList<Ruta>) {
    fun abrir(r: Ruta) { pila.add(r) }
    fun volver() { if (pila.isNotEmpty()) pila.removeAt(pila.lastIndex) }
}

class MainActivity : ComponentActivity() {

    private val paradaPedida = mutableStateOf<Int?>(null)
    private val pestanaPedida = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        leerIntent(intent)
        setContent {
            val context = LocalContext.current
            val ajustes by Preferencias.ajustes(context).collectAsStateWithLifecycle(initialValue = Ajustes())
            TemaMarquesina(ajustes) {
                App(ajustes, paradaPedida, pestanaPedida)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        leerIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        // Al salir, el widget se pone al día con lo que se haya cambiado dentro.
        WidgetFavoritos.actualizarAhora(this)
    }

    private fun leerIntent(i: Intent?) {
        i?.getIntExtra(EXTRA_PARADA, -1)?.takeIf { it > 0 }?.let { paradaPedida.value = it }
        i?.getStringExtra(EXTRA_PESTANA)?.let { pestanaPedida.value = it }
    }

    companion object {
        const val EXTRA_PARADA = "parada"
        const val EXTRA_PESTANA = "pestana"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun App(
    ajustes: Ajustes,
    paradaPedida: androidx.compose.runtime.MutableState<Int?>,
    pestanaPedida: androidx.compose.runtime.MutableState<String?>,
) {
    val context = LocalContext.current
    var pestana by rememberSaveable { mutableStateOf(Pestana.FAVORITOS) }
    val pila = remember { mutableStateListOf<Ruta>() }
    val nav = remember { Navegador(pila) }
    val viaje = remember { EstadoViaje() }

    LaunchedEffect(Unit) { Repositorio.cargar(context) }

    // Peticiones que llegan desde el widget o una notificación.
    LaunchedEffect(paradaPedida.value) {
        paradaPedida.value?.let {
            pila.clear()
            pila.add(Ruta.Parada(it))
            paradaPedida.value = null
        }
    }
    LaunchedEffect(pestanaPedida.value) {
        pestanaPedida.value?.let { nombre ->
            runCatching { Pestana.valueOf(nombre) }.getOrNull()?.let { pila.clear(); pestana = it }
            pestanaPedida.value = null
        }
    }

    BackHandler(enabled = pila.isNotEmpty()) { nav.volver() }
    BackHandler(enabled = pila.isEmpty() && pestana != Pestana.FAVORITOS) { pestana = Pestana.FAVORITOS }

    val oscuro = esOscuro(ajustes)
    val arriba = pila.lastOrNull()
    AnimatedContent(
        targetState = arriba,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "pantallas",
        contentKey = { it?.toString() ?: "pestanas" },
    ) { ruta ->
        when (ruta) {
            null -> Scaffold(
                bottomBar = {
                    Column {
                        AvisoTransbordo()
                        NavigationBar {
                            Pestana.entries.forEach { p ->
                                NavigationBarItem(
                                    selected = pestana == p,
                                    onClick = { pestana = p },
                                    icon = { Icon(p.icono, null) },
                                    label = { Text(p.titulo) },
                                )
                            }
                        }
                    }
                },
            ) { relleno ->
                val m = Modifier.fillMaxSize().padding(bottom = relleno.calculateBottomPadding())
                    // Solo se descuenta lo de abajo (barra de pestañas): la barra de estado la gestiona cada pantalla.
                    .consumeWindowInsets(PaddingValues(bottom = relleno.calculateBottomPadding()))
                when (pestana) {
                    Pestana.FAVORITOS -> FavoritosPantalla(nav, ajustes, m)
                    Pestana.CERCA -> CercaPantalla(nav, oscuro, m)
                    Pestana.VIAJE -> ViajePantalla(nav, viaje, ajustes, oscuro, m)
                    Pestana.LINEAS -> LineasPantalla(nav, m)
                    Pestana.TARJETA -> TarjetaPantalla(nav, ajustes, m)
                }
            }
            is Ruta.Parada -> ParadaPantalla(ruta.numero, nav, ajustes, oscuro, viaje) { pestana = Pestana.VIAJE; pila.clear() }
            is Ruta.Linea -> LineaPantalla(ruta.etiqueta, nav, oscuro)
            is Ruta.EditarFavorito -> EditarFavoritoPantalla(ruta.numero, nav)
            Ruta.Buscar -> BuscarPantalla(nav)
            Ruta.Ajustes -> AjustesPantalla(nav, ajustes)
            is Ruta.ElegirParada -> ElegirParadaPantalla(ruta.paraDestino, nav, viaje, oscuro)
        }
    }
}
