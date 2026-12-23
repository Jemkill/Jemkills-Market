package com.atajosbotones.app.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.AccionApp
import com.atajosbotones.app.datos.AccionMultimedia
import com.atajosbotones.app.datos.AccionSistema
import com.atajosbotones.app.datos.Condicion
import com.atajosbotones.app.datos.DIAS_CORTOS
import com.atajosbotones.app.datos.Flujo
import com.atajosbotones.app.datos.Modo
import com.atajosbotones.app.datos.ModoSonido
import com.atajosbotones.app.datos.OpcionMenu
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.TODOS_LOS_DIAS
import com.atajosbotones.app.datos.TipoConexion
import com.atajosbotones.app.datos.PENDIENTE
import com.atajosbotones.app.datos.formatearSegundos
import com.atajosbotones.app.datos.hhmm
import com.atajosbotones.app.logica.Condiciones
import com.atajosbotones.app.logica.Enlaces
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.shh.repo as repoShh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class GrupoPaso(val titulo: String) {
    ABRIR("Abrir"),
    MOVIL("Ajustes del móvil"),
    AVISOS("Avisos y preguntas"),
    LOGICA("Lógica"),
}

enum class TipoPaso(val texto: String, val grupo: GrupoPaso) {
    APP("Abrir una app", GrupoPaso.ABRIR),
    RODEAR("Rodear para buscar (Circle to Search)", GrupoPaso.ABRIR),
    ENLACE("Abrir un enlace o deep link", GrupoPaso.ABRIR),
    ACCESO("Acceso directo de otra app", GrupoPaso.ABRIR),
    ATAJO("Ejecutar uno de tus atajos", GrupoPaso.ABRIR),
    RUTINA("Ejecutar una de tus rutinas", GrupoPaso.ABRIR),
    LINTERNA("Linterna", GrupoPaso.MOVIL),
    DND("No molestar", GrupoPaso.MOVIL),
    CONCENTRACION("Modo de concentración (Shh)", GrupoPaso.MOVIL),
    SONIDO("Modo de sonido (sonido, vibración, silencio)", GrupoPaso.MOVIL),
    VOLUMEN("Volumen", GrupoPaso.MOVIL),
    BRILLO("Brillo", GrupoPaso.MOVIL),
    ROTACION("Girar la pantalla automáticamente", GrupoPaso.MOVIL),
    MULTIMEDIA("Música y vídeo", GrupoPaso.MOVIL),
    SISTEMA("Acción del sistema (bloquear, captura…)", GrupoPaso.MOVIL),
    CONEXION("Datos, wifi, avión, Bluetooth o ubicación (Shizuku)", GrupoPaso.MOVIL),
    CONTROL_APP("Cerrar o congelar una app (Shizuku)", GrupoPaso.MOVIL),
    NOTIFICACION("Mostrar un aviso", GrupoPaso.AVISOS),
    CONFIRMAR("Preguntar Sí / No", GrupoPaso.AVISOS),
    MENU("Elegir de un menú", GrupoPaso.AVISOS),
    VIBRAR("Vibrar", GrupoPaso.AVISOS),
    SI("Si… (condición)", GrupoPaso.LOGICA),
    REPETIR("Repetir", GrupoPaso.LOGICA),
    ESPERAR("Esperar", GrupoPaso.LOGICA),
    DETENER("Detener aquí", GrupoPaso.LOGICA),
}

/** Paso compuesto (Si / Repetir / Menú) que se está editando; indice null = nuevo. */
private data class Edicion(val indice: Int?, val paso: Paso)

/**
 * Lista editable de pasos, compartida por los atajos y las rutinas. Los pasos Si, Repetir y Menú
 * se editan en una pantalla propia que a su vez usa este mismo editor (se pueden anidar).
 */
