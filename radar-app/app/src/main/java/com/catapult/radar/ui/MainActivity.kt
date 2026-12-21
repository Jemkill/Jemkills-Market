package com.catapult.radar.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.catapult.radar.datos.EstiloMapa
import kotlinx.coroutines.delay
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MapLibre.getInstance(this)
        enableEdgeToEdge()
        setContent { TemaRadar { Raiz() } }
    }
}

private enum class Hoja { NINGUNA, BUSCAR, AJUSTES }

@Composable
private fun Raiz(modelo: RadarModelo = viewModel()) {
    val contexto = LocalContext.current
    val estado by modelo.estado.collectAsStateWithLifecycle()
    var hoja by rememberSaveable { mutableStateOf(Hoja.NINGUNA) }
    var control by remember { mutableStateOf<ControladorMapa?>(null) }

    // La actualización solo corre con la app a la vista.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> modelo.reanudar()
                Lifecycle.Event.ON_STOP -> modelo.pausar()
                else -> {}
            }
        }
        ciclo.addObserver(o)
        onDispose { ciclo.removeObserver(o) }
    }

    // Mi ubicación: se pide el permiso la primera vez que se pulsa el botón.
    fun irAMiPosicion() {
        val loc = ultimaPosicion(contexto) { l -> control?.pintarMiPosicion(LatLng(l.latitude, l.longitude)); control?.irA(l.latitude, l.longitude, 9.0) }
        if (loc == null) Toast.makeText(contexto, "Buscando tu ubicación…", Toast.LENGTH_SHORT).show()
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) irAMiPosicion()
        else Toast.makeText(contexto, "Sin permiso de ubicación", Toast.LENGTH_SHORT).show()
    }

    BackHandler(enabled = hoja != Hoja.NINGUNA || estado.seleccion != null) {
        if (hoja != Hoja.NINGUNA) hoja = Hoja.NINGUNA else modelo.seleccionar(null)
    }

    Box(Modifier.fillMaxSize().background(Paleta.noche)) {
        MapaRadar(modelo, alListo = { control = it })

        // ---------- Barra de arriba ----------
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).height(54.dp).cristal(RoundedCornerShape(27.dp))
                        .clip(RoundedCornerShape(27.dp)).clickable { hoja = Hoja.BUSCAR }
                        .padding(start = 18.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Paleta.textoSuave)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Buscar vuelo, matrícula…", color = Paleta.textoSuave,
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                    )
                    Contador(estado.aviones.size, estado.error == null && !estado.cargando)
                }
                Spacer(Modifier.width(10.dp))
                BotonRedondo(Icons.Rounded.Tune, "Ajustes") { hoja = Hoja.AJUSTES }
            }
            AnimatedVisibility(
                estado.error != null, enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    estado.error ?: "", color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 10.dp)
                        .background(Paleta.peligro.copy(alpha = 0.9f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // ---------- Botones de la derecha y leyenda ----------
        AnimatedVisibility(
            estado.seleccion == null,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 14.dp, bottom = 22.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.End) {
                BotonRedondo(Icons.Rounded.Layers, "Estilo del mapa") {
                    val sig = EstiloMapa.entries[(estado.prefs.estilo.ordinal + 1) % EstiloMapa.entries.size]
                    modelo.cambiarPrefs(estado.prefs.copy(estilo = sig))
                    Toast.makeText(contexto, "Mapa ${sig.titulo.lowercase()}", Toast.LENGTH_SHORT).show()
                }
                BotonRedondo(Icons.Rounded.MyLocation, "Mi ubicación") {
                    val tiene = ContextCompat.checkSelfPermission(contexto, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                        PackageManager.PERMISSION_GRANTED
                    if (tiene) irAMiPosicion() else permiso.launch(arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                    ))
                }
            }
        }
        AnimatedVisibility(
            estado.seleccion == null,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 14.dp, bottom = 40.dp),
        ) { Leyenda(estado.prefs.unidades) }

        // ---------- Ficha del avión elegido ----------
        val avionElegido = estado.seleccion?.let { s -> estado.aviones.firstOrNull { it.hex == s.hex } }
        AnimatedVisibility(
            visible = estado.seleccion != null && avionElegido != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val sel = estado.seleccion
            if (sel != null && avionElegido != null) {
                PanelAvion(
                    avion = avionElegido,
                    seleccion = sel,
                    prefs = estado.prefs,
                    siguiendo = estado.siguiendo,
                    favorito = estado.favoritos.any { it.hex == sel.hex },
                    alSeguir = { si ->
                        modelo.seguir(si)
                        if (si) control?.irA(avionElegido.lat, avionElegido.lon, 9.5, 700)
                    },
                    alFavorito = { modelo.alternarFavorito(avionElegido) },
                    alCerrar = { modelo.seleccionar(null) },
                    alVerRuta = { r ->
                        control?.irA((r.origen.lat + r.destino.lat) / 2, (r.origen.lon + r.destino.lon) / 2, null)
                    },
                )
            }
        }

        // ---------- Hojas a pantalla completa ----------
        AnimatedVisibility(hoja == Hoja.BUSCAR, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            PantallaBuscar(
                modelo = modelo,
                alCerrar = { hoja = Hoja.NINGUNA },
                alElegir = { a ->
                    hoja = Hoja.NINGUNA
                    modelo.seleccionarDeFuera(a)
                    control?.irA(a.lat, a.lon, 8.5)
                },
            )
        }
        AnimatedVisibility(hoja == Hoja.AJUSTES, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
            PantallaAjustes(estado.prefs, alCambiar = modelo::cambiarPrefs, alCerrar = { hoja = Hoja.NINGUNA })
        }
    }
}

