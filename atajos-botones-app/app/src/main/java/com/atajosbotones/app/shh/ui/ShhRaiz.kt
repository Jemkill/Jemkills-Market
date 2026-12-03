package com.atajosbotones.app.shh.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.shh.repo

/** Destinos que llegan a la pantalla de Shh desde sus notificaciones (vía la MainActivity de la app). */
object ShhDestinos {
    const val INICIO = "shh"
    const val BANDEJA = "shh_bandeja"
}

enum class Pantalla(val titulo: String, val esPestana: Boolean) {
    PRINCIPAL("Inicio", true),
    BANDEJA("Bandeja", true),
    AJUSTES("Ajustes", true),
    CONFIGURACION("Configuración", false),
    HORARIOS("Horarios", false),
    CONTACTOS("Contactos", false),
}

/** Pantalla completa de Shh dentro de la app: inicio, bandeja y ajustes, con su propia navegación. */
@Composable
fun ShhRaiz(destino: MutableState<String?>) {
    val contexto = LocalContext.current
    val repo = remember { contexto.repo }
    val estado by repo.estado.collectAsStateWithLifecycle(initialValue = null)
    var pila by rememberSaveable { mutableStateOf(listOf(Pantalla.PRINCIPAL.name)) }
    var arranqueRevisado by rememberSaveable { mutableStateOf(false) }

    val e = estado ?: return

    // La primera vez se abre la configuración guiada.
    LaunchedEffect(e.configuracionHecha) {
        if (!arranqueRevisado) {
            arranqueRevisado = true
            if (!e.configuracionHecha) pila = listOf(Pantalla.CONFIGURACION.name)
        }
    }
    LaunchedEffect(destino.value) {
        if (destino.value == ShhDestinos.BANDEJA) {
            pila = listOf(Pantalla.BANDEJA.name)
            destino.value = null
        }
    }

    val actual = Pantalla.valueOf(pila.last())
    fun ir(p: Pantalla) {
        pila = pila + p.name
    }
    fun volver() {
        if (pila.size > 1) pila = pila.dropLast(1)
    }
    fun pestana(p: Pantalla) {
        pila = listOf(p.name)
    }
    BackHandler(enabled = pila.size > 1) { volver() }

    Scaffold(
        bottomBar = {
            if (actual.esPestana) {
                NavigationBar {
                    NavigationBarItem(
                        selected = actual == Pantalla.PRINCIPAL,
                        onClick = { pestana(Pantalla.PRINCIPAL) },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text("Inicio") },
                    )
                    NavigationBarItem(
                        selected = actual == Pantalla.BANDEJA,
                        onClick = { pestana(Pantalla.BANDEJA) },
                        icon = { Icon(Icons.Filled.Email, contentDescription = null) },
                        label = { Text("Bandeja") },
                    )
                    NavigationBarItem(
                        selected = actual == Pantalla.AJUSTES,
                        onClick = { pestana(Pantalla.AJUSTES) },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text("Ajustes") },
                    )
                }
            }
        },
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) {
            when (actual) {
                Pantalla.PRINCIPAL -> PantallaPrincipal(
                    estado = e,
                    alAnadirContactos = { ir(Pantalla.CONTACTOS) },
                    alRevisarPermisos = { ir(Pantalla.CONFIGURACION) },
                )
                Pantalla.BANDEJA -> PantallaBandeja()
                Pantalla.AJUSTES -> PantallaAjustes(
                    alConfiguracion = { ir(Pantalla.CONFIGURACION) },
                    alHorarios = { ir(Pantalla.HORARIOS) },
                )
                Pantalla.CONFIGURACION -> PantallaConfiguracion(
                    inicial = !e.configuracionHecha,
                    alVolver = if (pila.size > 1) ({ volver() }) else null,
                    alTerminar = { pestana(Pantalla.PRINCIPAL) },
                )
                Pantalla.HORARIOS -> PantallaHorarios(alVolver = { volver() })
                Pantalla.CONTACTOS -> PantallaContactos(perfilId = e.perfilId, alVolver = { volver() })
            }
        }
    }
}
