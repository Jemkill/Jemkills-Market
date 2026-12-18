package com.atajosbotones.app.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Contraria
import com.atajosbotones.app.datos.DisparadorRutina
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.Plantillas
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.datos.PENDIENTE
import com.atajosbotones.app.datos.queFalta
import com.atajosbotones.app.logica.Condiciones
import com.atajosbotones.app.logica.MotorRutinas
import com.atajosbotones.app.logica.Permisos
import com.atajosbotones.app.logica.Programador
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.launch
import java.util.Locale

// =============================================================================================
// Lista de rutinas
// =============================================================================================

@Composable
fun PantallaRutinas(alEditar: (id: Long, plantilla: Int) -> Unit) {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    val rutinas by app.repo.rutinas.collectAsStateWithLifecycle(initialValue = null)
    var compartiendo by remember { mutableStateOf(false) }
    if (compartiendo) DialogoCompartir(alCerrar = { compartiendo = false })

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextoSecundario(
                            "Se ejecutan solas cuando pasa algo: llegas a un sitio, conectas el coche, es una hora " +
                                "concreta, enchufas el cargador…",
                            modifier = Modifier.weight(1f),
                        )
                        BotonCompartir { compartiendo = true }
                    }
                }
            }

            val lista = rutinas
            if (lista != null && lista.isEmpty()) {
                item {
                    Tarjeta("Aún no tienes rutinas") {
                        Text("Crea una desde cero con «Nueva rutina» o empieza con una de las ideas de abajo.")
                    }
                }
            }
            items(lista.orEmpty(), key = { it.id }) { r ->
                TarjetaRutina(
                    rutina = r,
                    alTocar = { alEditar(r.id, -1) },
                    alActivar = { activa ->
                        alcance.launch {
                            app.repo.activarRutina(r.id, activa)
                            MotorRutinas.sincronizar(app)
                        }
                    },
                )
            }

            item { TituloSeccion("Ideas para empezar") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(Plantillas.rutinas) { i, p ->
                        Card(
                            onClick = { alEditar(0L, i) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                            modifier = Modifier.width(200.dp),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(p.nombre, fontWeight = FontWeight.SemiBold)
                                TextoSecundario(p.disparador?.descripcion.orEmpty())
                                TextoSecundario(p.pasos.joinToString(" → ") { it.descripcion })
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { alEditar(0L, -1) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Nueva rutina") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
private fun TarjetaRutina(rutina: Rutina, alTocar: () -> Unit, alActivar: (Boolean) -> Unit) {
    Card(onClick = alTocar, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(rutina.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    rutina.disparador?.descripcion ?: "Sin disparador",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                (rutina.disparador?.queFalta ?: rutina.pasos.queFalta())?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(2.dp))
                TextoSecundario(
                    (if (rutina.preguntar) "Pregunta antes · " else "") +
                        if (rutina.pasos.isEmpty()) "Sin pasos" else rutina.pasos.joinToString(" → ") { it.descripcion },
                )
            }
            Switch(checked = rutina.activa, onCheckedChange = alActivar)
        }
    }
}

// =============================================================================================
// Editor de una rutina
// =============================================================================================

private class BorradorRutina(r: Rutina) {
    val id = r.id
    val creado = r.creado
    var nombre by mutableStateOf(r.nombre)
    var activa by mutableStateOf(r.activa)
    var disparador by mutableStateOf(r.disparador)
    val pasos = mutableStateListOf<Paso>().apply { addAll(r.pasos) }
    var preguntar by mutableStateOf(r.preguntar)
    var notificar by mutableStateOf(r.notificar)

    fun aRutina() = Rutina(
        id = id,
        nombre = nombre.trim().ifEmpty { disparador?.descripcion ?: "Rutina" },
        activa = activa,
        disparador = disparador,
        pasos = pasos.toList(),
        preguntar = preguntar,
        notificar = notificar,
        creado = creado,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaEditorRutina(id: Long, plantilla: Int, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    var borrador by remember {
        mutableStateOf(
            if (id == 0L) BorradorRutina(Plantillas.rutinas.getOrNull(plantilla)?.copy(creado = System.currentTimeMillis()) ?: Rutina()) else null,
        )
    }
    LaunchedEffect(id) {
        if (id != 0L) borrador = BorradorRutina(app.repo.obtenerRutina(id) ?: Rutina())
    }
    var editandoDisparador by remember { mutableStateOf(false) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var avisosContraria by remember { mutableStateOf<List<String>?>(null) }
    // Al crear la contraria, el borrador pasa a ser una rutina nueva (id 0): se guarda aparte.
    val esNueva = (borrador?.id ?: id) == 0L

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (esNueva) "Nueva rutina" else "Editar rutina") },
                navigationIcon = {
                    IconButton(onClick = alCerrar) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
                },
                actions = {
                    if (!esNueva) {
                        BotonCompartir {
                            compartirElementos(contexto, emptySet(), setOf(id), borrador?.nombre?.ifBlank { null } ?: "Rutina")
                        }
                        IconButton(onClick = { confirmarBorrar = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Eliminar")
                        }
                    }
                },
            )
        },
    ) { relleno ->
        val b = borrador
        if (b == null) {
            Box(Modifier.fillMaxSize().padding(relleno), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(relleno)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = b.nombre,
                onValueChange = { b.nombre = it },
                label = { Text("Nombre") },
                placeholder = { Text(b.disparador?.descripcion ?: "Rutina") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            TituloSeccion("Cuándo")
            Card(
                onClick = { editandoDisparador = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(b.disparador?.descripcion ?: "Toca para elegir cuándo se ejecuta", fontWeight = FontWeight.SemiBold)
                    val falta = b.disparador?.queFalta
                    if (falta != null) {
                        Text(falta, color = MaterialTheme.colorScheme.error)
                    } else {
                        TextoSecundario("Toca para cambiarlo")
                    }
                }
            }

            TarjetaRequisitos(Permisos.requisitos(b.disparador, b.pasos, b.preguntar || b.notificar))

            TituloSeccion("Hacer")
            EditorPasos(b.pasos)

            TituloSeccion("Opciones")
            FilaInterruptor(
                "Preguntar antes de ejecutar",
                "Te llega un aviso con el botón «Ejecutar» en vez de ejecutarse sola.",
                b.preguntar,
            ) { b.preguntar = it }
            FilaInterruptor("Avisar al ejecutarse", "Muestra un aviso discreto cada vez que se ejecuta.", b.notificar) {
                b.notificar = it
            }
            FilaInterruptor("Activa", "Desactívala para conservarla sin que se ejecute.", b.activa) { b.activa = it }

            if (b.disparador != null && b.pasos.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        val c = Contraria.de(b.aRutina())
                        borrador = BorradorRutina(c.rutina)
                        error = null
                        avisosContraria = c.avisos
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Crear rutina contraria") }
                TextoSecundario(
                    "Crea otra rutina que deshace esta: al revés el «cuándo» y los pasos. La original no cambia; " +
                        "revisa la nueva y pulsa «Guardar».",
                )
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(enabled = b.pasos.isNotEmpty(), onClick = { app.ejecutor.ejecutarRutina(b.aRutina()) }) {
                    Text("Probar")
                }
                Button(onClick = {
                    val d = b.disparador
                    error = when {
                        d == null -> "Elige cuándo se ejecuta."
                        d.queFalta != null -> d.queFalta
                        b.pasos.queFalta() != null -> b.pasos.queFalta()
                        d is DisparadorRutina.Horario && d.dias.isEmpty() -> "Elige al menos un día."
                        b.pasos.isEmpty() -> "Añade al menos un paso."
                        else -> null
                    }
                    if (error == null) {
                        val rutina = b.aRutina()
                        alcance.launch {
                            app.repo.guardarRutina(rutina)
                            app.alcance.launch { MotorRutinas.sincronizar(app) }
                            alCerrar()
                        }
                    }
                }) { Text("Guardar") }
            }
        }
    }

    val b = borrador ?: return
    if (editandoDisparador) {
        DialogoDisparador(
            actual = b.disparador,
            alAceptar = {
                b.disparador = it
                editandoDisparador = false
            },
            alCerrar = { editandoDisparador = false },
        )
    }
    avisosContraria?.let { avisos ->
        AlertDialog(
            onDismissRequest = { avisosContraria = null },
            title = { Text("Rutina contraria creada") },
            text = {
                Text(
                    if (avisos.isEmpty()) {
                        "Revísala y pulsa «Guardar». La original sigue igual."
                    } else {
                        "Revísala antes de guardar:\n\n" + avisos.joinToString("\n") { "• $it" }
                    },
                )
            },
            confirmButton = { TextButton(onClick = { avisosContraria = null }) { Text("Vale") } },
        )
    }
    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Eliminar «${b.aRutina().nombre}»?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrar = false
                    alcance.launch {
                        app.repo.borrarRutina(b.id)
                        Programador.cancelar(app, b.id)
                        app.alcance.launch { MotorRutinas.sincronizar(app) }
                        alCerrar()
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } },
        )
    }
}

// =============================================================================================
// «Cuándo»: elegir el disparador
// =============================================================================================

private enum class TipoDisparadorRutina(val texto: String) {
    LLEGAR("Llegar a un lugar"),
    SALIR("Salir de un lugar"),
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth"),
    HORA("Hora del día"),
    CARGADOR("Cargador"),
    BATERIA("Batería baja"),
    APP("Abrir o salir de una app"),
    AURICULARES("Auriculares"),
    NOTIFICACION("Notificación de una app"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoDisparador(actual: DisparadorRutina?, alAceptar: (DisparadorRutina) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    var tipo by remember {
        mutableStateOf(
            when (actual) {
                is DisparadorRutina.Zona -> if (actual.entrar) TipoDisparadorRutina.LLEGAR else TipoDisparadorRutina.SALIR
                is DisparadorRutina.Wifi -> TipoDisparadorRutina.WIFI
                is DisparadorRutina.Bluetooth -> TipoDisparadorRutina.BLUETOOTH
                is DisparadorRutina.Horario -> TipoDisparadorRutina.HORA
                is DisparadorRutina.Cargador -> TipoDisparadorRutina.CARGADOR
                is DisparadorRutina.BateriaBaja -> TipoDisparadorRutina.BATERIA
                is DisparadorRutina.App -> TipoDisparadorRutina.APP
                is DisparadorRutina.Auriculares -> TipoDisparadorRutina.AURICULARES
                is DisparadorRutina.Notificacion -> TipoDisparadorRutina.NOTIFICACION
                null -> TipoDisparadorRutina.LLEGAR
            },
        )
    }
    val zona = actual as? DisparadorRutina.Zona
    var nombreLugar by remember { mutableStateOf(zona?.nombre ?: "Casa") }
    var coordenadas by remember {
        mutableStateOf(zona?.takeIf { it.tieneUbicacion }?.let { formatearCoordenadas(it.latitud, it.longitud) } ?: "")
    }
    var radio by remember { mutableFloatStateOf((zona?.radio ?: 150).toFloat()) }
    var buscando by remember { mutableStateOf(false) }

    var conectar by remember {
        mutableStateOf(
            when (actual) {
                is DisparadorRutina.Wifi -> actual.conectar
                is DisparadorRutina.Bluetooth -> actual.conectar
                is DisparadorRutina.Cargador -> actual.conectar
                is DisparadorRutina.App -> actual.abrir
                is DisparadorRutina.Auriculares -> actual.conectar
                else -> true
            },
        )
    }
    var ssid by remember { mutableStateOf((actual as? DisparadorRutina.Wifi)?.ssid?.takeUnless { it == PENDIENTE }.orEmpty()) }
    var bt by remember {
        mutableStateOf((actual as? DisparadorRutina.Bluetooth)?.let { it.nombre to it.direccion } ?: ("Cualquier dispositivo" to null))
    }
    var minuto by remember { mutableIntStateOf((actual as? DisparadorRutina.Horario)?.minuto ?: (8 * 60)) }
    var dias by remember { mutableStateOf((actual as? DisparadorRutina.Horario)?.dias ?: setOf(1, 2, 3, 4, 5)) }
    var nivel by remember { mutableFloatStateOf(((actual as? DisparadorRutina.BateriaBaja)?.nivel ?: 20).toFloat()) }
    var appElegida by remember {
        mutableStateOf(
            (actual as? DisparadorRutina.App)?.let { it.paquete to it.etiqueta }
                ?: (actual as? DisparadorRutina.Notificacion)?.let { it.paquete to it.etiqueta },
        )
    }
    var conBateria by remember { mutableStateOf(((actual as? DisparadorRutina.App)?.bateriaMax ?: 0) > 0) }
    var bateriaApp by remember { mutableFloatStateOf(((actual as? DisparadorRutina.App)?.bateriaMax?.takeIf { it > 0 } ?: 20).toFloat()) }
    var contiene by remember { mutableStateOf((actual as? DisparadorRutina.Notificacion)?.contiene.orEmpty()) }
    var eligiendoApp by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun construir(): DisparadorRutina? = when (tipo) {
        TipoDisparadorRutina.LLEGAR, TipoDisparadorRutina.SALIR -> {
            val (lat, lon) = leerCoordenadas(coordenadas) ?: (0.0 to 0.0)
            DisparadorRutina.Zona(
                nombreLugar.trim().ifBlank { "el lugar" },
                lat,
                lon,
                radio.toInt(),
                entrar = tipo == TipoDisparadorRutina.LLEGAR,
            )
        }
        TipoDisparadorRutina.WIFI -> DisparadorRutina.Wifi(ssid.trim().ifBlank { null }, conectar)
        TipoDisparadorRutina.BLUETOOTH -> DisparadorRutina.Bluetooth(bt.second, bt.first, conectar)
        TipoDisparadorRutina.HORA -> DisparadorRutina.Horario(minuto, dias)
        TipoDisparadorRutina.CARGADOR -> DisparadorRutina.Cargador(conectar)
        TipoDisparadorRutina.BATERIA -> DisparadorRutina.BateriaBaja(nivel.toInt())
        TipoDisparadorRutina.APP -> appElegida?.let {
            DisparadorRutina.App(it.first, it.second, conectar, if (conBateria) bateriaApp.toInt() else 0)
        }
        TipoDisparadorRutina.AURICULARES -> DisparadorRutina.Auriculares(conectar)
        TipoDisparadorRutina.NOTIFICACION -> appElegida?.let { DisparadorRutina.Notificacion(it.first, it.second, contiene.trim()) }
    }

    PantallaCompleta(
        titulo = "Cuándo",
        alCerrar = alCerrar,
        alAceptar = {
            val d = construir()
            if (d == null) {
                error = "Elige la app."
            } else if (d is DisparadorRutina.Zona && coordenadas.isNotBlank() && leerCoordenadas(coordenadas) == null) {
                error = "Las coordenadas no son válidas. Escríbelas como «40.4168, -3.7038»."
            } else {
                alAceptar(d)
            }
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // La build del POCO no tiene el lector de notificaciones (es de Shh).
            TipoDisparadorRutina.entries.filter { it != TipoDisparadorRutina.NOTIFICACION || com.atajosbotones.app.logica.Funciones.extras }.forEach { t ->
                FilterChip(selected = tipo == t, onClick = { tipo = t }, label = { Text(t.texto) })
            }
        }

        when (tipo) {
            TipoDisparadorRutina.LLEGAR, TipoDisparadorRutina.SALIR -> {
                OutlinedTextField(
                    value = nombreLugar,
                    onValueChange = { nombreLugar = it },
                    label = { Text("Nombre del lugar") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = coordenadas,
                    onValueChange = { coordenadas = it },
                    label = { Text("Coordenadas (latitud, longitud)") },
                    placeholder = { Text("40.4168, -3.7038") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = !buscando,
                    onClick = {
                        if (!Permisos.ubicacion(contexto)) {
                            error = "Concede primero el permiso de ubicación (aviso «Faltan permisos» de la rutina)."
                        } else {
                            buscando = true
                            ubicacionActual(contexto) { posicion ->
                                buscando = false
                                if (posicion == null) {
                                    error = "No se pudo obtener la ubicación. Activa el GPS y vuelve a intentarlo."
                                } else {
                                    coordenadas = formatearCoordenadas(posicion.first, posicion.second)
                                    error = null
                                }
                            }
                        }
                    },
                ) { Text(if (buscando) "Buscando…" else "Usar mi ubicación actual") }
                TextoSecundario(
                    "También puedes copiarlas de Google Maps: mantén pulsado el sitio y toca las coordenadas " +
                        "que aparecen arriba. No hace falta Internet en esta app.",
                )
                Text("Radio: ${radio.toInt()} m")
                Slider(value = radio, onValueChange = { radio = it }, valueRange = 100f..2000f, steps = 37)
                TextoSecundario(
                    "Con menos de 150 m puede fallar. Android avisa al cruzar el borde, a veces con 1 o 2 minutos " +
                        "de retraso si el móvil está en reposo.",
                )
            }

            TipoDisparadorRutina.WIFI -> {
                SelectorConectar(conectar, "Al conectarse", "Al desconectarse") { conectar = it }
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = { Text("Nombre de la red (vacío = cualquiera)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    val actualRed = Condiciones.wifiActual(contexto).second
                    if (actualRed != null) ssid = actualRed else error = "No se puede leer la red actual (¿permiso de ubicación?)."
                }) { Text("Usar la red actual") }
                TextoSecundario("Necesita el servicio de accesibilidad activo, que es quien vigila el Wi-Fi.")
            }

            TipoDisparadorRutina.BLUETOOTH -> {
                SelectorConectar(conectar, "Al conectar", "Al desconectar") { conectar = it }
                SelectorBluetooth(bt.second) { nombre, direccion -> bt = nombre to direccion }
            }

            TipoDisparadorRutina.HORA -> {
                SelectorHora("Hora", minuto) { minuto = it }
                SelectorDias(dias) { dias = it }
            }

            TipoDisparadorRutina.CARGADOR -> SelectorConectar(conectar, "Al enchufar", "Al desenchufar") { conectar = it }

            TipoDisparadorRutina.BATERIA -> {
                Text("Cuando baje del ${nivel.toInt()} %")
                Slider(value = nivel, onValueChange = { nivel = it }, valueRange = 5f..50f, steps = 8)
            }

            TipoDisparadorRutina.APP -> {
                SelectorConectar(conectar, "Al abrirla", "Al salir de ella") { conectar = it }
                OutlinedButton(onClick = { eligiendoApp = true }) {
                    Text(appElegida?.second ?: "Elegir app")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Solo con poca batería", Modifier.weight(1f))
                    Switch(checked = conBateria, onCheckedChange = { conBateria = it })
                }
                if (conBateria) {
                    Text("Si está por debajo del ${bateriaApp.toInt()} %")
                    Slider(value = bateriaApp, onValueChange = { bateriaApp = it }, valueRange = 5f..80f, steps = 14)
                }
                TextoSecundario("Necesita el servicio de accesibilidad activo (solo mira qué app está delante).")
            }

            TipoDisparadorRutina.AURICULARES -> {
                SelectorConectar(conectar, "Al ponértelos", "Al quitártelos") { conectar = it }
                TextoSecundario("Con cable, USB o Bluetooth. Lo avisa el sistema: no gasta batería.")
            }

            TipoDisparadorRutina.NOTIFICACION -> {
                OutlinedButton(onClick = { eligiendoApp = true }) {
                    Text(appElegida?.second ?: "Elegir app")
                }
                OutlinedTextField(
                    value = contiene,
                    onValueChange = { contiene = it },
                    label = { Text("Solo si dice… (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextoSecundario("Una vez por notificación. Usa el acceso a notificaciones de Shh (actívalo en Permisos).")
            }
        }
        construir()?.let { TextoSecundario("Se ejecutará: ${it.descripcion.replaceFirstChar { c -> c.lowercase() }}.") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }

    if (eligiendoApp) {
        DialogoApps(
            alElegir = { paquete, etiqueta ->
                appElegida = paquete to etiqueta
                eligiendoApp = false
            },
            alCerrar = { eligiendoApp = false },
        )
    }
}

@Composable
private fun SelectorConectar(valor: Boolean, si: String, no: String, alCambiar: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = valor, onClick = { alCambiar(true) }, label = { Text(si) })
        FilterChip(selected = !valor, onClick = { alCambiar(false) }, label = { Text(no) })
    }
}

private fun formatearCoordenadas(lat: Double, lon: Double) = String.format(Locale.US, "%.6f, %.6f", lat, lon)

private fun leerCoordenadas(texto: String): Pair<Double, Double>? {
    val partes = texto.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    if (partes.size != 2) return null
    val lat = partes[0].toDoubleOrNull() ?: return null
    val lon = partes[1].toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return lat to lon
}

@SuppressLint("MissingPermission")
private fun ubicacionActual(contexto: Context, alObtener: (Pair<Double, Double>?) -> Unit) {
    try {
        LocationServices.getFusedLocationProviderClient(contexto)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { loc -> alObtener(loc?.let { it.latitude to it.longitude }) }
            .addOnFailureListener { alObtener(null) }
    } catch (_: Exception) {
        alObtener(null)
    }
}
