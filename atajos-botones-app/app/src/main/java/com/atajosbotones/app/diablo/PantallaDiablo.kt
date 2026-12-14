package com.atajosbotones.app.diablo

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon as IconoCompose
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.R
import com.atajosbotones.app.ui.DialogoOpciones
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** Icono 😈 del menú lateral: los mismos trazos que `res/drawable/ic_diablo.xml`. */
val IconoDiablo: ImageVector by lazy {
    ImageVector.Builder("Diablo", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes("M5.6,9.2 C4,7.5 3.6,4.8 4.2,2.6 C5.3,4.6 7,6 9,6.6 Z M18.4,9.2 C20,7.5 20.4,4.8 19.8,2.6 C18.7,4.6 17,6 15,6.6 Z"),
            fill = SolidColor(Color.Black),
        )
        .addPath(
            addPathNodes(
                "M4,14 a8,8 0 1,0 16,0 a8,8 0 1,0 -16,0 Z M7.6,11.6 L10.8,13 L10.4,14.6 C9.2,14.8 8,14.2 7.6,11.6 Z " +
                    "M16.4,11.6 L13.2,13 L13.6,14.6 C14.8,14.8 16,14.2 16.4,11.6 Z " +
                    "M7.4,16.2 C9.5,17.4 14.5,17.4 16.6,16.2 C15.6,19.4 8.4,19.4 7.4,16.2 Z",
            ),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black),
        )
        .build()
}

private data class AppInstalada(val nombre: String, val paquete: String)