@Composable
fun EditorPasos(pasos: SnapshotStateList<Paso>, modifier: Modifier = Modifier) {
    var eligiendoTipo by remember { mutableStateOf(false) }
    var dialogo by remember { mutableStateOf<TipoPaso?>(null) }
    var edicion by remember { mutableStateOf<Edicion?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Selector de accesos directos «clásicos» (ACTION_CREATE_SHORTCUT) de otras apps.
    val selectorAcceso = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val datos = r.data
        if (r.resultCode != Activity.RESULT_OK || datos == null) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val destino = IntentCompat.getParcelableExtra(datos, Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java)
        @Suppress("DEPRECATION")
        val nombreAcceso = datos.getStringExtra(Intent.EXTRA_SHORTCUT_NAME) ?: "Acceso directo"
        if (destino != null) {
            pasos.add(Paso.AccesoDirecto(destino.toUri(Intent.URI_INTENT_SCHEME), nombreAcceso))
        } else {
            error = "Esa app no devuelve un acceso directo compatible. Prueba con «Abrir un enlace»."
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pasos.isEmpty()) TextoSecundario("Sin pasos todavía.")
        pasos.forEachIndexed { i, paso ->
            FilaPaso(
                numero = i + 1,
                paso = paso,
                puedeSubir = i > 0,
                puedeBajar = i < pasos.lastIndex,
                alSubir = { pasos.add(i - 1, pasos.removeAt(i)) },
                alBajar = { pasos.add(i + 1, pasos.removeAt(i)) },
                alQuitar = { pasos.removeAt(i) },
                alEditar = if (paso.esCompuesto) ({ edicion = Edicion(i, paso) }) else null,
            )
        }
        OutlinedButton(onClick = { eligiendoTipo = true }) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Añadir paso")
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }

    if (eligiendoTipo) {
        DialogoTipoPaso(
            alElegir = { tipo ->
                eligiendoTipo = false
                when (tipo) {
                    TipoPaso.SI -> {
                        edicion = Edicion(null, Paso.Si(Condicion.Wifi(null), false, emptyList(), emptyList()))
                    }
                    TipoPaso.REPETIR -> {
                        edicion = Edicion(null, Paso.Repetir(3, emptyList()))
                    }
                    TipoPaso.MENU -> {
                        edicion = Edicion(
                            null,
                            Paso.Menu(
                                "¿Qué quieres hacer?",
                                listOf(OpcionMenu("Opción 1", emptyList()), OpcionMenu("Opción 2", emptyList())),
                            ),
                        )
                    }
                    TipoPaso.RODEAR -> {
                        pasos.add(Paso.Sistema(AccionSistema.RODEAR))
                    }
                    TipoPaso.DETENER -> {
                        pasos.add(Paso.Detener)
                    }
                    else -> {
                        dialogo = tipo
                    }
                }
                Unit
            },
            alCerrar = { eligiendoTipo = false },
        )
    }

    edicion?.let { e ->
        DialogoPasoCompuesto(
            paso = e.paso,
            alGuardar = { nuevo ->
                val indice = e.indice
                if (indice == null) {
                    pasos.add(nuevo)
                } else {
                    pasos[indice] = nuevo
                }
                edicion = null
            },
            alCerrar = { edicion = null },
        )
    }

    val cerrar = { dialogo = null }
    val anadir: (Paso) -> Unit = {
        pasos.add(it)
        dialogo = null
    }
    when (dialogo) {
        TipoPaso.APP -> DialogoApps(alElegir = { paquete, etiqueta -> anadir(Paso.AbrirApp(paquete, etiqueta)) }, alCerrar = cerrar)
        TipoPaso.ENLACE -> DialogoEnlace(alAceptar = { anadir(Paso.AbrirEnlace(it)) }, alCerrar = cerrar)
        TipoPaso.ACCESO -> DialogoAccesos(
            alElegir = { intent ->
                dialogo = null
                try {
                    selectorAcceso.launch(intent)
                } catch (_: Exception) {
                    error = "No se pudo abrir ese acceso directo."
                }
            },
            alCerrar = cerrar,
        )
        TipoPaso.ATAJO -> DialogoAtajos(alElegir = { id, nombre -> anadir(Paso.EjecutarAtajo(id, nombre)) }, alCerrar = cerrar)
        TipoPaso.RUTINA -> DialogoRutinas(alElegir = { id, nombre -> anadir(Paso.EjecutarRutina(id, nombre)) }, alCerrar = cerrar)
        TipoPaso.LINTERNA -> DialogoOpciones("Linterna", Modo.entries, { it.texto }, { anadir(Paso.Linterna(it)) }, cerrar)
        TipoPaso.DND -> DialogoOpciones("No molestar", Modo.entries, { it.texto }, { anadir(Paso.NoMolestar(it)) }, cerrar)
        TipoPaso.CONCENTRACION -> DialogoConcentracion(alAceptar = anadir, alCerrar = cerrar)
        TipoPaso.SONIDO -> DialogoOpciones("Modo de sonido", ModoSonido.entries, { it.texto }, { anadir(Paso.Sonido(it)) }, cerrar)
        TipoPaso.VOLUMEN -> DialogoVolumen(alAceptar = anadir, alCerrar = cerrar)
        TipoPaso.BRILLO -> DialogoBrillo(alAceptar = anadir, alCerrar = cerrar)
        TipoPaso.ROTACION ->
            DialogoOpciones("Girar la pantalla automáticamente", Modo.entries, { it.texto }, { anadir(Paso.Rotacion(it)) }, cerrar)
        TipoPaso.MULTIMEDIA ->
            DialogoOpciones("Música y vídeo", AccionMultimedia.entries, { it.texto }, { anadir(Paso.Multimedia(it)) }, cerrar)
        TipoPaso.SISTEMA ->
            DialogoOpciones("Acción del sistema", AccionSistema.entries - AccionSistema.RODEAR, { it.texto }, { anadir(Paso.Sistema(it)) }, cerrar)
        TipoPaso.CONEXION -> DialogoConexion(alAceptar = anadir, alCerrar = cerrar)
        TipoPaso.CONTROL_APP -> DialogoControlApp(alAceptar = anadir, alCerrar = cerrar)
        TipoPaso.NOTIFICACION -> DialogoAviso(alAceptar = anadir, alCerrar = cerrar)
        TipoPaso.CONFIRMAR -> DialogoTexto(
            titulo = "Preguntar Sí / No",
            etiqueta = "Pregunta",
            inicial = "¿Continúo?",
            ayuda = "Si respondes «No» (o no respondes en 10 minutos), los pasos siguientes no se ejecutan.",
            alAceptar = { anadir(Paso.Confirmar(it)) },
            alCerrar = cerrar,
        )
        TipoPaso.ESPERAR -> DialogoOpciones(
            "Esperar",
            listOf(500L, 1_000L, 2_000L, 3_000L, 5_000L, 10_000L, 30_000L, 60_000L, 300_000L),
            { formatearSegundos(it) },
            { anadir(Paso.Esperar(it)) },
            cerrar,
        )
        TipoPaso.VIBRAR -> DialogoOpciones(
            "Vibrar",
            listOf(80L, 400L),
            { if (it <= 100) "Corta" else "Larga" },
            { anadir(Paso.Vibrar(it)) },
            cerrar,
        )
        TipoPaso.SI, TipoPaso.REPETIR, TipoPaso.MENU, TipoPaso.DETENER, TipoPaso.RODEAR, null -> Unit
    }
}

