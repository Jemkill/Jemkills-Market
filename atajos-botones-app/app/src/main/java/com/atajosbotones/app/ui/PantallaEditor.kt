package com.atajosbotones.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Disparador
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.Tecla
import com.atajosbotones.app.datos.TipoGesto
import com.atajosbotones.app.datos.queFalta
import com.atajosbotones.app.logica.Permisos
import com.atajosbotones.app.servicio.TileAtajo
import com.atajosbotones.app.widget.WidgetAtajo
import kotlinx.coroutines.launch

enum class TipoDisparador(val texto: String) {
    DOBLE("Doble pulsación"),
    TRIPLE("Triple pulsación"),
    LARGA("Mantener"),
    AMBAS("+ y − a la vez"),
    SECUENCIA("Secuencia"),
    AGITAR("Agitar el móvil"),
    TRASERA_DOBLE("Doble toque atrás"),
    TRASERA_TRIPLE("Triple toque atrás"),
    NUDILLO("Dos golpes de nudillo"),
    DOS_DEDOS("Bajar dos dedos"),
    TRES_DEDOS("Bajar tres dedos"),
    NINGUNO("Sin botón"),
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
            Disparador.Agitar -> TipoDisparador.AGITAR
            is Disparador.ToqueTrasero -> if (d.veces == 3) TipoDisparador.TRASERA_TRIPLE else TipoDisparador.TRASERA_DOBLE
            is Disparador.Gesto -> when (d.tipo) {
                TipoGesto.NUDILLO -> TipoDisparador.NUDILLO
                TipoGesto.DOS_DEDOS -> TipoDisparador.DOS_DEDOS
                TipoGesto.TRES_DEDOS -> TipoDisparador.TRES_DEDOS
            }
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
            TipoDisparador.AGITAR -> Disparador.Agitar
            TipoDisparador.TRASERA_DOBLE -> Disparador.ToqueTrasero(2)
            TipoDisparador.TRASERA_TRIPLE -> Disparador.ToqueTrasero(3)
            TipoDisparador.NUDILLO -> Disparador.Gesto(TipoGesto.NUDILLO)
            TipoDisparador.DOS_DEDOS -> Disparador.Gesto(TipoGesto.DOS_DEDOS)
            TipoDisparador.TRES_DEDOS -> Disparador.Gesto(TipoGesto.TRES_DEDOS)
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
    var confirmarBorrar by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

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
                        BotonCompartir {
                            compartirElementos(contexto, setOf(id), emptySet(), borrador?.nombre?.ifBlank { null } ?: "Atajo")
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
            TituloSeccion("Cómo se activa")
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
                    TextoSecundario("Este atajo solo se lanzará desde Ajustes rápidos, el widget o una rutina.")
                disparador != null -> TextoSecundario("Se activará con: ${disparador.descripcion}.")
            }
            if (b.tipo == TipoDisparador.AMBAS) {
                TextoSecundario(
                    "Ojo: en HyperOS 4 (Android 17) el sistema se queda los dos botones pulsados a la vez y no " +
                        "llegan a Catapult. Si no salta, usa una secuencia (▲ y luego ▼).",
                )
            }
            if (b.tipo in listOf(TipoDisparador.DOBLE, TipoDisparador.TRIPLE, TipoDisparador.SECUENCIA)) {
                TextoSecundario(
                    "Mientras este atajo esté activo, una pulsación suelta de ese botón cambia el volumen " +
                        "con un pequeño retraso (lo que tarda en comprobar si viene otra pulsación).",
                )
            }
            if (disparador?.esMovimiento == true) {
                TextoSecundario(
                    "Funciona solo con la pantalla encendida (también en la pantalla de bloqueo). Si salta sin " +
                        "querer o no lo reconoce, cambia la sensibilidad y pruébalo en Ajustes › Agitar y toques atrás.",
                )
            }
            if (b.tipo == TipoDisparador.NUDILLO) {
                TextoSecundario(
                    "Dos golpes secos y seguidos, en cualquier app (en vertical y con el móvil desbloqueado). La app que " +
                        "tengas abierta también nota los golpes: dalos donde no haya botones.",
                )
            }
            if (b.tipo == TipoDisparador.DOS_DEDOS || b.tipo == TipoDisparador.TRES_DEDOS) {
                TextoSecundario(
                    "En la pantalla de inicio de Catapult, desde cualquier sitio. En las demás apps, empezando en el borde de " +
                        "arriba, sobre la hora (con «Paneles de Catapult en todas las apps» encendido).",
                )
            }
            if (b.tipo == TipoDisparador.DOS_DEDOS) {
                TextoSecundario("En la pantalla de inicio, sustituye a lo que tengas en «Dos dedos hacia abajo».")
            }
            if (b.tipo == TipoDisparador.TRES_DEDOS) {
                TextoSecundario(
                    "Ojo: HyperOS usa bajar tres dedos para la captura de pantalla. Si salta también, quítaselo en " +
                        "los Ajustes del móvil, en los atajos de gestos.",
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
            EditorPasos(b.pasos)
            TarjetaRequisitos(Permisos.requisitos(null, b.pasos, avisos = false))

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
                        b.pasos.queFalta() != null -> b.pasos.queFalta()
                        conflicto != null -> "Esa combinación ya la usa «${conflicto.nombre}». Cambia una de las dos."
                        else -> null
                    }
                    if (error == null) {
                        val mapeo = b.aMapeo()
                        alcance.launch {
                            app.repo.guardar(mapeo)
                            refrescarLanzadores(app)
                            alCerrar()
                        }
                    }
                }) { Text("Guardar") }
            }
        }
    }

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
                        refrescarLanzadores(app)
                        alCerrar()
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } },
        )
    }
}

/** Actualiza widgets y Ajustes rápidos tras guardar o borrar (sigue aunque se cierre la pantalla). */
private fun refrescarLanzadores(app: AtajosApp) {
    app.alcance.launch {
        WidgetAtajo.actualizarTodos(app)
        TileAtajo.refrescar(app)
    }
}
