package com.catapult.dexteca.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.dexteca.datos.Almacen
import com.catapult.dexteca.datos.Seccion
import com.catapult.dexteca.descarga.Limpieza

/** Las pestañas Datos y Juegos: varias secciones con píldoras para cambiar entre ellas y un buscador. */
@Composable
fun PantallaSecciones(parte: Parte, nav: Navegador, irADescarga: () -> Unit, modifier: Modifier = Modifier) {
    val secciones = Seccion.descargables.filter { parteDe(it) == parte }
    var elegidaNombre by rememberSaveable(parte) { mutableStateOf(secciones.first().name) }
    val elegida = Seccion.valueOf(elegidaNombre)
    var texto by rememberSaveable(parte, elegidaNombre) { mutableStateOf("") }
    val tipos = remember(elegida) { mutableStateListOf<String>() }
    val todas = paginasDe(elegida)
    val lista = remember(todas, texto, tipos.toList()) {
        val k = Almacen.clave(texto)
        todas.orEmpty()
            // De las guías solo se listan las principales: los capítulos salen dentro de cada una.
            .filter { elegida != Seccion.GUIAS || !it.titulo.contains('/') }
            .filter { k.isBlank() || Almacen.clave(it.titulo).contains(k) }
            .filter { tipos.isEmpty() || it.tipos.any { t -> t in tipos } }
    }

    Pantalla(
        parte.titulo, modifier, icono = parte.icono,
        subtitulo = elegida.descripcion,
        acciones = { IconButton(onClick = { nav.abrir(Ruta.Buscar(parte)) }) { Icon(Icons.Rounded.Search, "Buscar en todo") } },
    ) { relleno ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = relleno.calculateTopPadding(), bottom = 16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilaPildoras {
                        secciones.forEach { s -> Pildora(s.titulo, s == elegida) { elegidaNombre = s.name } }
                    }
                    CampoBusqueda(texto, { texto = it }, "Buscar en ${elegida.titulo.lowercase()}", Modifier.padding(horizontal = 16.dp))
                    if (elegida == Seccion.MOVIMIENTOS) {
                        FilaPildoras {
                            Limpieza.TIPOS.forEach { t -> PildoraTipo(t, t in tipos) { if (t in tipos) tipos.remove(t) else tipos.add(t) } }
                        }
                    }
                    Text(
                        if (todas == null) "" else "${lista.size} páginas",
                        Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (todas != null && todas.isEmpty()) {
                item {
                    Vacio(
                        Icons.Rounded.CloudDownload, "Sin descargar",
                        "Esta sección todavía no está en el móvil. Elígela en Descarga.",
                        boton = "Ir a Descarga", alPulsar = irADescarga,
                    )
                }
            }
            items(lista, key = { it.id }) { p ->
                FilaPagina(
                    p,
                    alPulsar = { nav.abrir(Ruta.Articulo(p.id, p.titulo, parte)) },
                    titulo = if (elegida == Seccion.GUIAS) p.titulo.removePrefix("Guía de ") else p.titulo,
                ) {
                    p.clase?.let { Insignia(it, fondo = MaterialTheme.colorScheme.secondaryContainer, color = MaterialTheme.colorScheme.onSecondaryContainer) }
                }
            }
        }
    }
}
