package com.atajosbotones.app.led

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.shh.logica.Agenda
import com.atajosbotones.app.shh.logica.Coincidencia
import com.atajosbotones.app.shh.logica.ContactoAgenda
import com.atajosbotones.app.shh.logica.Permisos
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo que se está editando en un diálogo. */
private sealed interface Dialogo {
    data object Contactos : Dialogo
    data object Apps : Dialogo
    /** Elegir color para una regla nueva o existente. */
    data class ElegirColor(val regla: ReglaLed) : Dialogo
}

private data class AppInstalada(val nombre: String, val paquete: String)

@Composable
fun PantallaLed() {
    val contexto = LocalContext.current
    val prefs = remember { Led.prefs(contexto) }
    val a by prefs.datos.collectAsStateWithLifecycle(initialValue = Led.ajustes)
    val ambito = rememberCoroutineScope()
    val alVolver = rememberAlVolver()
    var dialogo by remember { mutableStateOf<Dialogo?>(null) }

    val acceso = remember(alVolver) { Permisos.accesoNotificaciones(contexto) }
    val puedeEscribir = remember(alVolver) { Led.puedeEscribirAjustes(contexto) }
    var contactosConcedido by remember(alVolver) { mutableStateOf(Permisos.contactos(contexto)) }
    val pedirContactos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        contactosConcedido = it
        if (it) dialogo = Dialogo.Contactos
    }

    fun guardarReglas(reglas: List<ReglaLed>) {
        ambito.launch {
            prefs.guardarReglas(reglas)
            Led.refrescar(contexto, a.copy(reglas = reglas))
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TarjetaTrasero(a, puedeEscribir, prefs, alVolver)

        Tarjeta("LED de colores") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Usar colores propios", Modifier.weight(1f))
                Switch(
                    checked = a.activo,
                    onCheckedChange = { si ->
                        ambito.launch {
                            prefs.activar(si)
                            Led.refrescar(contexto, a.copy(activo = si))
                        }
                    },
                )
            }
            TextoSecundario(
                "Elige un color para las notificaciones de un contacto o de una app. Cuando llegue una, " +
                    "Catapult pone a su lado una notificación sin sonido que pide el LED de ese color.",
            )
            if (!acceso) {
                Text("Falta el acceso a las notificaciones (el mismo que usa Shh).", color = MaterialTheme.colorScheme.error)
                Button(onClick = { Permisos.abrir(contexto, Permisos.intentsAccesoNotificaciones(contexto)) }) {
                    Text("Dar acceso")
                }
            }
        }

        Tarjeta("Colores") {
            if (a.reglas.isEmpty()) TextoSecundario("Todavía no hay ninguno.")
            a.reglas.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clickable { dialogo = Dialogo.ElegirColor(r) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Circulo(r.color, 28)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.nombre, style = MaterialTheme.typography.bodyLarge)
                        TextoSecundario(
                            (if (r.tipo == TipoRegla.CONTACTO) "Contacto" else "App") + " · " + Led.hex(r.color),
                        )
                    }
                    IconButton(onClick = { guardarReglas(a.reglas.filter { it.id != r.id }) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Quitar")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    if (contactosConcedido) dialogo = Dialogo.Contactos
                    else pedirContactos.launch(Manifest.permission.READ_CONTACTS)
                }) { Text("Añadir contacto") }
                OutlinedButton(onClick = { dialogo = Dialogo.Apps }) { Text("Añadir app") }
            }
            TextoSecundario("Si una notificación encaja con un contacto y con una app, manda el contacto.")
        }

        TarjetaCarga(a, puedeEscribir, prefs)

        Tarjeta("A tener en cuenta") {
            TextoSecundario("• El LED solo se enciende con la pantalla apagada.")
            TextoSecundario(
                "• HyperOS no hace caso del color de cada app: Catapult cambia su color de notificaciones justo " +
                    "antes de cada aviso con regla y luego vuelve al de «Color de los demás avisos».",
            )
            TextoSecundario(
                "• Mientras carga en «Solo notificaciones», solo se encienden los avisos con color propio.",
            )
            TextoSecundario(
                "• El LED trasero tiene que estar en «Solo notificaciones» o «Notificaciones y carga» (arriba), " +
                    "o la «luz de notificación» activada en los ajustes del móvil.",
            )
            TextoSecundario(
                "• Cada color crea un canal de notificaciones («LED de colores» en los ajustes de Catapult); " +
                    "si silencias uno, ese color deja de encenderse.",
            )
        }
    }

    when (val d = dialogo) {
        Dialogo.Contactos -> DialogoContactos(
            alElegir = { c ->
                dialogo = Dialogo.ElegirColor(
                    ReglaLed(System.currentTimeMillis(), TipoRegla.CONTACTO, c.nombre, numeros = c.numeros, color = 0xFF00FF66.toInt()),
                )
            },
            alCerrar = { dialogo = null },
        )
        Dialogo.Apps -> DialogoApps(
            alElegir = { app ->
                dialogo = Dialogo.ElegirColor(
                    ReglaLed(System.currentTimeMillis(), TipoRegla.APP, app.nombre, paquete = app.paquete, color = 0xFF2979FF.toInt()),
                )
            },
            alCerrar = { dialogo = null },
        )
        is Dialogo.ElegirColor -> DialogoColor(
            titulo = d.regla.nombre,
            inicial = d.regla.color,
            alGuardar = { color ->
                val nueva = d.regla.copy(color = color)
                val existe = a.reglas.any { it.id == nueva.id }
                guardarReglas(if (existe) a.reglas.map { if (it.id == nueva.id) nueva else it } else a.reglas + nueva)
                dialogo = null
            },
            alCerrar = { dialogo = null },
        )
        null -> Unit
    }
}

