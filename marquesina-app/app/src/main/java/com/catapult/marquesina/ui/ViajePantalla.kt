package com.catapult.marquesina.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TripOrigin
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.Transbordo
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.DatosRed
import com.catapult.marquesina.datos.Geo
import com.catapult.marquesina.datos.Parada
import com.catapult.marquesina.datos.Planificador
import com.catapult.marquesina.datos.Preferencias
import com.catapult.marquesina.datos.Repositorio
import com.catapult.marquesina.datos.Tarjeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sitio de salida o de llegada: una parada concreta o cualquier punto del mapa. */
sealed interface Lugar {
    val lat: Double
    val lon: Double

    data class EnParada(val parada: Parada) : Lugar {
        override val lat get() = parada.lat
        override val lon get() = parada.lon
    }

    data class EnPunto(override val lat: Double, override val lon: Double) : Lugar
}

/** Paradas desde (o hasta) las que se puede hacer el viaje para un [Lugar]. */
private fun paradasDe(red: DatosRed, l: Lugar): List<Planificador.Origen> = when (l) {
    is Lugar.EnParada -> listOf(Planificador.Origen(l.parada, 0))
    is Lugar.EnPunto -> Planificador.origenesCerca(red, l.lat, l.lon)
}

/** «Calle Tal · 123» o «Punto en el mapa · cerca de Calle Tal». */
private fun textoLugar(red: DatosRed?, l: Lugar): String = when (l) {
    is Lugar.EnParada -> "${l.parada.nombre} · ${l.parada.numero}"
    is Lugar.EnPunto -> "Punto en el mapa" + (red?.let { paradaMasCercana(it, l.lat, l.lon) }?.let { " · cerca de ${it.nombre}" } ?: "")
}

private fun paradaMasCercana(red: DatosRed, lat: Double, lon: Double): Parada? =
    red.paradas.values.minByOrNull { Geo.metros(lat, lon, it.lat, it.lon) }

/** Origen y destino del planificador; se mantiene al cambiar de pestaña. */
class EstadoViaje {
    /** null = salir desde donde estoy. */
    var origen by mutableStateOf<Lugar?>(null)
    var destino by mutableStateOf<Lugar?>(null)
    var resultados by mutableStateOf<List<Planificador.Resultado>?>(null)
    var buscando by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var pedido by mutableIntStateOf(0)

    fun fijarDestino(p: Parada?) { if (p != null) fijarDestino(Lugar.EnParada(p)) }
    fun fijarOrigen(p: Parada?) { fijarOrigen(p?.let { Lugar.EnParada(it) }) }
    fun fijarDestino(l: Lugar) { destino = l; resultados = null; pedido++ }
    fun fijarOrigen(l: Lugar?) { origen = l; resultados = null; pedido++ }
    /** Cambia salida y destino; si salía de «mi ubicación», ese punto pasa a ser el destino. */
    fun intercambiar(miPosicion: Pair<Double, Double>?) {
        val d = destino ?: return
        destino = origen ?: miPosicion?.let { Lugar.EnPunto(it.first, it.second) } ?: return
        origen = d
        resultados = null
        pedido++
    }
}