/** El mapa, con los aviones moviéndose suavemente entre actualizaciones. */
@Composable
private fun MapaRadar(modelo: RadarModelo, alListo: (ControladorMapa) -> Unit) {
    val contexto = LocalContext.current
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val estadoActual by modelo.estado.collectAsStateWithLifecycle()

    val control = remember {
        val vista = MapView(contexto).apply { onCreate(null) }
        ControladorMapa(contexto, vista).also { c ->
            val (lat, lon, zoom) = modelo.ajustes.camara()
            c.alPulsarAvion = { hex -> modelo.seleccionar(hex) }
            c.alMoverse = { la, lo, r, z -> modelo.zonaVisible(la, lo, r, z) }
            c.alMoverConDedo = { if (modelo.estado.value.siguiendo) modelo.seguir(false) }
            c.iniciar(lat, lon, zoom, modelo.estado.value.prefs)
        }
    }
    LaunchedEffect(control) { alListo(control) }

    DisposableEffect(ciclo) {
        val o = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> control.vista.onStart()
                Lifecycle.Event.ON_RESUME -> control.vista.onResume()
                Lifecycle.Event.ON_PAUSE -> control.vista.onPause()
                Lifecycle.Event.ON_STOP -> control.vista.onStop()
                else -> {}
            }
        }
        ciclo.addObserver(o)
        onDispose {
            ciclo.removeObserver(o)
            control.parar()
            control.vista.onDestroy()
        }
    }

    // Ruta prevista del elegido.
    val ruta = estadoActual.seleccion?.ruta
    LaunchedEffect(ruta, estadoActual.seleccion?.hex) { control.pintarRuta(ruta) }

    // Repintado 2 veces por segundo con la posición estimada.
    LaunchedEffect(control) {
        while (true) {
            val e = modelo.estado.value
            val ahora = System.currentTimeMillis()
            val sel = e.seleccion?.hex
            val lista = e.aviones
                .filter { !(e.prefs.ocultarTierra && it.enTierra) || it.hex == sel }
                .map { it to RadarModelo.predecir(it, e.recibido, ahora) }
            control.pintarAviones(lista, sel, e.prefs)
            val posSel = lista.firstOrNull { it.first.hex == sel }?.second
            control.pintarEstela(if (sel != null && e.prefs.estela) modelo.estela(sel) else emptyList(), posSel)
            if (e.siguiendo && posSel != null) control.centrarSinAnimar(posSel.first, posSel.second)
            delay(500)
        }
    }

    AndroidView(factory = { control.vista }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun Contador(n: Int, enDirecto: Boolean) {
    val pulso = rememberInfiniteTransition(label = "pulso")
    val a by pulso.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Row(
        Modifier.background(Paleta.cristalClaro, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(7.dp).alpha(if (enDirecto) a else 1f)
                .background(if (enDirecto) Color(0xFF4ADE80) else Paleta.textoSuave, CircleShape)
        )
        Spacer(Modifier.width(6.dp))
        Text("$n", style = MaterialTheme.typography.labelLarge, color = Paleta.texto)
    }
}

@Composable
fun BotonRedondo(icono: ImageVector, descripcion: String, activo: Boolean = false, alPulsar: () -> Unit) {
    Box(
        Modifier.size(54.dp)
            .cristal(CircleShape, if (activo) Paleta.acento else Paleta.cristal)
            .clip(CircleShape).clickable(onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icono, descripcion, tint = if (activo) Color(0xFF042F36) else Paleta.texto)
    }
}

@Composable
private fun Leyenda(unidades: com.catapult.radar.datos.Unidades) {
    val aviacion = unidades == com.catapult.radar.datos.Unidades.AVIACION
    Column(Modifier.cristal(RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Box(
            Modifier.width(132.dp).height(5.dp).clip(RoundedCornerShape(50)).background(
                Brush.horizontalGradient(listOf(
                    Color(0xFFFB923C), Color(0xFFFACC15), Color(0xFFA3E635), Color(0xFF2DD4BF),
                    Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFE879F9),
                ))
            )
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.width(132.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", if (aviacion) "20k ft" else "6 km", if (aviacion) "40k ft" else "12 km").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = Paleta.textoSuave)
            }
        }
    }
}

/** Devuelve la última posición conocida y, si no hay, pide una nueva (Android 11+) y llama a [alLlegar]. */
@SuppressLint("MissingPermission")
private fun ultimaPosicion(contexto: Context, alLlegar: (Location) -> Unit): Location? {
    val lm = contexto.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val proveedores = lm.getProviders(true)
    val mejor = proveedores.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    if (mejor != null) { alLlegar(mejor); return mejor }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val p = when {
            LocationManager.NETWORK_PROVIDER in proveedores -> LocationManager.NETWORK_PROVIDER
            LocationManager.GPS_PROVIDER in proveedores -> LocationManager.GPS_PROVIDER
            else -> return null
        }
        lm.getCurrentLocation(p, null, contexto.mainExecutor) { it?.let(alLlegar) }
    }
    return null
}