@Composable
fun PantallaDiablo() {
    val contexto = LocalContext.current
    val alVolver = rememberAlVolver()
    val e by ModoDiablo.estado.collectAsStateWithLifecycle()

    // Se relee el estado de Shizuku al volver a la app y cuando Shizuku avisa (arranca, concede…).
    var cambiosShizuku by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val alRecibir = Shizuku.OnBinderReceivedListener { cambiosShizuku++ }
        val alMorir = Shizuku.OnBinderDeadListener { cambiosShizuku++ }
        val alResponder = Shizuku.OnRequestPermissionResultListener { _, _ -> cambiosShizuku++ }
        Shizuku.addBinderReceivedListenerSticky(alRecibir)
        Shizuku.addBinderDeadListener(alMorir)
        Shizuku.addRequestPermissionResultListener(alResponder)
        onDispose {
            Shizuku.removeBinderReceivedListener(alRecibir)
            Shizuku.removeBinderDeadListener(alMorir)
            Shizuku.removeRequestPermissionResultListener(alResponder)
        }
    }
    val shizuku = remember(alVolver, cambiosShizuku) { Consola.estado(contexto) }

    var excepciones by remember { mutableStateOf(ModoDiablo.excepciones(contexto)) }
    var juegosAuto by remember { mutableStateOf(ModoDiablo.juegosAuto(contexto)) }
    // Qué lista se está ampliando con el diálogo de apps: null = ninguna.
    var elegirPara by remember { mutableStateOf<String?>(null) }
    var ajustes by remember { mutableStateOf(AjustesJuegos.todos(contexto)) }
    // App cuyos ajustes se están editando: null = ninguna.
    var editandoAjuste by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("#ModoDiablo", destacada = e.activo) {
            if (e.activo) {
                Text("😈 Encendido para ${e.nombreJuego ?: e.juego ?: "el juego"}")
                TextoSecundario("${e.frenadas} apps cerradas y sin permiso para funcionar en segundo plano.")
                Button(onClick = { ModoDiablo.alternar(contexto) }, enabled = !e.trabajando) {
                    Text(if (e.trabajando) "Un momento…" else "Apagar")
                }
            } else {
                TextoSecundario(
                    "Abre un juego, baja el centro de control y toca 😈 #ModoDiablo. Catapult cierra todas las " +
                        "demás apps y no las deja funcionar en segundo plano, para que el juego tenga el " +
                        "procesador, la memoria y la red para él solo. WhatsApp, las llamadas y los SMS siguen " +
                        "llegando. Otro toque lo deja todo como estaba.",
                )
                if (Build.VERSION.SDK_INT >= 33) {
                    OutlinedButton(onClick = {
                        val sbm = contexto.getSystemService(StatusBarManager::class.java)
                        sbm.requestAddTileService(
                            ComponentName(contexto, MosaicoDiablo::class.java),
                            contexto.getString(R.string.diablo_nombre),
                            Icon.createWithResource(contexto, R.drawable.ic_diablo),
                            contexto.mainExecutor,
                        ) { r ->
                            if (r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                                Toast.makeText(contexto, "Ya está en el centro de control", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text("Añadir 😈 al centro de control") }
                } else {
                    TextoSecundario("Para añadir el botón: edita el centro de control y arrastra «#ModoDiablo».")
                }
            }
        }

        ModoDiablo.registro(contexto)?.let { r ->
            var verRegistro by remember { mutableStateOf(false) }
            Tarjeta("Último encendido") {
                TextoSecundario(
                    "Si un juego falla con el modo puesto, aquí está lo que se tocó: añade la app sospechosa a " +
                        "«Apps que no se tocan».",
                )
                if (verRegistro) Text(r, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { verRegistro = !verRegistro }) { Text(if (verRegistro) "Ocultar" else "Ver qué se tocó") }
            }
        }

        Tarjeta("Shizuku", destacada = shizuku != Consola.Estado.LISTO) {
            when (shizuku) {
                Consola.Estado.NO_INSTALADO -> {
                    TextoSecundario(
                        "Android no deja a una app cerrar otras. Shizuku (gratis, en Play Store) le presta a " +
                            "Catapult los permisos de la depuración USB para hacerlo, sin root.",
                    )
                    Button(onClick = { Consola.abrirShizuku(contexto) }) { Text("Instalar Shizuku") }
                }
                Consola.Estado.PARADO -> {
                    TextoSecundario(
                        "Shizuku está instalado pero parado. Ábrelo y pulsa «Iniciar» en el apartado de " +
                            "depuración inalámbrica (la primera vez pide emparejar con un código). Hay que " +
                            "repetirlo después de cada reinicio del móvil.",
                    )
                    Button(onClick = { Consola.abrirShizuku(contexto) }) { Text("Abrir Shizuku") }
                }
                Consola.Estado.SIN_PERMISO -> {
                    TextoSecundario("Shizuku está en marcha. Falta que deje a Catapult usarlo.")
                    Button(onClick = { Consola.pedirPermiso() }) { Text("Dar permiso a Catapult") }
                }
                Consola.Estado.LISTO -> Text("✔ Listo")
            }
        }

        Tarjeta("Al encender") {
            Opcion(
                "Cerrar las apps que están abiertas",
                "Si no, solo se les quita el segundo plano y se quedan quietas en memoria.",
                ModoDiablo.K_FORZAR,
            )
            Opcion(
                "Modo de juego «rendimiento» de Android",
                "Solo si el móvil lo admite. En HyperOS puede chocar con su propio gestor de juegos: si el juego " +
                    "va peor con esto encendido, déjalo apagado.",
                ModoDiablo.K_RENDIMIENTO,
                porDefecto = false,
            )
            Opcion(
                "Borrar las tarjetas de la multitarea",
                "Solo queda la del juego, como si las deslizaras fuera a mano.",
                ModoDiablo.K_TARJETAS,
            )
            Opcion(
                "Quitar el ahorro de batería",
                "Si estaba puesto, vuelve al apagar el modo.",
                ModoDiablo.K_QUITAR_AHORRO,
            )
        }

        Tarjeta("Ajustes por juego") {
            TextoSecundario(
                "El modo de juego de Android para cada juego o app: resolución y fps, a mano (lo mismo que se " +
                    "hacía por ADB). Android lo recuerda aunque se pare Shizuku o reinicies; aun así Catapult lo " +
                    "vuelve a poner al arrancar Shizuku y al apagar el #ModoDiablo, por si algo lo borra.",
            )
            if (!AjustesJuegos.disponible) TextoSecundario("⚠ Necesita Android 13 o superior.")
            ajustes.values.sortedBy { ModoDiablo.nombreDe(contexto, it.paquete).lowercase() }.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { editandoAjuste = a.paquete },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ModoDiablo.nombreDe(contexto, a.paquete))
                        TextoSecundario(describirAjuste(a))
                    }
                    IconoCompose(Icons.Filled.Edit, contentDescription = "Editar")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { elegirPara = ELEGIR_AJUSTE }) { Text("Añadir juego o app") }
                if (ajustes.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        Thread { AjustesJuegos.reaplicarTodos(contexto) }.start()
                        Toast.makeText(contexto, "Vueltos a poner", Toast.LENGTH_SHORT).show()
                    }) { Text("Volver a aplicar") }
                }
            }
        }

        Tarjeta("Encender solo") {
            TextoSecundario(
                "Al abrir uno de estos juegos el modo se enciende solo a los 20 segundos (para no cortarle la carga " +
                    "ni el inicio de sesión), con Shizuku en marcha, y se apaga solo si " +
                    "pasas 30 segundos fuera del juego. Bajar el centro de control no cuenta como salir.",
            )
            juegosAuto.sortedBy { ModoDiablo.nombreDe(contexto, it).lowercase() }.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ModoDiablo.nombreDe(contexto, p), Modifier.weight(1f))
                    IconButton(onClick = {
                        juegosAuto = juegosAuto - p
                        ModoDiablo.guardarJuegosAuto(contexto, juegosAuto)
                    }) { IconoCompose(Icons.Filled.Delete, contentDescription = "Quitar") }
                }
            }
            OutlinedButton(onClick = { elegirPara = ModoDiablo.K_JUEGOS_AUTO }) { Text("Añadir juego") }
        }

        Tarjeta("Apps que no se tocan") {
            TextoSecundario(
                "Siempre: el juego, Catapult, WhatsApp, Teléfono, Mensajes, el teclado, la pantalla de inicio, " +
                    "Google Play, Play Juegos, WebView, ARCore y Google Fit (los usan los juegos, Pokémon GO incluido), " +
                    "los servicios de Google (traen los avisos " +
                    "de WhatsApp), Shizuku, Reloj y Calendario " +
                    "(alarmas y recordatorios) y las apps del sistema. Las demás (Telegram, Instagram…) no " +
                    "avisarán hasta que apagues el modo o las abras.",
            )
            excepciones.sortedBy { ModoDiablo.nombreDe(contexto, it).lowercase() }.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ModoDiablo.nombreDe(contexto, p), Modifier.weight(1f))
                    IconButton(onClick = {
                        excepciones = excepciones - p
                        ModoDiablo.guardarExcepciones(contexto, excepciones)
                    }) { IconoCompose(Icons.Filled.Delete, contentDescription = "Quitar") }
                }
            }
            OutlinedButton(onClick = { elegirPara = ModoDiablo.K_EXCEPCIONES }) { Text("Añadir app") }
        }
    }

    val lista = elegirPara
    if (lista != null) {
        val esJuego = lista == ModoDiablo.K_JUEGOS_AUTO
        val esAjuste = lista == ELEGIR_AJUSTE
        var apps by remember(lista) { mutableStateOf<List<AppInstalada>>(emptyList()) }
        LaunchedEffect(lista) {
            apps = withContext(Dispatchers.IO) {
                val pm = contexto.packageManager
                val fijas = ModoDiablo.protegidasFijas(contexto)
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .map { AppInstalada(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                    .filter {
                        when {
                            esAjuste -> it.paquete !in ajustes && it.paquete != contexto.packageName
                            esJuego -> it.paquete !in juegosAuto && it.paquete != contexto.packageName
                            else -> it.paquete !in fijas && it.paquete !in excepciones
                        }
                    }
                    .distinctBy { it.paquete }
                    .sortedBy { it.nombre.lowercase() }
            }
        }
        DialogoOpciones(
            titulo = when {
                esAjuste -> "Ajustes para…"
                esJuego -> "Encender con este juego"
                else -> "No tocar esta app"
            },
            opciones = apps,
            texto = { it.nombre },
            alElegir = { a ->
                if (esAjuste) {
                    editandoAjuste = a.paquete
                } else if (esJuego) {
                    juegosAuto = juegosAuto + a.paquete
                    ModoDiablo.guardarJuegosAuto(contexto, juegosAuto)
                } else {
                    excepciones = excepciones + a.paquete
                    ModoDiablo.guardarExcepciones(contexto, excepciones)
                }
                elegirPara = null
            },
            alCerrar = { elegirPara = null },
        )
    }

    editandoAjuste?.let { paquete ->
        EditorAjusteJuego(
            paquete = paquete,
            guardado = ajustes[paquete],
            alCerrar = {
                editandoAjuste = null
                ajustes = AjustesJuegos.todos(contexto)
            },
        )
    }
}

@Composable
private fun Opcion(titulo: String, explicacion: String, clave: String, porDefecto: Boolean = true) {
    val contexto = LocalContext.current
    var activa by remember { mutableStateOf(ModoDiablo.opcion(contexto, clave, porDefecto)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo)
            TextoSecundario(explicacion)
        }
        Switch(checked = activa, onCheckedChange = {
            activa = it
            ModoDiablo.guardarOpcion(contexto, clave, it)
        })
    }
}