@Composable
fun ViajePantalla(nav: Navegador, viaje: EstadoViaje, ajustes: Ajustes, oscuro: Boolean, modifier: Modifier) {
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val (pos, _, repetir) = rememberPosicion()
    val t = ahora()

    // Busca las rutas cuando cambian origen o destino, y repite los tiempos cada 30 segundos.
    LaunchedEffect(red, viaje.origen, viaje.destino, viaje.pedido, pos != null, ajustes.metrosTransbordo) {
        val datos = red ?: return@LaunchedEffect
        val destino = viaje.destino ?: return@LaunchedEffect
        val origenes = viaje.origen?.let { paradasDe(datos, it) }
            ?: pos?.let { Planificador.origenesCerca(datos, it.first, it.second) }
            ?: run { viaje.error = "Esperando a saber dónde estás… También puedes elegir una parada de salida."; return@LaunchedEffect }
        viaje.buscando = true
        viaje.error = null
        val destinos = paradasDe(datos, destino)
        val opciones = withContext(Dispatchers.Default) {
            Planificador.buscar(datos, origenes, destinos, ajustes.metrosTransbordo)
        }
        if (opciones.isEmpty()) {
            viaje.resultados = emptyList()
            viaje.buscando = false
            return@LaunchedEffect
        }
        while (true) {
            viaje.resultados = Planificador.conTiempos(opciones, ajustes.minutosTransbordo)
            viaje.buscando = false
            delay(30_000)
        }
    }

    Pantalla(
        "Viaje", modifier,
        acciones = { IconButton(onClick = { viaje.pedido++ }) { Icon(Icons.Rounded.Refresh, "Actualizar") } },
    ) { m ->
        LazyColumn(m, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SelectorViaje(viaje, red, nav, pos, repetir) }
            when {
                viaje.destino == null -> item {
                    Vacio(
                        Icons.Rounded.Flag, "¿A dónde vas?",
                        "Elige en el mapa una parada o cualquier punto al que quieras llegar. Te diré qué autobús coger, si hace falta " +
                            "transbordo y si te da tiempo a hacerlo gratis.",
                        boton = "Elegir destino en el mapa", alPulsar = { nav.abrir(Ruta.ElegirParada(true)) },
                    )
                }
                viaje.error != null && viaje.resultados == null -> item { AvisoError(viaje.error!!) }
                viaje.resultados == null || viaje.buscando && viaje.resultados.isNullOrEmpty() -> item {
                    Box(Modifier.fillMaxWidth().height(160.dp)) { Cargando() }
                }
                viaje.resultados!!.isEmpty() -> item {
                    Vacio(
                        Icons.Rounded.Warning, "Sin combinación",
                        "No hay ninguna línea, ni con un transbordo, que una esos sitios. Prueba con otro punto " +
                            "cercano o sube la distancia a pie para transbordar en Ajustes.",
                    )
                }
                else -> {
                    items(viaje.resultados!!, key = { it.opcion.clave }) { r ->
                        TarjetaResultado(r, t, ajustes, nav)
                    }
                    item {
                        Text(
                            "Los minutos de espera son en directo; el tiempo dentro del autobús es aproximado " +
                                "(según la distancia del recorrido).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorViaje(viaje: EstadoViaje, red: DatosRed?, nav: Navegador, pos: Pair<Double, Double>?, repetir: () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                FilaLugar(
                    Icons.Rounded.TripOrigin, "Desde",
                    viaje.origen?.let { textoLugar(red, it) } ?: if (pos != null) "Mi ubicación" else "Mi ubicación (buscando…)",
                    alPulsar = { nav.abrir(Ruta.ElegirParada(false)) },
                    accion = if (viaje.origen != null) ({ viaje.fijarOrigen(null as Lugar?); repetir() }) else null,
                )
                FilaLugar(
                    Icons.Rounded.Flag, "Hasta",
                    viaje.destino?.let { textoLugar(red, it) } ?: "Elige el destino en el mapa",
                    alPulsar = { nav.abrir(Ruta.ElegirParada(true)) },
                )
            }
            IconButton(onClick = { viaje.intercambiar(pos) }, enabled = viaje.destino != null) {
                Icon(Icons.Rounded.SwapVert, "Intercambiar")
            }
        }
    }
}

@Composable
private fun FilaLugar(icono: ImageVector, etiqueta: String, texto: String, alPulsar: () -> Unit, accion: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = alPulsar).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(etiqueta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(texto, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (accion != null) {
            IconButton(onClick = accion) { Icon(Icons.Rounded.MyLocation, "Salir desde mi ubicación") }
        }
    }
}

@Composable
private fun TarjetaResultado(r: Planificador.Resultado, ahora: Long, ajustes: Ajustes, nav: Navegador) {
    val o = r.opcion
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val tarjeta by Preferencias.tarjeta(context).collectAsStateWithLifecycle(initialValue = Tarjeta())
    var abierta by remember { mutableStateOf(false) }
    val permisoNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable { abierta = !abierta },
    ) {
        Column(Modifier.padding(16.dp)) {
            // Resumen: líneas y hora de llegada.
            Row(verticalAlignment = Alignment.CenterVertically) {
                InsigniaLinea(o.tramo1.linea, grande = true)
                o.tramo2?.let {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.padding(horizontal = 6.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    InsigniaLinea(it.linea, grande = true)
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        r.llegada?.let { "Llegas ${hora(it)}" } ?: "≈ ${(o.estimadoMs / 60_000) + 1} min de viaje",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        r.salida1?.let { "Sale en ${textoEspera(it, ahora).lowercase()}" } ?: "Sin estimación del 1.er bus",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!o.directa) {
                Spacer(Modifier.height(8.dp))
                when (r.transbordoGratis) {
                    true -> Etiqueta(Icons.Rounded.CheckCircle, "Transbordo gratis: cambias dentro de los ${ajustes.minutosTransbordo} min",
                        MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    false -> Etiqueta(Icons.Rounded.Warning, "No llegas al transbordo gratis (más de ${ajustes.minutosTransbordo} min)",
                        MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    null -> Etiqueta(Icons.Rounded.Timer, "Aún no hay hora del 2.º autobús; transbordo gratis si subes antes de ${ajustes.minutosTransbordo} min",
                        MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }

            AnimatedVisibility(abierta) {
                Column(Modifier.padding(top = 12.dp)) {
                    if (o.caminarInicio > 0) {
                        Paso(Icons.Rounded.DirectionsWalk, "Camina ${Geo.textoDistancia(o.caminarInicio.toDouble())}",
                            "Hasta ${o.tramo1.subida.nombre} (parada ${o.tramo1.subida.numero})")
                    }
                    Paso(
                        Icons.Rounded.DirectionsBus,
                        "Línea ${o.tramo1.linea} en ${o.tramo1.subida.nombre}",
                        (r.salida1?.let { "Pasa a las ${hora(it)} (${textoEspera(it, ahora).lowercase()})" } ?: "Sin estimación ahora") +
                            " · dirección ${capitalizar(o.tramo1.recorrido.destino)}",
                        alPulsar = { nav.abrir(Ruta.Parada(o.tramo1.subida.numero)) },
                    )
                    if (o.tramo2 != null) Paso(
                        Icons.Rounded.TripOrigin,
                        "Bájate en ${o.tramo1.bajada.nombre}",
                        "${o.tramo1.paradas} paradas · ≈ ${o.tramo1.viajeMs / 60_000 + 1} min",
                    )
                    o.tramo2?.let { t2 ->
                        if (o.caminarTransbordo > 0) {
                            Paso(Icons.Rounded.DirectionsWalk, "Camina ${Geo.textoDistancia(o.caminarTransbordo.toDouble())}",
                                "Hasta ${t2.subida.nombre} (parada ${t2.subida.numero})")
                        }
                        val espera = if (r.salida2 != null && r.llegadaTransbordo != null) (r.salida2 - r.llegadaTransbordo) / 60_000 else null
                        Paso(
                            Icons.Rounded.DirectionsBus,
                            "Transbordo a la línea ${t2.linea}",
                            (r.salida2?.let { "Pasa a las ${hora(it)}" + (espera?.let { e -> ", esperas unos $e min" } ?: "") }
                                ?: "Aún no hay estimación en ${t2.subida.nombre}") +
                                " · dirección ${capitalizar(t2.recorrido.destino)}",
                            alPulsar = { nav.abrir(Ruta.Parada(t2.subida.numero)) },
                        )
                        Paso(Icons.Rounded.Flag, "Bájate en ${t2.bajada.nombre}",
                            "${t2.paradas} paradas · ≈ ${t2.viajeMs / 60_000 + 1} min" + (r.llegada?.takeIf { o.caminarFinal == 0 }?.let { " · llegada ≈ ${hora(it)}" } ?: ""))
                    } ?: Paso(
                        if (o.caminarFinal > 0) Icons.Rounded.TripOrigin else Icons.Rounded.Flag,
                        if (o.caminarFinal > 0) "Bájate en ${o.tramo1.bajada.nombre}" else "Has llegado",
                        if (o.caminarFinal > 0) "${o.tramo1.paradas} paradas · ≈ ${o.tramo1.viajeMs / 60_000 + 1} min"
                        else r.llegada?.let { "Llegada ≈ ${hora(it)}" } ?: "",
                    )
                    if (o.caminarFinal > 0) {
                        Paso(Icons.Rounded.Flag, "Camina ${Geo.textoDistancia(o.caminarFinal.toDouble())} hasta tu destino",
                            r.llegada?.let { "Llegada ≈ ${hora(it)}" } ?: "")
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= 33) permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                            alcance.launch {
                                if (tarjeta.configurada) Preferencias.pagarBillete(context) else Preferencias.empezarTransbordo(context)
                                Transbordo.programar(context)
                            }
                        }) {
                            Text(if (tarjeta.configurada) "Pagar (${com.catapult.marquesina.datos.euros(tarjeta.precio)}) y contar ${ajustes.minutosTransbordo} min"
                            else "Empezar cuenta atrás")
                        }
                    }
                }
            }
            if (!abierta) {
                Text("Toca para ver los pasos", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun Etiqueta(icono: ImageVector, texto: String, fondo: androidx.compose.ui.graphics.Color, frente: androidx.compose.ui.graphics.Color) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(fondo).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, Modifier.size(16.dp), tint = frente)
        Spacer(Modifier.width(6.dp))
        Text(texto, style = MaterialTheme.typography.labelMedium, color = frente)
    }
}

@Composable
private fun Paso(icono: ImageVector, titulo: String, detalle: String, alPulsar: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .then(if (alPulsar != null) Modifier.clickable(onClick = alPulsar) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(icono, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(titulo, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (detalle.isNotBlank()) {
                Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Barra fija encima de las pestañas mientras dura el tiempo de transbordo gratis. */
@Composable
fun AvisoTransbordo() {
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val tarjeta by Preferencias.tarjeta(context).collectAsStateWithLifecycle(initialValue = Tarjeta())
    val ajustes by Preferencias.ajustes(context).collectAsStateWithLifecycle(initialValue = Ajustes())
    val t = ahora()
    val fin = tarjeta.transbordoDesde + ajustes.minutosTransbordo * 60_000L
    val queda = fin - t
    AnimatedVisibility(tarjeta.transbordoDesde > 0 && queda > 0) {
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    val s = (queda / 1000).coerceAtLeast(0)
                    Text("Transbordo gratis · ${s / 60}:${(s % 60).toString().padStart(2, '0')}",
                        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text("Hasta las ${hora(fin)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
                if (tarjeta.configurada) {
                    FilledTonalButton(onClick = { alcance.launch { Preferencias.usarTransbordo(context) } }) { Text("Subo") }
                }
                TextButton(onClick = {
                    alcance.launch { Preferencias.cancelarTransbordo(context); Transbordo.cancelar(context) }
                }) { Text("Terminar") }
            }
        }
    }
}

/** Mapa a pantalla completa para elegir la salida o el destino: una parada o cualquier punto. */
@Composable
fun ElegirParadaPantalla(paraDestino: Boolean, nav: Navegador, viaje: EstadoViaje, oscuro: Boolean) {
    val red by Repositorio.datos.collectAsStateWithLifecycle()
    val (pos, _, _) = rememberPosicion()
    var elegido by remember { mutableStateOf<Lugar?>(null) }
    var texto by remember { mutableStateOf("") }
    val datos = red
    val acento = MaterialTheme.colorScheme.primary
    val resaltado = MaterialTheme.colorScheme.tertiary
    val chincheta = MaterialTheme.colorScheme.error

    Pantalla(if (paraDestino) "Elige el destino" else "Elige la salida", nav = nav, grande = false,
        subtitulo = "Toca una parada o cualquier punto del mapa") { m ->
        if (datos == null) { Cargando(m); return@Pantalla }
        val filtradas = remember(datos, texto) {
            if (texto.isBlank()) datos.paradas.values.toList() else buscarParadas(datos.paradas.values, texto, 500)
        }
        val paradaElegida = (elegido as? Lugar.EnParada)?.parada
        val punto = elegido as? Lugar.EnPunto
        Box(m) {
            Mapa(
                Modifier.fillMaxSize(),
                marcadores = filtradas.map {
                    val sel = it.numero == paradaElegida?.numero
                    MarcadorMapa("${it.numero}", it.lat, it.lon, it.nombre, if (sel) resaltado else acento, if (sel) 22 else 13)
                } + listOfNotNull(punto?.let { MarcadorMapa("punto", it.lat, it.lon, "Punto elegido", chincheta, 22) }),
                oscuro = oscuro,
                centro = (if (paraDestino) viaje.destino else viaje.origen)?.let { it.lat to it.lon } ?: pos ?: CENTRO_SANTANDER,
                zoom = 16.0,
                encuadre = if (texto.isNotBlank() && filtradas.size in 1..60) filtradas.map { it.lat to it.lon } else emptyList(),
                claveEncuadre = if (texto.isNotBlank() && filtradas.size in 1..60) texto else (pos != null),
                miPosicion = pos,
                alPulsarMarcador = { id -> id.toIntOrNull()?.let { datos.paradas[it] }?.let { elegido = Lugar.EnParada(it) } },
                alPulsarMapa = { lat, lon -> elegido = Lugar.EnPunto(lat, lon) },
            )
            // Buscador sobre el mapa.
            Surface(
                Modifier.fillMaxWidth().padding(12.dp),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp,
            ) {
                androidx.compose.material3.TextField(
                    value = texto,
                    onValueChange = { texto = it },
                    placeholder = { Text("Filtrar paradas por nombre o número") },
                    singleLine = true,
                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                        focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            elegido?.let { l ->
                Surface(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 6.dp,
                ) {
                    Column(Modifier.padding(18.dp)) {
                        val distancia = pos?.let { " · a ${Geo.textoDistancia(Geo.metros(it.first, it.second, l.lat, l.lon))} de ti" } ?: ""
                        when (l) {
                            is Lugar.EnParada -> {
                                val p = l.parada
                                Text(p.nombre, style = MaterialTheme.typography.titleLarge)
                                Text("Parada ${p.numero}" + (p.sentido.takeIf { it.isNotBlank() }?.let { " · hacia $it" } ?: "") + distancia,
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val lineas = datos.lineasPorParada[p.numero].orEmpty()
                                if (lineas.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { lineas.take(8).forEach { InsigniaLinea(it) } }
                                }
                            }
                            is Lugar.EnPunto -> {
                                val cerca = paradaMasCercana(datos, l.lat, l.lon)
                                Text("Punto en el mapa", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    (cerca?.let { "Parada más cercana: ${it.nombre}, a ${Geo.textoDistancia(Geo.metros(l.lat, l.lon, it.lat, it.lon))}" }
                                        ?: "") + distancia,
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    if (paraDestino) "Se tienen en cuenta las paradas de alrededor y el último tramo a pie."
                                    else "Se tienen en cuenta las paradas de alrededor y lo que tienes que andar hasta ellas.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            if (paraDestino) viaje.fijarDestino(l) else viaje.fijarOrigen(l)
                            nav.volver()
                        }, modifier = Modifier.fillMaxWidth()) {
                            val que = if (l is Lugar.EnParada) "esta parada" else "este punto"
                            Text(if (paraDestino) "Ir hasta $que" else "Salir desde $que")
                        }
                    }
                }
            }
        }
    }
}
