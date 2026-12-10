package com.atajosbotones.app.iconos

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.app
import com.atajosbotones.app.buscador.Catalogo
import com.atajosbotones.app.ui.DialogoOpciones
import com.atajosbotones.app.ui.TemaAtajos
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Editor de un icono personalizado. Se abre:
 * - al colocar el widget «Icono» (o al reconfigurarlo), con el id del widget;
 * - desde Catapult › Iconos, para crear uno nuevo o editar uno guardado (EXTRA_ICONO).
 */
class EditorIconoActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val conWidget = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        if (conWidget) {
            setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            // El widget lo ha pedido el propio editor («Añadir como widget») y el launcher abre igualmente
            // la configuración: se le asigna el icono que estaba esperando y listo.
            val pendiente = Iconos.pendienteReciente(this)
            if (pendiente != null && Iconos.porWidget(this, widgetId) == null && Iconos.obtener(this, pendiente) != null) {
                Iconos.asignarWidget(this, pendiente, widgetId)
                terminarWidget()
                return
            }
        }
        val existente = intent?.getStringExtra(Iconos.EXTRA_ICONO)?.let { Iconos.obtener(this, it) }
            ?: (if (conWidget) Iconos.porWidget(this, widgetId) else null)

        setContent {
            TemaAtajos {
                Editor(
                    inicial = existente ?: Icono(id = UUID.randomUUID().toString()),
                    nuevo = existente == null,
                    conWidget = conWidget,
                    alGuardarWidget = { id ->
                        Iconos.asignarWidget(this, id, widgetId)
                        terminarWidget()
                    },
                    alCerrar = { finish() },
                )
            }
        }
    }

    private fun terminarWidget() {
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    companion object {
        fun abrir(c: Context, iconoId: String? = null) {
            c.startActivity(Intent(c, EditorIconoActivity::class.java).apply {
                if (iconoId != null) putExtra(Iconos.EXTRA_ICONO, iconoId)
            })
        }
    }
}

private class AppElegible(val etiqueta: String, val cn: ComponentName)

private enum class DialogoEditor { APPS, ATAJOS, BORRAR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Editor(
    inicial: Icono,
    nuevo: Boolean,
    conWidget: Boolean,
    alGuardarWidget: (String) -> Unit,
    alCerrar: () -> Unit,
) {
    val c = LocalContext.current
    var icono by remember { mutableStateOf(inicial) }
    // Imagen de origen: la propia guardada, una recién elegida o la de por defecto (icono de la app).
    var origen by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(inicial.zoom) }
    var dx by remember { mutableFloatStateOf(inicial.desplX) }
    var dy by remember { mutableFloatStateOf(inicial.desplY) }
    var dialogo by remember { mutableStateOf<DialogoEditor?>(null) }

    LaunchedEffect(Unit) {
        origen = withContext(Dispatchers.IO) {
            (if (inicial.imagenPropia) Iconos.imagenOrigen(c, inicial.id) else null) ?: Iconos.imagenPorDefecto(c, inicial)
        }
        if (origen != null && inicial.imagenPropia && Iconos.imagenOrigen(c, inicial.id) == null) {
            icono = icono.copy(imagenPropia = false)
        }
    }