@Composable
private fun FilaPaso(
    numero: Int,
    paso: Paso,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    alSubir: () -> Unit,
    alBajar: () -> Unit,
    alQuitar: () -> Unit,
    alEditar: (() -> Unit)?,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (alEditar != null) Modifier.clickable(onClick = alEditar) else Modifier),
        colors = if (paso.esCompuesto) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                Text("$numero. ${paso.descripcion}", fontWeight = if (paso.esCompuesto) FontWeight.SemiBold else null)
                resumenCompuesto(paso)?.let { TextoSecundario(it) }
            }
            if (alEditar != null) {
                IconButton(onClick = alEditar) { Icon(Icons.Filled.Edit, contentDescription = "Editar") }
            }
            IconButton(enabled = puedeSubir, onClick = alSubir) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Subir")
            }
            IconButton(enabled = puedeBajar, onClick = alBajar) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Bajar")
            }
            IconButton(onClick = alQuitar) { Icon(Icons.Filled.Delete, contentDescription = "Quitar") }
        }
    }
}

private fun resumenCompuesto(paso: Paso): String? = when (paso) {
    is Paso.Si -> "Entonces: ${resumenLista(paso.entonces)}\nSi no: ${resumenLista(paso.siNo)}"
    is Paso.Repetir -> resumenLista(paso.pasos)
    is Paso.Menu -> paso.opciones.joinToString("\n") { "${it.nombre}: ${resumenLista(it.pasos)}" }
    else -> null
}

private fun resumenLista(pasos: List<Paso>) =
    if (pasos.isEmpty()) "nada" else pasos.joinToString(" → ") { it.descripcion }

// ---------------------------------------------------------------------------------------------
// Pasos compuestos: Si / Repetir / Menú
// ---------------------------------------------------------------------------------------------

