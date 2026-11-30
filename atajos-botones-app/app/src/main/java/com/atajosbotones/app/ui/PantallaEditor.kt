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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.AccionMultimedia
import com.atajosbotones.app.datos.AccionSistema
import com.atajosbotones.app.datos.Disparador
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.Modo
import com.atajosbotones.app.datos.ModoSonido
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.Tecla
import com.atajosbotones.app.datos.formatearSegundos
import com.atajosbotones.app.logica.Permisos
import com.atajosbotones.app.servicio.TileAtajo
import com.atajosbotones.app.widget.WidgetAtajo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TipoDisparador(val texto: String) {
    DOBLE("Doble pulsación"),
    TRIPLE("Triple pulsación"),
    LARGA("Mantener"),
    AMBAS("+ y − a la vez"),
    SECUENCIA("Secuencia"),
    NINGUNO("Sin botón"),
}

enum class TipoPaso(val texto: String) {
    APP("Abrir una app"),
    ENLACE("Abrir un enlace o deep link"),
    ACCESO("Acceso directo de otra app"),
    LINTERNA("Linterna"),
    DND("No molestar"),
    SONIDO("Modo de sonido (sonido, vibración, silencio)"),
    MULTIMEDIA("Música y vídeo"),
    SISTEMA("Acción del sistema (bloquear, captura…)"),
    ESPERAR("Esperar"),
    VIBRAR("Vibrar"),
}

/** Copia editable de un atajo. */
private class Borrador(m: Mapeo) {
    val id = m.id
    val creado = m.creado
    var nombre by mutableStateOf(m.nombre)
    var activo by mutableStateOf(m.activo)
    var tipo by mutableStateOf(
        when (val d = m.disparador) {
            null -> if (m.id == 0L) TipoDisparador.DOBLE else TipoDisparador.NINGUNO
            is Disparador.Larga -> TipoDisparador.LARGA
            Disparador.Ambas -> TipoDisparador.AMBAS
            is Disparador.Secuencia -> {
                val iguales = d.pasos.all { it == d.pasos[0] }
                when {
                    iguales && d.pasos.size == 2 -> TipoDisparador.DOBLE
                    iguales && d.pasos.size == 3 -> TipoDisparador.TRIPLE
                    else -> TipoDisparador.SECUENCIA
                }
            }
        },
    )
    var tecla by mutableStateOf(
        when (val d = m.disparador) {
            is Disparador.Larga -> d.tecla
            is Disparador.Secuencia -> d.pasos[0]
            else -> Tecla.ABAJO
        },
    )
    val secuencia = mutableStateListOf<Tecla>().apply {
        (m.disparador as? Disparador.Secuencia)?.let { addAll(it.pasos) }
    }
    val pasos = mutableStateListOf<Paso>().apply { addAll(m.pasos) }
    var pedirDesbloqueo by mutableStateOf(m.pedirDesbloqueo)
    var vibrar by mutableStateOf(m.vibrar)

    val disparador: Disparador?
        get() = when (tipo) {
            TipoDisparador.DOBLE -> Disparador.Secuencia(listOf(tecla, tecla))
            TipoDisparador.TRIPLE -> Disparador.Secuencia(listOf(tecla, tecla, tecla))
            TipoDisparador.LARGA -> Disparador.Larga(tecla)
            TipoDisparador.AMBAS -> Disparador.Ambas
            TipoDisparador.SECUENCIA ->
                if (secuencia.size >= Disparador.MIN_SECUENCIA) Disparador.Secuencia(secuencia.toList()) else null
            TipoDisparador.NINGUNO -> null
        }

    fun nombrePorDefecto() = pasos.firstOrNull()?.descripcion ?: disparador?.descripcion ?: "Atajo"