@Composable
private fun TarjetaTrasero(a: AjustesLed, puedeEscribir: Boolean, prefs: LedPrefs, alVolver: Int) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var resultado by remember { mutableStateOf<String?>(null) }
    // Se vuelve a leer al volver a la pantalla y tras cada cambio.
    var lecturas by remember { mutableIntStateOf(0) }
    val actual = remember(alVolver, lecturas) { Led.leerTrasero(contexto) }
    var elegirColor by remember { mutableStateOf(false) }

    Tarjeta("LED trasero") {
        TextoSecundario(
            "El interruptor de los ajustes del móvil solo deja el LED apagado o encendido. HyperOS enciende la " +
                "luz de carga siempre que el LED está activo, así que en «Solo notificaciones» Catapult lo apaga " +
                "mientras carga y lo enciende solo para los avisos con color propio.",
        )
        if (!puedeEscribir) {
            Text("Falta el permiso especial que se da por ADB:", color = MaterialTheme.colorScheme.error)
            Text(
                "adb shell pm grant ${contexto.packageName} android.permission.WRITE_SECURE_SETTINGS",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        ModoTrasero.entries.forEach { m ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = puedeEscribir) {
                    ambito.launch {
                        prefs.guardarModoTrasero(m)
                        resultado = if (Led.ponerTrasero(contexto, m)) null else "Android no ha dejado cambiarlo."
                        lecturas++
                    }
                }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = (a.modoTrasero ?: actual) == m, onClick = null, enabled = puedeEscribir)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.etiqueta, style = MaterialTheme.typography.bodyLarge)
                    TextoSecundario(m.descripcion)
                }
            }
        }
        TextoSecundario(
            when (actual) {
                null -> "No se puede leer el valor actual (puede que este móvil no tenga este ajuste)."
                else -> "Ahora mismo, ${Led.CLAVE_TRASERO} = ${actual.valor}" +
                    (if (actual == ModoTrasero.APAGADO && a.modoTrasero == ModoTrasero.NOTIFICACIONES) " (apagado porque está cargando)." else ".")
            },
        )
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mantener este modo", Modifier.weight(1f))
            Switch(
                checked = a.mantenerTrasero,
                enabled = puedeEscribir && a.modoTrasero != null,
                onCheckedChange = { si ->
                    ambito.launch {
                        prefs.mantenerTrasero(si)
                        Led.reponerTrasero(contexto, a.copy(mantenerTrasero = si))
                        lecturas++
                    }
                },
            )
        }
        TextoSecundario(
            "Si tocas el interruptor del LED en los ajustes del móvil o HyperOS lo cambia (por ejemplo tras una " +
                "actualización), Catapult vuelve a dejarlo en el modo elegido. Para apagarlo de verdad, elige " +
                "«Apagado» aquí.",
        )
        HorizontalDivider()
        val colorSistema = remember(alVolver, lecturas) { Led.leerColorTrasero(contexto) }
        val colorBase = a.colorBase ?: colorSistema
        Row(
            Modifier.fillMaxWidth().clickable(enabled = puedeEscribir) { elegirColor = true }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (colorBase != null) Circulo(colorBase, 28)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Color de los demás avisos", style = MaterialTheme.typography.bodyLarge)
                TextoSecundario(
                    (colorBase?.let { Led.hex(it) + " · " } ?: "") +
                        "HyperOS usa un único color para las notificaciones de todas las apps. Las de los contactos " +
                        "y apps de «Colores» (abajo) se ven con el suyo.",
                )
            }
        }
        resultado?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }

    if (elegirColor) {
        DialogoColor(
            titulo = "Demás avisos",
            inicial = a.colorBase ?: Led.leerColorTrasero(contexto) ?: 0xFF00FF0A.toInt(),
            alGuardar = { color ->
                ambito.launch {
                    prefs.guardarColorBase(color)
                    resultado = if (Led.ponerColorTrasero(contexto, color)) null else "Android no ha dejado cambiar el color."
                    lecturas++
                }
                elegirColor = false
            },
            alCerrar = { elegirColor = false },
        )
    }
}