private const val ELEGIR_AJUSTE = "ajustes_juego"

private fun describirAjuste(a: AjustesJuegos.Ajuste): String = buildString {
    append(a.modo.texto)
    if (a.modo != AjustesJuegos.ModoJuego.ESTANDAR) {
        append(" · resolución ${a.resolucion} %")
        append(if (a.fps > 0) " · ${a.fps} fps" else " · fps sin límite")
    }
}

/** Editor a mano del modo de juego de una app: modo, resolución y fps, con lo que tiene ahora a la vista. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorAjusteJuego(paquete: String, guardado: AjustesJuegos.Ajuste?, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var modo by remember { mutableStateOf(guardado?.modo ?: AjustesJuegos.ModoJuego.PERSONALIZADO) }
    var resolucion by remember { mutableFloatStateOf((guardado?.resolucion ?: 60).toFloat()) }
    var fps by remember { mutableIntStateOf(guardado?.fps ?: 30) }
    var actual by remember { mutableStateOf<String?>(null) }
    var trabajando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun hacer(accion: () -> String?) {
        if (trabajando) return
        trabajando = true
        ambito.launch {
            val fallo = withContext(Dispatchers.IO) { runCatching(accion).getOrElse { it.message ?: "Error" } }
            trabajando = false
            error = fallo
            if (fallo == null) {
                Toast.makeText(contexto, "Aplicado", Toast.LENGTH_SHORT).show()
                alCerrar()
            }
        }
    }

    fun leer() {
        ambito.launch {
            val texto = withContext(Dispatchers.IO) { AjustesJuegos.leerActual(contexto, paquete) }
            actual = texto
            // Si se entiende lo que tiene puesto (p. ej. lo que se hizo por ADB), se rellena el editor con ello.
            if (guardado == null) {
                AjustesJuegos.interpretar(paquete, texto)?.let {
                    modo = it.modo
                    resolucion = it.resolucion.toFloat()
                    fps = it.fps
                }
            }
        }
    }
    LaunchedEffect(paquete) { leer() }

    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(ModoDiablo.nombreDe(contexto, paquete)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Modo", style = MaterialTheme.typography.labelLarge)
                AjustesJuegos.ModoJuego.entries.forEach { m ->
                    Row(Modifier.fillMaxWidth().clickable { modo = m }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = modo == m, onClick = { modo = m })
                        Column {
                            Text(m.texto)
                            TextoSecundario(m.explicacion)
                        }
                    }
                }
                if (modo != AjustesJuegos.ModoJuego.ESTANDAR) {
                    Text("Resolución: ${resolucion.toInt()} %", style = MaterialTheme.typography.labelLarge)
                    Slider(value = resolucion, onValueChange = { resolucion = it }, valueRange = 30f..100f, steps = 13)
                    TextoSecundario("Menos resolución = más fluido y menos calor, pero se ve más borroso.")
                    Text("Límite de fps", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AjustesJuegos.FPS.forEach { f ->
                            FilterChip(
                                selected = fps == f,
                                onClick = { fps = f },
                                label = { Text(if (f == 0) "Sin límite" else "$f") },
                            )
                        }
                    }
                    TextoSecundario("Un límite fijo (30 o 45) suele ir más estable que dejarlo libre en un móvil modesto.")
                }
                error?.let {
                    Text("No se ha podido aplicar:", color = MaterialTheme.colorScheme.error)
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Text("Lo que tiene puesto ahora", style = MaterialTheme.typography.labelLarge)
                Text(actual ?: "Leyendo…", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { leer() }) { Text("Volver a leer") }
            }
        },
        confirmButton = {
            TextButton(enabled = !trabajando, onClick = {
                val a = AjustesJuegos.Ajuste(paquete, modo, (resolucion / 5).toInt() * 5, fps)
                hacer { AjustesJuegos.aplicar(contexto, a) }
            }) { Text("Aplicar") }
        },
        dismissButton = {
            Row {
                if (guardado != null) {
                    TextButton(enabled = !trabajando, onClick = { hacer { AjustesJuegos.quitar(contexto, paquete) } }) {
                        Text("Quitar")
                    }
                }
                TextButton(onClick = alCerrar) { Text("Cancelar") }
            }
        },
    )
}