    fun aMapeo() = Mapeo(
        id = id,
        nombre = nombre.trim().ifEmpty { nombrePorDefecto() },
        activo = activo,
        disparador = disparador,
        pasos = pasos.toList(),
        pedirDesbloqueo = pedirDesbloqueo,
        vibrar = vibrar,
        creado = creado,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantallaEditor(id: Long, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    val todos by app.repo.mapeos.collectAsStateWithLifecycle(initialValue = emptyList())
    var borrador by remember { mutableStateOf(if (id == 0L) Borrador(Mapeo()) else null) }
    LaunchedEffect(id) {
        if (id != 0L) borrador = Borrador(app.repo.obtener(id) ?: Mapeo())
    }

    var eligiendoTipo by remember { mutableStateOf(false) }
    var dialogo by remember { mutableStateOf<TipoPaso?>(null) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val vuelta = rememberAlVolver()
    val dndConcedido = remember(vuelta) { Permisos.noMolestar(contexto) }

    // Selector de accesos directos «clásicos» (ACTION_CREATE_SHORTCUT) de otras apps.
    val selectorAcceso = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val datos = r.data
        if (r.resultCode != Activity.RESULT_OK || datos == null) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val destino = IntentCompat.getParcelableExtra(datos, Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java)
        @Suppress("DEPRECATION")
        val nombreAcceso = datos.getStringExtra(Intent.EXTRA_SHORTCUT_NAME) ?: "Acceso directo"
        if (destino != null) {
            borrador?.pasos?.add(Paso.AccesoDirecto(destino.toUri(Intent.URI_INTENT_SCHEME), nombreAcceso))
        } else {
            error = "Esa app no devuelve un acceso directo compatible. Prueba con «Abrir un enlace»."
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == 0L) "Nuevo atajo" else "Editar atajo") },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (id != 0L) {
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
            Box(Modifier.fillMaxSize().padding(relleno), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        val disparador = b.disparador
        val conflicto = disparador?.let { d -> todos.firstOrNull { it.id != b.id && it.disparador == d } }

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
                placeholder = { Text(b.nombrePorDefecto()) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // ---------- Botones ----------
            TituloSeccion("Botones")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TipoDisparador.entries.forEach { t ->
                    FilterChip(selected = b.tipo == t, onClick = { b.tipo = t }, label = { Text(t.texto) })
                }
            }
            when (b.tipo) {
                TipoDisparador.DOBLE, TipoDisparador.TRIPLE, TipoDisparador.LARGA -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tecla.entries.forEach { t ->
                            FilterChip(
                                selected = b.tecla == t,
                                onClick = { b.tecla = t },
                                label = { Text("${t.simbolo} ${t.nombre}") },
                            )
                        }
                    }
                }

                TipoDisparador.SECUENCIA -> {
                    Text(
                        if (b.secuencia.isEmpty()) "Toca los botones para formar la secuencia" else b.secuencia.joinToString("  ") { it.simbolo },
                        style = if (b.secuencia.isEmpty()) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.headlineSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tecla.entries.forEach { t ->
                            OutlinedButton(
                                enabled = b.secuencia.size < Disparador.MAX_SECUENCIA,
                                onClick = { b.secuencia.add(t) },
                            ) { Text("${t.simbolo} ${t.nombre}") }
                        }
                        TextButton(enabled = b.secuencia.isNotEmpty(), onClick = { b.secuencia.removeAt(b.secuencia.lastIndex) }) {
                            Text("Borrar última")
                        }
                    }
                }

                else -> Unit
            }

            when {
                b.tipo == TipoDisparador.NINGUNO ->
                    TextoSecundario("Este atajo solo se lanzará desde Ajustes rápidos o el widget.")
                disparador != null -> TextoSecundario("Se activará con: ${disparador.descripcion}.")
            }
            if (b.tipo in listOf(TipoDisparador.DOBLE, TipoDisparador.TRIPLE, TipoDisparador.SECUENCIA)) {
                TextoSecundario(
                    "Mientras este atajo esté activo, una pulsación suelta de ese botón cambia el volumen " +
                        "con un pequeño retraso (lo que tarda en comprobar si viene otra pulsación).",
                )
            }
            if (b.tipo == TipoDisparador.LARGA) {
                TextoSecundario("Mantener el botón ya no subirá o bajará el volumen de forma continua.")
            }
            conflicto?.let {
                Text("Esta combinación ya la usa «${it.nombre}».", color = MaterialTheme.colorScheme.error)
            }

            // ---------- Pasos ----------
            TituloSeccion("Qué hace (en orden)")
            if (b.pasos.isEmpty()) TextoSecundario("Añade al menos un paso.")
            b.pasos.forEachIndexed { i, paso ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. ${paso.descripcion}", Modifier.weight(1f).padding(vertical = 12.dp))
                        IconButton(enabled = i > 0, onClick = { b.pasos.add(i - 1, b.pasos.removeAt(i)) }) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Subir")
                        }
                        IconButton(enabled = i < b.pasos.lastIndex, onClick = { b.pasos.add(i + 1, b.pasos.removeAt(i)) }) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Bajar")
                        }
                        IconButton(onClick = { b.pasos.removeAt(i) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Quitar")
                        }
                    }
                }
            }
            OutlinedButton(onClick = { eligiendoTipo = true }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Añadir paso")
            }
            val necesitaDnd = b.pasos.any { it is Paso.NoMolestar || it is Paso.Sonido }
            if (necesitaDnd && !dndConcedido) {
                Tarjeta("Falta el acceso a «No molestar»", destacada = true) {
                    Text("Sin él no se puede activar No molestar ni poner el móvil en silencio.")
                    Button(onClick = { Permisos.abrir(contexto, Permisos.intentsNoMolestar()) }) { Text("Conceder") }
                }
            }

            // ---------- Opciones ----------
            TituloSeccion("Opciones")
            FilaInterruptor(
                "Pedir desbloqueo si el móvil está bloqueado",
                "Solo si el atajo abre una app, enlace o acceso directo. La linterna, el sonido, etc. " +
                    "funcionan sin desbloquear.",
                b.pedirDesbloqueo,
            ) { b.pedirDesbloqueo = it }
            FilaInterruptor("Vibrar al activarse", "Una vibración corta confirma que se ha reconocido.", b.vibrar) {
                b.vibrar = it
            }
            FilaInterruptor("Activo", "Desactívalo para conservarlo sin que se dispare.", b.activo) { b.activo = it }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(enabled = b.pasos.isNotEmpty(), onClick = { app.ejecutor.ejecutar(b.aMapeo()) }) {
                    Text("Probar")
                }
                Button(onClick = {
                    error = when {
                        b.tipo == TipoDisparador.SECUENCIA && b.secuencia.size < Disparador.MIN_SECUENCIA ->
                            "La secuencia necesita al menos ${Disparador.MIN_SECUENCIA} pulsaciones."
                        b.pasos.isEmpty() -> "Añade al menos un paso."
                        conflicto != null -> "Esa combinación ya la usa «${conflicto.nombre}». Cambia una de las dos."
                        else -> null
                    }
                    if (error == null) {
                        val mapeo = b.aMapeo()
                        alcance.launch {
                            app.repo.guardar(mapeo)
                            refrescarLanzadores(contexto.app)
                            alCerrar()
                        }
                    }
                }) { Text("Guardar") }
            }
        }
    }

    // ---------- Diálogos ----------
    val b = borrador ?: return
    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Eliminar «${b.aMapeo().nombre}»?") },
            text = { Text("Se quitará también de Ajustes rápidos y de los widgets donde esté.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrar = false
                    alcance.launch {
                        app.repo.borrar(b.id)
                        app.preferencias.olvidarMapeo(b.id)
                        refrescarLanzadores(contexto.app)
                        alCerrar()
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } },
        )
    }

    if (eligiendoTipo) {
        DialogoOpciones(
            titulo = "Añadir paso",
            opciones = TipoPaso.entries,
            texto = { it.texto },
            alElegir = { eligiendoTipo = false; dialogo = it },
            alCerrar = { eligiendoTipo = false },
        )
    }

    val cerrar = { dialogo = null }
    val anadir: (Paso) -> Unit = { b.pasos.add(it); dialogo = null }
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
        TipoPaso.LINTERNA -> DialogoOpciones("Linterna", Modo.entries, { it.texto }, { anadir(Paso.Linterna(it)) }, cerrar)
        TipoPaso.DND -> DialogoOpciones("No molestar", Modo.entries, { it.texto }, { anadir(Paso.NoMolestar(it)) }, cerrar)
        TipoPaso.SONIDO -> DialogoOpciones("Modo de sonido", ModoSonido.entries, { it.texto }, { anadir(Paso.Sonido(it)) }, cerrar)
        TipoPaso.MULTIMEDIA ->
            DialogoOpciones("Música y vídeo", AccionMultimedia.entries, { it.texto }, { anadir(Paso.Multimedia(it)) }, cerrar)
        TipoPaso.SISTEMA ->
            DialogoOpciones("Acción del sistema", AccionSistema.entries, { it.texto }, { anadir(Paso.Sistema(it)) }, cerrar)
        TipoPaso.ESPERAR -> DialogoOpciones(
            "Esperar",
            listOf(500L, 1_000L, 2_000L, 3_000L, 5_000L, 10_000L),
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
        null -> Unit
    }
}

/** Actualiza widgets y Ajustes rápidos tras guardar o borrar (sigue aunque se cierre la pantalla). */
private fun refrescarLanzadores(app: com.atajosbotones.app.AtajosApp) {
    app.alcance.launch {
        WidgetAtajo.actualizarTodos(app)
        TileAtajo.refrescar(app)
    }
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

@Composable
private fun DialogoApps(alElegir: (String, String) -> Unit, alCerrar: () -> Unit) {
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

@Composable
private fun DialogoEnlace(alAceptar: (String) -> Unit, alCerrar: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Abrir un enlace") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        "• tel:  (abre el marcador)\n" +
                        "• intent:#Intent;action=android.media.action.STILL_IMAGE_CAMERA;end (cámara)",
                )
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