@Composable
private fun TarjetaCarga(a: AjustesLed, puedeEscribir: Boolean, prefs: LedPrefs) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    val actual = a.ajuste
    var tabla by remember(actual) { mutableStateOf(actual?.tabla ?: TablaAjuste.SECURE) }
    var clave by remember(actual) { mutableStateOf(actual?.clave.orEmpty()) }
    var encendido by remember(actual) { mutableStateOf(actual?.valorEncendido ?: "1") }
    var apagado by remember(actual) { mutableStateOf(actual?.valorApagado ?: "0") }
    var resultado by remember { mutableStateOf<String?>(null) }
    val borrador = AjusteSistema(tabla, clave.trim(), encendido.trim(), apagado.trim())

    Tarjeta("Apagar el LED al cargar") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Apagarlo mientras el móvil carga", Modifier.weight(1f))
            Switch(
                checked = a.apagarAlCargar,
                enabled = actual != null,
                onCheckedChange = { si ->
                    ambito.launch {
                        prefs.apagarAlCargar(si)
                        Led.aplicarCarga(contexto, a.copy(apagarAlCargar = si))
                    }
                },
            )
        }
        TextoSecundario(
            "En el Redmi 17 5G no hace falta: usa «Solo notificaciones» en «LED trasero», arriba. Esto es para " +
                "otros móviles. HyperOS no deja separar la luz de carga de la de notificaciones. Si se conoce el ajuste interno " +
                "que enciende el LED, Catapult lo apaga al enchufar y lo vuelve a encender al desenchufar " +
                "(mientras carga tampoco habrá luz de notificaciones).",
        )
        if (!puedeEscribir) {
            Text("Falta el permiso especial que se da por ADB:", color = MaterialTheme.colorScheme.error)
            Text(
                "adb shell pm grant ${contexto.packageName} android.permission.WRITE_SECURE_SETTINGS",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        HorizontalDivider()
        Text("Ajuste del sistema", style = MaterialTheme.typography.titleSmall)
        TextoSecundario(
            "Se averigua comparando los ajustes con el LED apagado y encendido (pasos por ADB en las notas del " +
                "proyecto). Pon aquí la tabla, el nombre y los dos valores que salgan.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TablaAjuste.entries.forEach { t ->
                if (t == tabla) Button(onClick = {}) { Text(t.etiqueta) }
                else OutlinedButton(onClick = { tabla = t }) { Text(t.etiqueta) }
            }
        }
        if (tabla == TablaAjuste.SYSTEM) {
            Text(
                "Android no deja a ninguna app cambiar ajustes ocultos de «system», ni con el permiso de ADB. " +
                    "Si el del LED está ahí, solo se podrá cambiar a mano por ADB.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedTextField(clave, { clave = it }, label = { Text("Nombre del ajuste") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(encendido, { encendido = it }, label = { Text("Valor encendido") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(apagado, { apagado = it }, label = { Text("Valor apagado") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = borrador.clave.isNotEmpty(),
                onClick = {
                    ambito.launch {
                        prefs.guardarAjuste(borrador)
                        resultado = "Guardado."
                    }
                },
            ) { Text("Guardar") }
            if (actual != null) TextButton(onClick = {
                ambito.launch {
                    prefs.guardarAjuste(null)
                    prefs.apagarAlCargar(false)
                    resultado = "Ajuste borrado."
                }
            }) { Text("Borrar") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = borrador.clave.isNotEmpty(), onClick = {
                resultado = if (Led.escribir(contexto, borrador, borrador.valorApagado)) "Escrito «${borrador.valorApagado}»." else "Android no ha dejado cambiarlo."
            }) { Text("Apagar ahora") }
            OutlinedButton(enabled = borrador.clave.isNotEmpty(), onClick = {
                resultado = if (Led.escribir(contexto, borrador, borrador.valorEncendido)) "Escrito «${borrador.valorEncendido}»." else "Android no ha dejado cambiarlo."
            }) { Text("Encender ahora") }
        }
        TextButton(enabled = borrador.clave.isNotEmpty(), onClick = {
            resultado = Led.leer(contexto, borrador.tabla, borrador.clave)?.let { "Valor actual: «$it»." }
                ?: "No existe o Android no deja leerlo (desde Android 12 muchos ajustes ocultos no se pueden leer)."
        }) { Text("Ver valor actual") }
        resultado?.let { TextoSecundario(it) }
    }
}