@Composable
fun PantallaCompleta(titulo: String, alCerrar: () -> Unit, alAceptar: () -> Unit, contenido: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = alCerrar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CabeceraPantallaCompleta(titulo, alCerrar, alAceptar, contenido)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CabeceraPantallaCompleta(titulo: String, alCerrar: () -> Unit, alAceptar: () -> Unit, contenido: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    IconButton(onClick = alCerrar) { Icon(Icons.Filled.Close, contentDescription = "Cerrar") }
                },
                actions = { TextButton(onClick = alAceptar) { Text("Aceptar") } },
            )
        },
    ) { relleno ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(relleno)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { contenido() }
    }
}

@Composable
private fun DialogoPasoCompuesto(paso: Paso, alGuardar: (Paso) -> Unit, alCerrar: () -> Unit) {
    when (paso) {
        is Paso.Si -> EditorSi(paso, alGuardar, alCerrar)
        is Paso.Repetir -> EditorRepetir(paso, alGuardar, alCerrar)
        is Paso.Menu -> EditorMenu(paso, alGuardar, alCerrar)
        else -> alCerrar()
    }
}

@Composable
private fun EditorSi(paso: Paso.Si, alGuardar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var condicion by remember { mutableStateOf(paso.condicion) }
    var negar by remember { mutableStateOf(paso.negar) }
    val entonces = remember { mutableStateListOf<Paso>().apply { addAll(paso.entonces) } }
    val siNo = remember { mutableStateListOf<Paso>().apply { addAll(paso.siNo) } }
    var editandoCondicion by remember { mutableStateOf(false) }

    PantallaCompleta(
        titulo = "Si…",
        alCerrar = alCerrar,
        alAceptar = { alGuardar(Paso.Si(condicion, negar, entonces.toList(), siNo.toList())) },
    ) {
        TituloSeccion("Condición")
        Card(onClick = { editandoCondicion = true }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text((if (negar) "Si NO se cumple que " else "Si ") + condicion.descripcion)
                TextoSecundario("Toca para cambiarla")
            }
        }
        FilaInterruptor("Invertir", "Ejecuta «Entonces» cuando la condición NO se cumple.", negar) { negar = it }
        TituloSeccion("Entonces")
        EditorPasos(entonces)
        TituloSeccion("Si no")
        EditorPasos(siNo)
    }

    if (editandoCondicion) {
        DialogoCondicion(
            actual = condicion,
            alAceptar = {
                condicion = it
                editandoCondicion = false
            },
            alCerrar = { editandoCondicion = false },
        )
    }
}

