package com.catapult.marquesina.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.DatosRed
import com.catapult.marquesina.datos.Geo
import com.catapult.marquesina.datos.Parada
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Repositorio
import com.catapult.marquesina.datos.Ubicacion

/** Posición del usuario con permiso pedido al entrar. Devuelve (posición, ¿hay permiso?, pedir de nuevo). */
@Composable
fun rememberPosicion(): Triple<Pair<Double, Double>?, Boolean, () -> Unit> {
    val context = LocalContext.current
    var permiso by remember { mutableStateOf(Ubicacion.tienePermiso(context)) }
    var posicion by remember { mutableStateOf(Ubicacion.ultimaConocida(context)?.let { it.latitude to it.longitude }) }
    var intento by remember { mutableIntStateOf(0) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        permiso = r.values.any { it }
        intento++
    }
    LaunchedEffect(Unit) {
        if (!permiso) pedir.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    LaunchedEffect(permiso, intento) {
        if (permiso) Ubicacion.actual(context)?.let { posicion = it.latitude to it.longitude }
    }
    return Triple(posicion, permiso) {
        if (permiso) intento++
        else pedir.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

fun paradasCerca(red: DatosRed, pos: Pair<Double, Double>, cuantas: Int): List<Pair<Parada, Double>> =
    red.paradas.values.map { it to Geo.metros(pos.first, pos.second, it.lat, it.lon) }.sortedBy { it.second }.take(cuantas)

@Composable
fun CercaPantalla(nav: Navegador, oscuro: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val ajustes by Preferencias.ajustes(context).collectAsStateWithLifecycle(initialValue = Ajustes())
    val (pos, permiso, repetir) = rememberPosicion()
    var verMapa by rememberSaveable { mutableStateOf(false) }

    Pantalla(
        "Cerca de ti", modifier, grande = !verMapa,
        acciones = {
            IconButton(onClick = repetir) { Icon(Icons.Rounded.MyLocation, "Buscar mi posición") }
            IconButton(onClick = { verMapa = !verMapa }) {
                Icon(if (verMapa) Icons.Rounded.ViewList else Icons.Rounded.Map, if (verMapa) "Ver lista" else "Ver mapa")
            }
        },
    ) { m ->
        val datos = red
        when {
            datos == null -> Cargando(m)
            verMapa -> Mapa(
                m,
                marcadores = datos.paradas.values.map {
                    MarcadorMapa("${it.numero}", it.lat, it.lon, it.nombre, MaterialTheme.colorScheme.primary, 12)
                },
                oscuro = oscuro,
                centro = pos ?: CENTRO_SANTANDER,
                zoom = 16.0,
                claveEncuadre = pos != null,
                miPosicion = pos,
                alPulsarMarcador = { nav.abrir(Ruta.Parada(it.toInt())) },
            )
            !permiso && pos == null -> Vacio(
                Icons.Rounded.LocationOff, "Sin permiso de ubicación",
                "Para ver las paradas más cercanas hace falta saber dónde estás. También puedes usar el mapa o el buscador.",
                m, boton = "Dar permiso", alPulsar = repetir,
            )
            pos == null -> Cargando(m)
            else -> ListaCerca(datos, pos, nav, ajustes, m)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListaCerca(red: DatosRed, pos: Pair<Double, Double>, nav: Navegador, ajustes: Ajustes, m: Modifier) {
    val cercanas = remember(red, pos) { paradasCerca(red, pos, 30) }
    // Tiempos en directo solo de las tres más cercanas, para no hacer treinta peticiones.
    val tiempos = rememberTiempos(cercanas.take(3).map { it.first.numero }, ajustes.refrescoApp)
    val t = ahora()
    LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(cercanas.take(3), key = { "t${it.first.numero}" }) { (p, d) ->
            TarjetaTiempos(
                titulo = p.nombre,
                subtitulo = "${Geo.textoDistancia(d)} · Parada ${p.numero}" + (p.sentido.takeIf { it.isNotBlank() }?.let { " · hacia $it" } ?: ""),
                estimaciones = tiempos.datos[p.numero],
                ahora = t,
                ajustes = ajustes,
                alPulsar = { nav.abrir(Ruta.Parada(p.numero)) },
                acciones = { BotonFavorito(p.numero) },
            )
        }
        if (cercanas.size > 3) item {
            Text("Más paradas", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        }
        items(cercanas.drop(3), key = { "l${it.first.numero}" }) { (p, d) ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { nav.abrir(Ruta.Parada(p.numero)) },
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.nombre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Geo.textoDistancia(d), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    Text("Parada ${p.numero}" + (p.sentido.takeIf { it.isNotBlank() }?.let { " · hacia $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val lineas = red.lineasPorParada[p.numero].orEmpty()
                    if (lineas.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            lineas.forEach { InsigniaLinea(it) }
                        }
                    }
                }
            }
        }
    }
}