@Composable
private fun Circulo(color: Int, tam: Int) {
    Box(
        Modifier.size(tam.dp).clip(CircleShape).background(Color(Led.opaco(color)))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}

/** Colores rápidos (el LED es RGB: cualquier otro se elige con las barras). */
private val PREDEFINIDOS = listOf(
    0xFFFF0000, 0xFFFF6D00, 0xFFFFD600, 0xFF00E676, 0xFF00E5FF,
    0xFF2979FF, 0xFF651FFF, 0xFFD500F9, 0xFFFF4081, 0xFFFFFFFF,
).map { it.toInt() }

@Composable
private fun DialogoColor(titulo: String, inicial: Int, alGuardar: (Int) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(Led.opaco(inicial), it) } }
    var tono by remember { mutableFloatStateOf(hsv[0]) }
    var saturacion by remember { mutableFloatStateOf(hsv[1]) }
    // Brillo mínimo 0,15: con 0 el color es negro y el LED no se encendería.
    var brillo by remember { mutableFloatStateOf(hsv[2].coerceAtLeast(0.15f)) }
    val color = android.graphics.Color.HSVToColor(floatArrayOf(tono, saturacion, brillo))
    var texto by remember { mutableStateOf(Led.hex(color)) }
    var aviso by remember { mutableStateOf<String?>(null) }

    fun ponerColor(c: Int) {
        val v = FloatArray(3)
        android.graphics.Color.colorToHSV(Led.opaco(c), v)
        tono = v[0]
        saturacion = v[1]
        brillo = v[2].coerceAtLeast(0.15f)
        texto = Led.hex(c)
    }

    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Circulo(color, 56)
                    Spacer(Modifier.width(16.dp))
                    OutlinedTextField(
                        value = texto,
                        onValueChange = { t ->
                            texto = t
                            val limpio = t.trim().removePrefix("#")
                            if (limpio.length == 6) limpio.toIntOrNull(16)?.let { c ->
                                val v = FloatArray(3)
                                android.graphics.Color.colorToHSV(Led.opaco(c), v)
                                tono = v[0]; saturacion = v[1]; brillo = v[2].coerceAtLeast(0.15f)
                            }
                        },
                        label = { Text("Código") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                // Muestras rápidas en dos filas.
                PREDEFINIDOS.chunked(5).forEach { fila ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fila.forEach { c -> Box(Modifier.clickable { ponerColor(c) }) { Circulo(c, 32) } }
                    }
                }
                Text("Tono")
                Box(
                    Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(
                        Brush.horizontalGradient(
                            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                        ),
                    ),
                )
                Slider(tono, { tono = it; texto = Led.hex(android.graphics.Color.HSVToColor(floatArrayOf(it, saturacion, brillo))) }, valueRange = 0f..360f)
                Text("Saturación")
                Slider(saturacion, { saturacion = it; texto = Led.hex(android.graphics.Color.HSVToColor(floatArrayOf(tono, it, brillo))) })
                Text("Intensidad")
                Slider(brillo, { brillo = it; texto = Led.hex(android.graphics.Color.HSVToColor(floatArrayOf(tono, saturacion, it))) }, valueRange = 0.15f..1f)
                TextButton(onClick = {
                    aviso = if (Led.probar(contexto, color)) "El LED trasero se enciende así unos segundos (HyperOS lo muestra una vez por aviso)."
                    else "No se pudo: Catapult necesita permiso para notificaciones."
                }) { Text("Probar en el LED") }
                aviso?.let { TextoSecundario(it) }
            }
        },
        confirmButton = { Button(onClick = { alGuardar(color) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
    )
}

@Composable
private fun <T> DialogoLista(
    titulo: String,
    cargar: suspend () -> List<T>,
    nombre: (T) -> String,
    detalle: (T) -> String,
    clave: (T) -> String,
    alElegir: (T) -> Unit,
    alCerrar: () -> Unit,
) {
    var lista by remember { mutableStateOf<List<T>?>(null) }
    var busqueda by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { lista = withContext(Dispatchers.IO) { runCatching { cargar() }.getOrDefault(emptyList()) } }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(busqueda, { busqueda = it }, placeholder = { Text("Buscar") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val todos = lista
                if (todos == null) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val filtro = Coincidencia.normalizarNombre(busqueda)
                    val visibles = todos.filter { filtro.isEmpty() || Coincidencia.normalizarNombre(nombre(it)).contains(filtro) }
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(visibles, key = clave) { e ->
                            Column(Modifier.fillMaxWidth().clickable { alElegir(e) }.padding(vertical = 10.dp)) {
                                Text(nombre(e))
                                detalle(e).takeIf { it.isNotEmpty() }?.let { TextoSecundario(it) }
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
private fun DialogoContactos(alElegir: (ContactoAgenda) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    DialogoLista(
        titulo = "Elegir contacto",
        cargar = { Agenda.leer(contexto) },
        nombre = { it.nombre },
        detalle = { it.numeros.joinToString(" · ") },
        clave = { it.clave },
        alElegir = alElegir,
        alCerrar = alCerrar,
    )
}

@Composable
private fun DialogoApps(alElegir: (AppInstalada) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    DialogoLista(
        titulo = "Elegir app",
        cargar = {
            val pm = contexto.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { AppInstalada(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                .filter { it.paquete != contexto.packageName }
                .distinctBy { it.paquete }
                .sortedBy { it.nombre.lowercase() }
        },
        nombre = { it.nombre },
        detalle = { "" },
        clave = { it.paquete },
        alElegir = alElegir,
        alCerrar = alCerrar,
    )
}