@Composable
private fun EditorRepetir(paso: Paso.Repetir, alGuardar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var veces by remember { mutableIntStateOf(paso.veces) }
    val hijos = remember { mutableStateListOf<Paso>().apply { addAll(paso.pasos) } }
    PantallaCompleta("Repetir", alCerrar, { alGuardar(Paso.Repetir(veces, hijos.toList())) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Veces: $veces", Modifier.weight(1f))
            OutlinedButton(enabled = veces > 2, onClick = { veces-- }) { Text("−") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(enabled = veces < 50, onClick = { veces++ }) { Text("+") }
        }
        TextoSecundario("Por ejemplo: Linterna alternar + Esperar 0,5 s, repetido 6 veces = linterna intermitente.")
        TituloSeccion("Pasos que se repiten")
        EditorPasos(hijos)
    }
}

private class OpcionEditable(nombre: String, pasos: List<Paso>) {
    var nombre by mutableStateOf(nombre)
    val pasos = mutableStateListOf<Paso>().apply { addAll(pasos) }
}

@Composable
private fun EditorMenu(paso: Paso.Menu, alGuardar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var pregunta by remember { mutableStateOf(paso.pregunta) }
    val opciones = remember { mutableStateListOf<OpcionEditable>().apply { addAll(paso.opciones.map { OpcionEditable(it.nombre, it.pasos) }) } }
    PantallaCompleta(
        titulo = "Elegir de un menú",
        alCerrar = alCerrar,
        alAceptar = {
            alGuardar(
                Paso.Menu(
                    pregunta.ifBlank { "¿Qué quieres hacer?" },
                    opciones.mapIndexed { i, o -> OpcionMenu(o.nombre.ifBlank { "Opción ${i + 1}" }, o.pasos.toList()) },
                ),
            )
        },
    ) {
        OutlinedTextField(
            value = pregunta,
            onValueChange = { pregunta = it },
            label = { Text("Pregunta") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextoSecundario(
            "Al llegar a este paso se te pregunta (pantalla o notificación) y se ejecutan los pasos de la opción " +
                "que elijas. Las tres primeras opciones salen también como botones en la notificación.",
        )
        opciones.forEachIndexed { i, opcion ->
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = opcion.nombre,
                    onValueChange = { opcion.nombre = it },
                    label = { Text("Opción ${i + 1}") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                IconButton(enabled = opciones.size > 1, onClick = { opciones.removeAt(i) }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Quitar opción")
                }
            }
            EditorPasos(opcion.pasos, Modifier.padding(start = 16.dp))
        }
        if (opciones.size < 8) {
            OutlinedButton(onClick = { opciones.add(OpcionEditable("Opción ${opciones.size + 1}", emptyList())) }) {
                Text("Añadir opción")
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Condiciones
// ---------------------------------------------------------------------------------------------

private enum class TipoCondicion(val texto: String) {
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth"),
    CARGANDO("Cargando"),
    BATERIA("Batería baja"),
    HORAS("Franja horaria"),
    DIAS("Días"),
    DND("No molestar"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoCondicion(actual: Condicion, alAceptar: (Condicion) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    var tipo by remember {
        mutableStateOf(
            when (actual) {
                is Condicion.Wifi -> TipoCondicion.WIFI
                is Condicion.Bluetooth -> TipoCondicion.BLUETOOTH
                Condicion.Cargando -> TipoCondicion.CARGANDO
                is Condicion.BateriaMenor -> TipoCondicion.BATERIA
                is Condicion.Horas -> TipoCondicion.HORAS
                is Condicion.Dias -> TipoCondicion.DIAS
                Condicion.NoMolestarActivo -> TipoCondicion.DND
            },
        )
    }
    var ssid by remember { mutableStateOf((actual as? Condicion.Wifi)?.ssid?.takeUnless { it == PENDIENTE }.orEmpty()) }
    var bt by remember { mutableStateOf((actual as? Condicion.Bluetooth)?.let { it.direccion?.let { d -> it.nombre to d } }) }
    var nivel by remember { mutableFloatStateOf(((actual as? Condicion.BateriaMenor)?.nivel ?: 20).toFloat()) }
    var desde by remember { mutableIntStateOf((actual as? Condicion.Horas)?.desde ?: (22 * 60)) }
    var hasta by remember { mutableIntStateOf((actual as? Condicion.Horas)?.hasta ?: (7 * 60)) }
    var dias by remember { mutableStateOf((actual as? Condicion.Dias)?.dias ?: setOf(1, 2, 3, 4, 5)) }

    val resultado: Condicion = when (tipo) {
        TipoCondicion.WIFI -> Condicion.Wifi(ssid.trim().ifBlank { null })
        TipoCondicion.BLUETOOTH -> bt?.let { Condicion.Bluetooth(it.second, it.first) } ?: Condicion.Bluetooth(null, "Cualquiera")
        TipoCondicion.CARGANDO -> Condicion.Cargando
        TipoCondicion.BATERIA -> Condicion.BateriaMenor(nivel.toInt())
        TipoCondicion.HORAS -> Condicion.Horas(desde, hasta)
        TipoCondicion.DIAS -> Condicion.Dias(dias)
        TipoCondicion.DND -> Condicion.NoMolestarActivo
    }

    PantallaCompleta("Condición", alCerrar, { alAceptar(resultado) }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TipoCondicion.entries.forEach { t ->
                FilterChip(selected = tipo == t, onClick = { tipo = t }, label = { Text(t.texto) })
            }
        }
        when (tipo) {
            TipoCondicion.WIFI -> {
                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = { Text("Nombre de la red (vacío = cualquiera)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { Condiciones.wifiActual(contexto).second?.let { ssid = it } }) {
                    Text("Usar la red actual")
                }
                TextoSecundario("Para leer el nombre de la red, Android exige el permiso de ubicación.")
            }
            TipoCondicion.BLUETOOTH -> SelectorBluetooth(bt?.second) { nombre, direccion ->
                bt = if (direccion == null) null else nombre to direccion
            }
            TipoCondicion.BATERIA -> {
                Text("Por debajo del ${nivel.toInt()} %")
                Slider(value = nivel, onValueChange = { nivel = it }, valueRange = 5f..95f, steps = 17)
            }
            TipoCondicion.HORAS -> {
                SelectorHora("Desde", desde) { desde = it }
                SelectorHora("Hasta", hasta) { hasta = it }
                TextoSecundario("Puede cruzar la medianoche (por ejemplo, de 22:00 a 07:00).")
            }
            TipoCondicion.DIAS -> SelectorDias(dias) { dias = it }
            TipoCondicion.CARGANDO, TipoCondicion.DND -> Unit
        }
        TextoSecundario("Se cumple si ${resultado.descripcion}.")
    }
}

// ---------------------------------------------------------------------------------------------
// Selectores reutilizables
// ---------------------------------------------------------------------------------------------

/** Hora con botones −/+ (minutos desde las 00:00). */
@Composable
fun SelectorHora(titulo: String, minutos: Int, alCambiar: (Int) -> Unit) {
    fun ajustar(delta: Int) = alCambiar(((minutos + delta) % 1440 + 1440) % 1440)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$titulo: ${hhmm(minutos)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { ajustar(-60) }) { Text("−1 h") }
        Spacer(Modifier.width(4.dp))
        OutlinedButton(onClick = { ajustar(60) }) { Text("+1 h") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = { ajustar(-5) }) { Text("−5 min") }
        Spacer(Modifier.width(4.dp))
        OutlinedButton(onClick = { ajustar(5) }) { Text("+5 min") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorDias(dias: Set<Int>, alCambiar: (Set<Int>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..7).forEach { d ->
            FilterChip(
                selected = d in dias,
                onClick = { alCambiar(if (d in dias) dias - d else dias + d) },
                label = { Text(DIAS_CORTOS[d - 1]) },
            )
        }
    }
    Row {
        TextButton(onClick = { alCambiar(TODOS_LOS_DIAS) }) { Text("Todos") }
        TextButton(onClick = { alCambiar(setOf(1, 2, 3, 4, 5)) }) { Text("Laborables") }
        TextButton(onClick = { alCambiar(setOf(6, 7)) }) { Text("Fin de semana") }
    }
}

/** Lista de dispositivos Bluetooth emparejados; direccion null = cualquiera. */
@Composable
fun SelectorBluetooth(seleccion: String?, alElegir: (String, String?) -> Unit) {
    val contexto = LocalContext.current
    val vuelta = rememberAlVolver()
    val dispositivos = remember(vuelta) { Condiciones.bluetoothEmparejados(contexto) }
    Column {
        FilaSeleccion("Cualquier dispositivo", seleccion == null) { alElegir("Cualquier dispositivo", null) }
        dispositivos.forEach { (nombre, direccion) ->
            FilaSeleccion(nombre, seleccion.equals(direccion, ignoreCase = true)) { alElegir(nombre, direccion) }
        }
        if (dispositivos.isEmpty()) {
            TextoSecundario(
                "No se ven dispositivos emparejados. Concede el permiso «Dispositivos cercanos» " +
                    "(aviso de arriba o pestaña Permisos) y empareja el dispositivo en Ajustes › Bluetooth.",
            )
        }
    }
}

@Composable
private fun FilaSeleccion(texto: String, elegida: Boolean, alTocar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = alTocar)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = elegida, onCheckedChange = { alTocar() })
        Text(texto)
    }
}

// ---------------------------------------------------------------------------------------------
// Diálogos de pasos sencillos
// ---------------------------------------------------------------------------------------------

@Composable
private fun DialogoTipoPaso(alElegir: (TipoPaso) -> Unit, alCerrar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Añadir paso") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                GrupoPaso.entries.forEach { grupo ->
                    item(key = grupo.name) {
                        Text(
                            grupo.titulo,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(TipoPaso.entries.filter { it.grupo == grupo && (Funciones.extras || it != TipoPaso.CONCENTRACION) }, key = { it.name }) { tipo ->
                        Text(
                            tipo.texto,
                            Modifier
                                .fillMaxWidth()
                                .clickable { alElegir(tipo) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
/** Primero qué conexión y luego qué hacer con ella. */
@Composable
private fun DialogoConexion(alAceptar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var tipo by remember { mutableStateOf<TipoConexion?>(null) }
    val t = tipo
    if (t == null) {
        DialogoOpciones("¿Qué conexión?", TipoConexion.entries, { it.texto }, { tipo = it }, alCerrar)
    } else {
        DialogoOpciones(t.texto, Modo.entries, { it.texto }, { alAceptar(Paso.Conexion(t, it)) }, alCerrar)
    }
}

/** Primero qué hacer y luego con qué modo de Shh. */
@Composable
private fun DialogoConcentracion(alAceptar: (Paso) -> Unit, alCerrar: () -> Unit) {
    val shh = LocalContext.current.repoShh
    val modos by shh.perfiles.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(Unit) { shh.asegurarPerfil() }
    var accion by remember { mutableStateOf<Modo?>(null) }
    val a = accion
    if (a == null) {
        DialogoOpciones("Modo de concentración", Modo.entries, { it.texto }, { accion = it }, alCerrar)
    } else {
        val opciones = modos.map { it.id to it.nombre } + if (a == Modo.APAGAR) listOf(0L to "El que esté encendido") else emptyList()
        DialogoOpciones("¿Qué modo?", opciones, { it.second }, { alAceptar(Paso.Concentracion(a, it.first, it.second)) }, alCerrar)
    }
}

/** Primero qué hacer y luego con qué app. */
@Composable
private fun DialogoControlApp(alAceptar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var accion by remember { mutableStateOf<AccionApp?>(null) }
    val a = accion
    if (a == null) {
        DialogoOpciones("¿Qué hacer con la app?", AccionApp.entries, { it.texto }, { accion = it }, alCerrar)
    } else {
        DialogoApps(alElegir = { paquete, etiqueta -> alAceptar(Paso.ControlApp(a, paquete, etiqueta)) }, alCerrar = alCerrar)
    }
}

@Composable
private fun DialogoVolumen(alAceptar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var flujo by remember { mutableStateOf(Flujo.MULTIMEDIA) }
    var valor by remember { mutableFloatStateOf(50f) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Volumen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Flujo.entries.forEach { f ->
                        FilterChip(selected = flujo == f, onClick = { flujo = f }, label = { Text(f.texto) })
                    }
                }
                Text("${valor.toInt()} %")
                Slider(value = valor, onValueChange = { valor = it }, valueRange = 0f..100f, steps = 19)
            }
        },
        confirmButton = { TextButton(onClick = { alAceptar(Paso.Volumen(flujo, valor.toInt())) }) { Text("Añadir") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoBrillo(alAceptar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var automatico by remember { mutableStateOf(false) }
    var valor by remember { mutableFloatStateOf(50f) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Brillo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilaInterruptor("Automático", "Deja que el móvil lo ajuste solo.", automatico) { automatico = it }
                if (!automatico) {
                    Text("${valor.toInt()} %")
                    Slider(value = valor, onValueChange = { valor = it }, valueRange = 0f..100f, steps = 19)
                }
                TextoSecundario("Necesita el permiso «Modificar ajustes del sistema».")
            }
        },
        confirmButton = {
            TextButton(onClick = { alAceptar(Paso.Brillo(if (automatico) -1 else valor.toInt())) }) { Text("Añadir") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoAviso(alAceptar: (Paso) -> Unit, alCerrar: () -> Unit) {
    var titulo by remember { mutableStateOf("") }
    var texto by remember { mutableStateOf("") }
    var enlace by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Mostrar un aviso") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(titulo, { titulo = it }, label = { Text("Título") }, singleLine = true)
                OutlinedTextField(texto, { texto = it }, label = { Text("Texto") })
                OutlinedTextField(enlace, { enlace = it }, label = { Text("Al tocarlo, abrir (opcional)") }, singleLine = true)
                TextoSecundario(
                    "Android no deja a las apps cambiar el Wi-Fi o el Bluetooth solas, pero un aviso puede " +
                        "llevarte al interruptor con un toque:",
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Enlaces.paneles.forEach { (nombre, uri) ->
                        FilterChip(selected = enlace == uri, onClick = { enlace = uri }, label = { Text(nombre) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = titulo.isNotBlank(),
                onClick = { alAceptar(Paso.Notificacion(titulo.trim(), texto.trim(), enlace.trim().ifBlank { null })) },
            ) { Text("Añadir") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoTexto(
    titulo: String,
    etiqueta: String,
    inicial: String,
    ayuda: String,
    alAceptar: (String) -> Unit,
    alCerrar: () -> Unit,
) {
    var texto by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(texto, { texto = it }, label = { Text(etiqueta) }, singleLine = true)
                TextoSecundario(ayuda)
            }
        },
        confirmButton = { TextButton(enabled = texto.isNotBlank(), onClick = { alAceptar(texto.trim()) }) { Text("Añadir") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoAtajos(alElegir: (Long, String) -> Unit, alCerrar: () -> Unit) {
    val app = LocalContext.current.app
    val mapeos by app.repo.mapeos.collectAsStateWithLifecycle(initialValue = emptyList())
    if (mapeos.isEmpty()) {
        AlertDialog(
            onDismissRequest = alCerrar,
            title = { Text("Ejecutar un atajo") },
            text = { Text("Todavía no tienes atajos de botones.") },
            confirmButton = { TextButton(onClick = alCerrar) { Text("Vale") } },
        )
    } else {
        DialogoOpciones("Ejecutar un atajo", mapeos, { it.nombre }, { alElegir(it.id, it.nombre) }, alCerrar)
    }
}

@Composable
private fun DialogoRutinas(alElegir: (Long, String) -> Unit, alCerrar: () -> Unit) {
    val app = LocalContext.current.app
    val rutinas by app.repo.rutinas.collectAsStateWithLifecycle(initialValue = emptyList())
    if (rutinas.isEmpty()) {
        AlertDialog(
            onDismissRequest = alCerrar,
            title = { Text("Ejecutar una rutina") },
            text = { Text("Todavía no tienes rutinas. Créalas en la pestaña Rutinas.") },
            confirmButton = { TextButton(onClick = alCerrar) { Text("Vale") } },
        )
    } else {
        DialogoOpciones("Ejecutar una rutina", rutinas, { it.nombre }, { alElegir(it.id, it.nombre) }, alCerrar)
    }
}

@Composable
fun DialogoApps(alElegir: (String, String) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    var apps by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var filtro by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = contexto.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .filter { it.first != contexto.packageName }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Elige una app") },
        text = {
            Column {
                OutlinedTextField(
                    value = filtro,
                    onValueChange = { filtro = it },
                    placeholder = { Text("Buscar (p. ej. Wallet)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val lista = apps
                if (lista == null) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val filtradas = lista.filter {
                        filtro.isBlank() || it.second.contains(filtro, true) || it.first.contains(filtro, true)
                    }
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(filtradas, key = { it.first }) { (paquete, etiqueta) ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { alElegir(paquete, etiqueta) }
                                    .padding(vertical = 10.dp),
                            ) {
                                Text(etiqueta)
                                Text(paquete, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoEnlace(alAceptar: (String) -> Unit, alCerrar: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Abrir un enlace") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    label = { Text("Enlace o deep link") },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextoSecundario(
                    "Ejemplos:\n" +
                        "• https://www.ejemplo.com\n" +
                        "• geo:0,0?q=farmacia (buscar en el mapa)\n" +
                        "• google.navigation:q=Trabajo&mode=d (navegar con Maps)\n" +
                        "• tel:  (abre el marcador)\n" +
                        "• intent:#Intent;action=android.media.action.STILL_IMAGE_CAMERA;end (cámara)",
                )
                Text("Pantallas del sistema", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Enlaces.paneles.forEach { (nombre, uri) ->
                        FilterChip(selected = texto == uri, onClick = { texto = uri }, label = { Text(nombre) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = texto.isNotBlank(), onClick = { alAceptar(texto.trim()) }) { Text("Añadir") }
        },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

/** Apps que ofrecen accesos directos «clásicos» (marcar un contacto, una ruta…). */
@Composable
private fun DialogoAccesos(alElegir: (Intent) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    var opciones by remember { mutableStateOf<List<Pair<String, Intent>>?>(null) }
    LaunchedEffect(Unit) {
        opciones = withContext(Dispatchers.IO) {
            val pm = contexto.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_CREATE_SHORTCUT), 0)
                .map { ri ->
                    val app = ri.activityInfo.applicationInfo.loadLabel(pm).toString()
                    val nombre = ri.loadLabel(pm).toString()
                    val texto = if (nombre == app) nombre else "$app · $nombre"
                    texto to Intent(Intent.ACTION_CREATE_SHORTCUT)
                        .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
                }
                .sortedBy { it.first.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Acceso directo de otra app") },
        text = {
            val lista = opciones
            when {
                lista == null -> CircularProgressIndicator()
                lista.isEmpty() -> Text("Ninguna app instalada ofrece accesos directos compatibles. Usa «Abrir un enlace».")
                else -> LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    item {
                        TextoSecundario(
                            "Los accesos que aparecen al mantener pulsado un icono solo puede abrirlos el " +
                                "launcher; aquí salen los que las apps ofrecen a otras apps.",
                        )
                    }
                    items(lista) { (texto, intent) ->
                        Text(
                            texto,
                            Modifier
                                .fillMaxWidth()
                                .clickable { alElegir(intent) }
                                .padding(vertical = 14.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
fun FilaInterruptor(titulo: String, detalle: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { alCambiar(!valor) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(titulo)
            TextoSecundario(detalle)
        }
        Switch(checked = valor, onCheckedChange = alCambiar)
    }
}
