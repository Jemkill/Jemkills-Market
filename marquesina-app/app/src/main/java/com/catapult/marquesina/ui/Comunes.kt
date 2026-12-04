package com.catapult.marquesina.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import com.catapult.marquesina.datos.ApiSantander
import com.catapult.marquesina.datos.Estimacion
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Esqueleto de pantalla: barra superior grande que se encoge al desplazar y botón de volver si hay [nav]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pantalla(
    titulo: String,
    modifier: Modifier = Modifier,
    nav: Navegador? = null,
    subtitulo: String? = null,
    grande: Boolean = true,
    acciones: @Composable RowScope.() -> Unit = {},
    boton: @Composable () -> Unit = {},
    contenido: @Composable (Modifier) -> Unit,
) {
    val comportamiento = if (grande) TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    else TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(comportamiento.nestedScrollConnection),
        floatingActionButton = boton,
        topBar = {
            val tituloC: @Composable () -> Unit = {
                androidx.compose.foundation.layout.Column {
                    Text(titulo, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitulo != null) {
                        Text(subtitulo, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            val volver: @Composable () -> Unit = {
                if (nav != null) IconButton(onClick = { nav.volver() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") }
            }
            if (grande) LargeTopAppBar(title = tituloC, navigationIcon = volver, actions = acciones, scrollBehavior = comportamiento)
            else TopAppBar(title = tituloC, navigationIcon = volver, actions = acciones, scrollBehavior = comportamiento)
        },
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) { contenido(Modifier.fillMaxSize()) }
    }
}

/** Estado de los tiempos en directo de unas paradas. */
class Tiempos {
    var datos by mutableStateOf<Map<Int, List<Estimacion>>>(emptyMap())
    var error by mutableStateOf<String?>(null)
    var cargando by mutableStateOf(false)
    var pedido by mutableIntStateOf(0)
    var actualizado by mutableStateOf(0L)
    fun refrescar() { pedido++ }
}

/**
 * Pide los tiempos de [paradas] y los repite cada [segundos] mientras la pantalla está a la vista.
 * Si una petición falla se mantienen los datos anteriores.
 */
@Composable
fun rememberTiempos(paradas: List<Int>, segundos: Int): Tiempos {
    val t = remember { Tiempos() }
    LaunchedEffect(paradas, segundos, t.pedido) {
        while (true) {
            if (paradas.isEmpty()) { t.datos = emptyMap(); break }
            t.cargando = true
            try {
                val nuevos = coroutineScope {
                    paradas.map { n -> async { n to ApiSantander.estimacionesDe(n) } }.awaitAll().toMap()
                }
                t.datos = nuevos
                t.error = null
                t.actualizado = System.currentTimeMillis()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                t.error = "No se han podido actualizar los tiempos. ${e.message.orEmpty()}"
            } finally {
                t.cargando = false
            }
            delay(segundos.coerceAtLeast(10) * 1000L)
        }
    }
    return t
}

/** «GENERAL DAVILA 89» → «General Davila 89». */
fun capitalizar(s: String): String =
    s.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
        .replace(Regex("(?<=\\s)(De|Del|La|Las|Los|El|Y)\\b")) { it.value.lowercase() }