    val elegirImagen = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val b = Iconos.leerImagen(c, uri)
            if (b == null) {
                Toast.makeText(c, "No se ha podido abrir la imagen", Toast.LENGTH_SHORT).show()
            } else {
                origen = b
                icono = icono.copy(imagenPropia = true)
                zoom = 1f
                dx = 0f
                dy = 0f
            }
        }
    }

    fun cambiarDestino(n: Icono) {
        // Si el nombre era el de la app o atajo anterior (o estaba vacío), pasa a ser el del nuevo.
        val nombre = if (icono.nombre.isBlank() || icono.nombre == icono.destinoNombre) n.destinoNombre else icono.nombre
        icono = n.copy(nombre = nombre)
        if (!icono.imagenPropia) {
            origen = Iconos.imagenPorDefecto(c, icono)
            zoom = 1f
            dx = 0f
            dy = 0f
        }
    }

    fun actual() = icono.copy(zoom = zoom, desplX = dx, desplY = dy)

    /** Guarda el icono y sus imágenes; devuelve la imagen final o null si falta algo. */
    fun guardar(): Bitmap? {
        val i = actual()
        val o = origen ?: return null
        if (i.destino == Destino.NADA) {
            Toast.makeText(c, "Elige primero qué abre el icono", Toast.LENGTH_SHORT).show()
            return null
        }
        val acabada = Iconos.componer(o, i.forma, i.zoom, i.desplX, i.desplY)
        Iconos.guardarImagenes(c, i, if (i.imagenPropia) o else null, acabada)
        Iconos.guardar(c, i)
        WidgetIcono.actualizarIcono(c, i.id)
        Iconos.actualizarAcceso(c, i, acabada)
        return acabada
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (nuevo) "Nuevo icono" else "Editar icono") },
                navigationIcon = {
                    IconButton(onClick = alCerrar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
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
        ) {
            VistaPrevia(
                origen = origen,
                icono = icono,
                zoom = zoom,
                dx = dx,
                dy = dy,
                alMover = { z, x, y ->
                    zoom = z.coerceIn(0.3f, 6f)
                    dx = x.coerceIn(-1f, 1f)
                    dy = y.coerceIn(-1f, 1f)
                },
            )

            Tarjeta("Qué abre") {
                Text(
                    when (icono.destino) {
                        Destino.NADA -> "Todavía nada"
                        Destino.APP -> "La app «${icono.destinoNombre}»"
                        Destino.ATAJO -> "El atajo «${icono.destinoNombre}»"
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dialogo = DialogoEditor.APPS }) { Text("Una app") }
                    OutlinedButton(onClick = { dialogo = DialogoEditor.ATAJOS }) { Text("Un atajo") }
                }
            }

            Tarjeta("Imagen") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        elegirImagen.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Elegir de la galería") }
                    if (icono.imagenPropia) {
                        OutlinedButton(onClick = {
                            icono = icono.copy(imagenPropia = false)
                            origen = Iconos.imagenPorDefecto(c, icono)
                            zoom = 1f
                            dx = 0f
                            dy = 0f
                        }) { Text("Quitar") }
                    }
                }
                TextoSecundario("Pellizca y arrastra la vista previa para encuadrar la imagen.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tamaño", Modifier.width(72.dp))
                    Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 0.3f..6f, modifier = Modifier.weight(1f))
                }
                TextButton(onClick = {
                    zoom = 1f
                    dx = 0f
                    dy = 0f
                }) { Text("Centrar") }
                Text("Forma", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Forma.entries.forEach { f ->
                        FilterChip(
                            selected = icono.forma == f,
                            onClick = { icono = icono.copy(forma = f) },
                            label = { Text(f.titulo, maxLines = 1, fontSize = 12.sp) },
                        )
                    }
                }
            }

            Tarjeta("Nombre") {
                OutlinedTextField(
                    value = icono.nombre,
                    onValueChange = { icono = icono.copy(nombre = it) },
                    singleLine = true,
                    placeholder = { Text(icono.destinoNombre.ifBlank { "Nombre" }) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mostrar el nombre debajo (widget)", Modifier.weight(1f))
                    Switch(checked = icono.mostrarNombre, onCheckedChange = { icono = icono.copy(mostrarNombre = it) })
                }
                TextoSecundario("En los accesos directos el nombre lo pone siempre la pantalla de inicio.")
            }

            if (conWidget) {
                Button(
                    onClick = { if (guardar() != null) alGuardarWidget(icono.id) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Guardar") }
            } else {
                Tarjeta("Ponerlo en la pantalla de inicio") {
                    TextoSecundario(
                        "Widget: solo tu imagen, sin marcas de Catapult. No se puede meter en carpetas.\n" +
                            "Acceso directo: va como un icono más y se puede meter en carpetas. En Xiaomi hay que " +
                            "dar a Catapult el permiso «Accesos directos en la pantalla de inicio».",
                    )
                    Button(
                        onClick = {
                            if (guardar() == null) {
                                // Falta elegir qué abre; ya se ha avisado.
                            } else if (Iconos.fijarWidget(c, actual())) {
                                Toast.makeText(c, "Acepta en la pantalla de inicio para colocarlo", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(
                                    c,
                                    "Tu pantalla de inicio no deja añadirlo desde aquí: mantén pulsado el inicio › " +
                                        "Widgets › Catapult › «Icono» y elige este",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Añadir como widget") }
                    OutlinedButton(
                        onClick = {
                            val acabada = guardar()
                            if (acabada == null) {
                                // Falta elegir qué abre; ya se ha avisado.
                            } else if (Iconos.accesoFijado(c, icono.id)) {
                                Toast.makeText(c, "Acceso directo actualizado", Toast.LENGTH_SHORT).show()
                            } else if (Iconos.fijarAcceso(c, actual(), acabada)) {
                                Toast.makeText(
                                    c,
                                    "Si no aparece, en Xiaomi da a Catapult el permiso «Accesos directos en la pantalla de inicio»",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } else {
                                Toast.makeText(c, "No se ha podido añadir", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Añadir como acceso directo") }
                    if (!nuevo) {
                        OutlinedButton(
                            onClick = {
                                if (guardar() != null) {
                                    Toast.makeText(c, "Guardado", Toast.LENGTH_SHORT).show()
                                    alCerrar()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Guardar cambios") }
                        TextButton(onClick = { dialogo = DialogoEditor.BORRAR }) {
                            Text("Borrar icono", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            Spacer(Modifier.heightIn(min = 24.dp))
        }
    }

    when (dialogo) {
        DialogoEditor.APPS -> DialogoApps(
            alElegir = { a ->
                dialogo = null
                cambiarDestino(
                    icono.copy(
                        destino = Destino.APP,
                        destinoNombre = a.etiqueta,
                        paquete = a.cn.packageName,
                        clase = a.cn.className,
                        atajoId = 0,
                    ),
                )
            },
            alCerrar = { dialogo = null },
        )
        DialogoEditor.ATAJOS -> {
            val mapeos by c.app.repo.mapeos.collectAsStateWithLifecycle(emptyList())
            DialogoOpciones(
                titulo = if (mapeos.isEmpty()) "Todavía no tienes atajos" else "Elegir atajo",
                opciones = mapeos,
                texto = { it.nombre.ifBlank { "Atajo sin nombre" } },
                alElegir = { m ->
                    dialogo = null
                    cambiarDestino(
                        icono.copy(
                            destino = Destino.ATAJO,
                            destinoNombre = m.nombre.ifBlank { "Atajo" },
                            paquete = "",
                            clase = "",
                            atajoId = m.id,
                        ),
                    )
                },
                alCerrar = { dialogo = null },
            )
        }
        DialogoEditor.BORRAR -> AlertDialog(
            onDismissRequest = { dialogo = null },
            title = { Text("¿Borrar este icono?") },
            text = {
                Text(
                    "Los widgets que lo usen pasarán a «Toca para elegir» y el acceso directo, si lo pusiste, " +
                        "dejará de funcionar (quítalo de la pantalla de inicio).",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val widgets = Iconos.widgetsDe(c, icono.id)
                    Iconos.borrar(c, icono)
                    val gestor = AppWidgetManager.getInstance(c)
                    widgets.forEach { WidgetIcono.actualizar(c, gestor, it) }
                    dialogo = null
                    alCerrar()
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { dialogo = null }) { Text("Cancelar") } },
        )
        null -> Unit
    }
}

/** Icono tal como quedará, sobre un fondo de pantalla de inicio de ejemplo. Se encuadra con los dedos. */
@Composable
private fun VistaPrevia(
    origen: Bitmap?,
    icono: Icono,
    zoom: Float,
    dx: Float,
    dy: Float,
    alMover: (Float, Float, Float) -> Unit,
) {
    val imagen: ImageBitmap? = remember(origen, icono.forma, zoom, dx, dy) {
        origen?.let { Iconos.componer(it, icono.forma, zoom, dx, dy).asImageBitmap() }
    }
    // Valores actuales para el gesto (pointerInput no se reinicia en cada cambio).
    val estado = remember { floatArrayOf(1f, 0f, 0f) }
    estado[0] = zoom
    estado[1] = dx
    estado[2] = dy

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A4A7A), Color(0xFF7A4A6A), Color(0xFFD08A50))))
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(128.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, _ ->
                            val lado = size.width.toFloat()
                            alMover(estado[0] * z, estado[1] + pan.x / lado, estado[2] + pan.y / lado)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (imagen != null) Image(imagen, contentDescription = "Vista previa", modifier = Modifier.fillMaxSize())
            }
            if (icono.mostrarNombre) {
                Text(
                    icono.etiqueta,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(160.dp).padding(top = 6.dp),
                )
            }
        }
    }
}

/** Lista de apps con su icono y un buscador. */
@Composable
private fun DialogoApps(alElegir: (AppElegible) -> Unit, alCerrar: () -> Unit) {
    val c = LocalContext.current
    var apps by remember { mutableStateOf<List<AppElegible>?>(null) }
    var filtro by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = c.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != c.packageName }
                .map { AppElegible(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
                .sortedBy { it.etiqueta.lowercase() }
        }
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Elegir app") },
        text = {
            Column {
                OutlinedTextField(
                    value = filtro,
                    onValueChange = { filtro = it },
                    singleLine = true,
                    placeholder = { Text("Buscar") },
                    modifier = Modifier.fillMaxWidth(),
                )
                val lista = apps
                if (lista == null) {
                    Text("Cargando…", Modifier.padding(vertical = 16.dp))
                } else {
                    val f = filtro.trim().lowercase()
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(lista.filter { f.isEmpty() || it.etiqueta.lowercase().contains(f) }, key = { it.cn.flattenToString() }) { a ->
                            val ic = remember(a.cn) {
                                Catalogo.icono(c, a.cn)?.toBitmap(96, 96)?.asImageBitmap()
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { alElegir(a) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (ic != null) Image(ic, contentDescription = null, modifier = Modifier.size(36.dp))
                                else Spacer(Modifier.size(36.dp))
                                Text(a.etiqueta, Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
