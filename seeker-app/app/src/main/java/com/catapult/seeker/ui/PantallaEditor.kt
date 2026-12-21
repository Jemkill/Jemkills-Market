package com.catapult.seeker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.catapult.seeker.buscar.PrecioWeb
import com.catapult.seeker.buscar.Texto
import com.catapult.seeker.datos.Almacen
import com.catapult.seeker.datos.Alojamiento
import com.catapult.seeker.datos.ClaseAlojamiento
import com.catapult.seeker.datos.Evento
import com.catapult.seeker.datos.Categoria
import com.catapult.seeker.datos.Deseo
import com.catapult.seeker.datos.Tipo
import com.catapult.seeker.datos.Vuelo
import com.catapult.seeker.trabajo.Programador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantallaEditor(id: String?, tipo: Tipo, enlaceInicial: String?, atras: () -> Unit, guardado: (String) -> Unit) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    val previo = remember(id) { id?.let { Almacen.buscar(it) } }
    val v0 = previo?.vuelo
    val h0 = previo?.alojamiento
    val e0 = previo?.evento

    var nombre by remember { mutableStateOf(previo?.nombre.orEmpty()) }
    var objetivo by remember { mutableStateOf(previo?.objetivo?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString().replace('.', ',') }.orEmpty()) }
    var enlaces by remember { mutableStateOf(previo?.enlaces?.joinToString("\n") ?: enlaceInicial?.takeIf { it.startsWith("http") }.orEmpty()) }
    var excluir by remember { mutableStateOf(previo?.excluir?.joinToString(", ").orEmpty()) }
    var buscarEnTiendas by remember { mutableStateOf(previo?.buscarEnTiendas ?: true) }
    var categoria by remember { mutableStateOf(previo?.categoria) } // null = automática

    var origen by remember { mutableStateOf(v0?.origen.orEmpty()) }
    var destino by remember { mutableStateOf(v0?.destino.orEmpty()) }
    // Ida/vuelta sirven también de entrada/salida del alojamiento y de fecha del evento.
    var ida by remember { mutableStateOf((v0?.ida ?: h0?.entrada ?: e0?.fecha)?.let { LocalDate.parse(it) }) }
    var vuelta by remember { mutableStateOf((v0?.vuelta ?: h0?.salida)?.let { LocalDate.parse(it) }) }
    var conVuelta by remember { mutableStateOf(v0?.vuelta != null || v0 == null) }
    var flex by remember { mutableStateOf((v0?.flexDias ?: 0).toFloat()) }
    var directos by remember { mutableStateOf(v0?.soloDirectos ?: false) }
    var pasajeros by remember { mutableStateOf(v0?.pasajeros ?: h0?.adultos ?: e0?.entradas ?: if (tipo == Tipo.ALOJAMIENTO) 2 else 1) }
    var sitio by remember { mutableStateOf(h0?.destino.orEmpty()) }
    var habitaciones by remember { mutableStateOf(h0?.habitaciones ?: 1) }
    var clase by remember { mutableStateOf(h0?.clase ?: ClaseAlojamiento.CUALQUIERA) }
    var estrellas by remember { mutableStateOf(h0?.estrellasMin ?: 0) }
    var que by remember { mutableStateOf(e0?.que.orEmpty()) }
    var lugar by remember { mutableStateOf(e0?.lugar.orEmpty()) }
    var conFecha by remember { mutableStateOf(e0 == null || e0.fecha != null) }

    var eligiendo by remember { mutableStateOf<String?>(null) } // "ida" / "vuelta"
    var error by remember { mutableStateOf<String?>(null) }
    var leyendo by remember { mutableStateOf(false) }

    // Enlace compartido desde otra app: se lee el nombre del producto de la página.
    LaunchedEffect(enlaceInicial) {
        val url = enlaceInicial?.takeIf { it.startsWith("http") } ?: run {
            if (enlaceInicial != null && nombre.isBlank()) nombre = enlaceInicial.take(120)
            return@LaunchedEffect
        }
        if (previo != null || nombre.isNotBlank()) return@LaunchedEffect
        leyendo = true
        val leido = withContext(Dispatchers.IO) { runCatching { PrecioWeb.leer(url) }.getOrNull() }
        if (nombre.isBlank()) nombre = leido?.titulo?.let(::acortarTitulo).orEmpty()
        leyendo = false
    }

    fun guardar() {
        val precioObjetivo = objetivo.takeIf { it.isNotBlank() }?.let { Texto.precio(it) }
        if (objetivo.isNotBlank() && precioObjetivo == null) { error = "El precio objetivo no es un número"; return }
        val nuevo: Deseo = if (tipo == Tipo.PRODUCTO) {
            val listaEnlaces = enlaces.split('\n', ' ').map { it.trim() }.filter { it.startsWith("http") }
            if (nombre.isBlank()) { error = "Pon el nombre del producto"; return }
            if (!buscarEnTiendas && listaEnlaces.isEmpty()) { error = "Sin búsqueda en tiendas hace falta al menos un enlace"; return }
            (previo ?: Deseo(id = Almacen.nuevoId(), tipo = Tipo.PRODUCTO, nombre = "")).copy(
                nombre = nombre.trim(),
                objetivo = precioObjetivo,
                enlaces = listaEnlaces,
                excluir = excluir.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() },
                buscarEnTiendas = buscarEnTiendas,
                categoria = categoria,
            )
        } else if (tipo == Tipo.ALOJAMIENTO) {
            if (sitio.isBlank()) { error = "Pon la ciudad, la zona o el nombre del alojamiento"; return }
            val fE = ida ?: run { error = "Elige la fecha de entrada"; return }
            val fS = vuelta ?: run { error = "Elige la fecha de salida"; return }
            if (fS <= fE) { error = "La salida tiene que ser después de la entrada"; return }
            val h = Alojamiento(sitio.trim(), fE.toString(), fS.toString(), pasajeros, habitaciones, clase, estrellas)
            val cambia = h0?.let { it != h } ?: false
            (previo ?: Deseo(id = Almacen.nuevoId(), tipo = Tipo.ALOJAMIENTO, nombre = "")).copy(
                nombre = nombre.trim().ifBlank { "${h.destino} · ${fecha(fE)}" },
                objetivo = precioObjetivo,
                alojamiento = h,
            ).let { d -> if (cambia) d.copy(ofertas = emptyList(), historial = emptyList(), ultimoAvisado = null) else d }
        } else if (tipo == Tipo.EVENTO) {
            if (que.isBlank()) { error = "Pon qué quieres ver (evento, museo, parque…)"; return }
            val f = if (conFecha) ida ?: run { error = "Elige el día o quita «Un día concreto»"; return } else null
            val e = Evento(que.trim(), lugar.trim(), f?.toString(), pasajeros)
            val cambia = e0?.let { it != e } ?: false
            (previo ?: Deseo(id = Almacen.nuevoId(), tipo = Tipo.EVENTO, nombre = "")).copy(
                nombre = nombre.trim().ifBlank { e.que + (f?.let { " · " + fecha(it) } ?: "") },
                objetivo = precioObjetivo,
                evento = e,
            ).let { d -> if (cambia) d.copy(ofertas = emptyList(), historial = emptyList(), ultimoAvisado = null) else d }
        } else {
            val o = origen.trim().uppercase()
            val de = destino.trim().uppercase()
            if (o.length != 3 || de.length != 3) { error = "Elige el origen y el destino de la lista"; return }
            val fIda = ida ?: run { error = "Elige la fecha de ida"; return }
            val fVuelta = if (conVuelta) vuelta ?: run { error = "Elige la fecha de vuelta"; return } else null
            if (fVuelta != null && fVuelta < fIda) { error = "La vuelta es antes que la ida"; return }
            val vuelo = Vuelo(o, de, fIda.toString(), fVuelta?.toString(), flex.toInt(), directos, pasajeros)
            val cambiaRuta = previo?.vuelo?.let { it != vuelo } ?: false
            (previo ?: Deseo(id = Almacen.nuevoId(), tipo = Tipo.VUELO, nombre = "")).copy(
                // El nombre automático («MAD → TOK») sigue a la ruta si se cambia; uno puesto a mano se respeta.
                nombre = nombre.trim().takeUnless { it.isBlank() || (v0 != null && it == "${v0.origen} → ${v0.destino}") } ?: "$o → $de",
                objetivo = precioObjetivo,
                vuelo = vuelo,
            ).let { d ->
                // Con otra ruta o fechas, el historial anterior ya no sirve para comparar.
                if (cambiaRuta) d.copy(ofertas = emptyList(), historial = emptyList(), ultimoAvisado = null) else d
            }
        }
        alcance.launch {
            nuevo.vuelo?.let { v ->
                for (c in listOf(v.origen, v.destino)) {
                    // Con conexión, se comprueba que el código existe (TOK no: Tokio es TYO).
                    val lista = runCatching { com.catapult.seeker.buscar.Lugares.buscar(c) }.getOrNull() ?: continue
                    if (lista.none { it.codigo == c }) {
                        error = "«$c» no es un aeropuerto ni una ciudad" + (lista.firstOrNull()?.let { " (¿${it.corto}?)" } ?: "") + ". Escribe el nombre y elígelo de la lista"
                        return@launch
                    }
                }
            }
            Almacen.guardar(nuevo)
            Programador.revisarUno(contexto, nuevo.id)
            guardado(nuevo.id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (previo != null) "Editar" else when (tipo) {
                            Tipo.VUELO -> "Nuevo vuelo"; Tipo.ALOJAMIENTO -> "Nuevo alojamiento"; Tipo.EVENTO -> "Nuevas entradas"; else -> "Nuevo producto"
                        },
                    )
                },
                navigationIcon = { IconButton(onClick = atras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
                actions = { TextButton(onClick = ::guardar) { Text("Guardar") } },
            )
        },
    ) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (tipo == Tipo.PRODUCTO) {
                OutlinedTextField(
                    nombre, { nombre = it }, Modifier.fillMaxWidth(),
                    label = { Text(if (leyendo) "Leyendo la página…" else "Qué buscas") },
                    placeholder = { Text("Nintendo Switch 2") },
                    supportingText = { Text("Cuanto más concreto, mejor (modelo, capacidad, color…)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            } else if (tipo == Tipo.ALOJAMIENTO) {
                OutlinedTextField(
                    sitio, { sitio = it }, Modifier.fillMaxWidth(), label = { Text("Dónde") },
                    placeholder = { Text("Tokio, Benidorm centro, Hotel Riu Plaza…") },
                    supportingText = { Text("Ciudad, zona o un alojamiento concreto") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { eligiendo = "ida" }, Modifier.weight(1f)) { Text("Entrada: " + (ida?.let(::fecha) ?: "elegir")) }
                    OutlinedButton(onClick = { eligiendo = "vuelta" }, Modifier.weight(1f)) { Text("Salida: " + (vuelta?.let(::fecha) ?: "elegir")) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClaseAlojamiento.entries.forEach { c -> FilterChip(selected = clase == c, onClick = { clase = c }, label = { Text(c.nombre) }) }
                }
                Contador("Adultos", pasajeros, 1..12) { pasajeros = it }
                Contador("Habitaciones", habitaciones, 1..6) { habitaciones = it }
                Column {
                    Text("Estrellas", style = MaterialTheme.typography.bodyLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 2, 3, 4, 5).forEach { n ->
                            FilterChip(selected = estrellas == n, onClick = { estrellas = n }, label = { Text(if (n == 0) "Da igual" else "$n★ o más") })
                        }
                    }
                }
                OutlinedTextField(
                    nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre (opcional)") },
                    placeholder = { Text("Viaje a Tokio") }, singleLine = true,
                )
                Text(
                    "Los precios los buscan las IAs de Ajustes (no hay webs de reservas gratis para apps): precio total de la estancia.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (tipo == Tipo.EVENTO) {
                OutlinedTextField(
                    que, { que = it }, Modifier.fillMaxWidth(), label = { Text("Qué") },
                    placeholder = { Text("Parque Warner, Museo del Prado, concierto de…") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedTextField(
                    lugar, { lugar = it }, Modifier.fillMaxWidth(), label = { Text("Ciudad (opcional)") },
                    placeholder = { Text("Madrid") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Interruptor("Un día concreto", conFecha) { conFecha = it }
                if (conFecha) OutlinedButton(onClick = { eligiendo = "ida" }, Modifier.fillMaxWidth()) { Text("Día: " + (ida?.let(::fecha) ?: "elegir")) }
                Contador("Entradas", pasajeros, 1..12) { pasajeros = it }
                OutlinedTextField(
                    nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre (opcional)") }, singleLine = true,
                )
                Text(
                    "Las IAs de Ajustes buscan en la web oficial y en vendedores autorizados (sin reventa). Precio total de las entradas.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                CampoLugar("Desde", "Santander", origen, { origen = it })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    IconButton(onClick = { val t = origen; origen = destino; destino = t }) { Icon(Icons.Filled.SwapVert, "Intercambiar") }
                }
                CampoLugar("Hasta", "Tokio", destino, { destino = it })
                Text(
                    "Escribe la ciudad o el aeropuerto y elígelo de la lista. La ciudad entera (Tokio, Londres…) busca en todos sus aeropuertos.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { eligiendo = "ida" }, Modifier.weight(1f)) { Text("Ida: " + (ida?.let(::fecha) ?: "elegir")) }
                    if (conVuelta) OutlinedButton(onClick = { eligiendo = "vuelta" }, Modifier.weight(1f)) { Text("Vuelta: " + (vuelta?.let(::fecha) ?: "elegir")) }
                }
                Interruptor("Ida y vuelta", conVuelta) { conVuelta = it }
                Column {
                    Text(
                        if (flex.toInt() == 0) "Fechas exactas" else "± ${flex.toInt()} día${if (flex.toInt() > 1) "s" else ""} de margen",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Slider(flex, { flex = it }, valueRange = 0f..7f, steps = 6)
                }
                Interruptor("Solo vuelos directos", directos) { directos = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pasajeros", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { if (pasajeros > 1) pasajeros-- }) { Text("−") }
                    Text("$pasajeros", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { if (pasajeros < 9) pasajeros++ }) { Text("+") }
                }
                OutlinedTextField(
                    nombre, { nombre = it }, Modifier.fillMaxWidth(), label = { Text("Nombre (opcional)") },
                    placeholder = { Text("Puente de diciembre en Londres") }, singleLine = true,
                )
            }

            OutlinedTextField(
                objetivo, { objetivo = it }, Modifier.fillMaxWidth(),
                label = { Text("Avisarme por debajo de (€, opcional)") },
                supportingText = { Text("Aunque no lo pongas, te avisa de mínimos históricos y bajadas") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )

            if (tipo == Tipo.PRODUCTO) {
                Column {
                    Text("Tipo de producto", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Decide en qué tiendas buscar y en qué grupo de tu lista aparece",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val auto = Categoria.detectar(nombre)
                        FilterChip(
                            selected = categoria == null, onClick = { categoria = null },
                            label = { Text("Automático: ${auto.emoji} ${auto.nombre}") },
                        )
                        Categoria.entries.forEach { c ->
                            FilterChip(selected = categoria == c, onClick = { categoria = c }, label = { Text("${c.emoji} ${c.nombre}") })
                        }
                    }
                }
                OutlinedTextField(
                    enlaces, { enlaces = it }, Modifier.fillMaxWidth(),
                    label = { Text("Enlaces a vigilar (opcional, uno por línea)") },
                    supportingText = { Text("Fichas concretas de tiendas; también puedes compartirlas con Seeker desde otra app") },
                    minLines = 2,
                )
                Interruptor("Buscar también en tiendas fiables", buscarEnTiendas) { buscarEnTiendas = it }
                OutlinedTextField(
                    excluir, { excluir = it }, Modifier.fillMaxWidth(),
                    label = { Text("Descartar si el título lleva (opcional)") },
                    placeholder = { Text("mando, pack, bundle") },
                    supportingText = { Text("Se suman a las de Ajustes (fundas, reacondicionados…)") },
                )
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = ::guardar, Modifier.fillMaxWidth()) { Text(if (previo != null) "Guardar" else "Guardar y buscar precio") }
        }
    }

    eligiendo?.let { cual ->
        val inicial = (if (cual == "ida") ida else vuelta ?: ida)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val hoy = remember { LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val estado = rememberDatePickerState(
            initialSelectedDateMillis = inicial,
            // Sin fechas pasadas.
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= hoy
                override fun isSelectableYear(year: Int) = year >= LocalDate.now().year
            },
        )
        DatePickerDialog(
            onDismissRequest = { eligiendo = null },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { ms ->
                        val f = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        if (cual == "ida") { ida = f; if (vuelta != null && vuelta!! < f) vuelta = null } else vuelta = f
                    }
                    eligiendo = null
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { eligiendo = null }) { Text("Cancelar") } },
        ) { DatePicker(estado) }
    }
}

@Composable
private fun Contador(texto: String, valor: Int, rango: IntRange, cambiar: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = { if (valor > rango.first) cambiar(valor - 1) }) { Text("−") }
        Text("$valor", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { if (valor < rango.last) cambiar(valor + 1) }) { Text("+") }
    }
}

@Composable
fun Interruptor(texto: String, valor: Boolean, cambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(valor, cambiar)
    }
}

private val FORMATO = DateTimeFormatter.ofPattern("EEE d MMM", Locale("es", "ES"))
private fun fecha(d: LocalDate): String = d.format(FORMATO)

/** Los títulos de las tiendas traen coletillas («: Amazon.es: Videojuegos», «| PcComponentes»). */
private fun acortarTitulo(t: String): String =
    t.split(" | ", " - Amazon", ": Amazon", " – ", " | ").first().trim().take(120)
