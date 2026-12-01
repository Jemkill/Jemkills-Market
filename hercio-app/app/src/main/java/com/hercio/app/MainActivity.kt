package com.hercio.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var reanudado by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Tema { Principal(reanudado) }
        }
    }

    override fun onResume() {
        super.onResume()
        reanudado++
        Sistema.comprobar(this)
    }

    override fun onPause() {
        // La prueba solo dura mientras estás en Hercio.
        ServicioRefresco.instancia?.probar(null)
        super.onPause()
    }
}

@Composable
private fun Tema(contenido: @Composable () -> Unit) {
    val c = LocalContext.current
    val oscuro = isSystemInDarkTheme()
    val colores = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (oscuro) dynamicDarkColorScheme(c) else dynamicLightColorScheme(c)
        oscuro -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colores) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { contenido() }
    }
}

private class AppInstalada(val paquete: String, val nombre: String, val icono: ImageBitmap?)

private fun cargarApps(c: Context): List<AppInstalada> {
    val pm = c.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != c.packageName }
        .map { info ->
            val icono = try {
                info.loadIcon(pm).toBitmap(96, 96).asImageBitmap()
            } catch (_: Exception) {
                null
            }
            AppInstalada(info.activityInfo.packageName, info.loadLabel(pm).toString(), icono)
        }
        .sortedBy { it.nombre.lowercase() }
}

private fun nombreTasa(hz: Int) = if (hz == Ajustes.SISTEMA) "Sistema" else "$hz Hz"

@Composable
private fun Principal(reanudado: Int) {
    val c = LocalContext.current
    val version by Ajustes.version.collectAsState()
    val activo by ServicioRefresco.activo.collectAsState()
    val appDetectada by ServicioRefresco.app.collectAsState()

    var hzActual by remember { mutableIntStateOf(Pantalla.actual(c)) }
    DisposableEffect(Unit) {
        val parar = Pantalla.escuchar(c) { hzActual = it }
        onDispose { parar() }
    }

    val tasas = remember { Pantalla.disponibles(c) }
    var apps by remember { mutableStateOf<List<AppInstalada>?>(null) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.Default) { cargarApps(c) } }

    var busqueda by remember { mutableStateOf("") }
    var soloConfiguradas by remember { mutableStateOf(false) }
    var probando by remember { mutableStateOf<Int?>(null) }

    // Se vuelven a leer al volver de Ajustes (reanudado) o al cambiar algo (version).
    val accesibilidad = remember(reanudado, activo) { Sistema.accesibilidadActivada(c) }
    val notificaciones = remember(reanudado) { Sistema.notificacionesPermitidas(c) }
    val bateria = remember(reanudado) { Sistema.sinOptimizacionBateria(c) }
    val adb = remember(reanudado) { Sistema.permisoAdb(c) }
    val reglas = remember(version) { Ajustes.reglas(c) }
    val porDefecto = remember(version) { Ajustes.porDefecto(c) }
    val pausado = remember(version) { Ajustes.pausado(c) }
    val mantener = remember(version) { Ajustes.mantenerActivo(c) }

    val pedirNotificaciones = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    val visibles = remember(apps, busqueda, soloConfiguradas, reglas) {
        apps.orEmpty().filter { a ->
            (!soloConfiguradas || a.paquete in reglas) &&
                (busqueda.isBlank() || a.nombre.contains(busqueda.trim(), ignoreCase = true))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text("Hercio", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Elige a qué tasa de refresco va cada app.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ----- Estado -----
        item {
            Tarjeta {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Pantalla ahora", style = MaterialTheme.typography.labelLarge)
                        Text(
                            when {
                                !activo -> "Servicio apagado"
                                pausado -> "En pausa: manda el sistema"
                                else -> "Servicio funcionando"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (activo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    Text("$hzActual Hz", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Fila("Pausar Hercio", pausado) { Ajustes.ponerPausado(c, it) }
            }
        }

        // ----- Primeros pasos -----
        val todoListo = accesibilidad && activo && notificaciones && bateria
        item {
            Tarjeta {
                Text(
                    if (todoListo) "Configuración ✓" else "Primeros pasos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Paso(
                    1,
                    "Pon el móvil en 120 Hz",
                    "En Ajustes › Pantalla › Frecuencia de actualización elige 120 Hz (o «Alta»). " +
                        "Es el máximo que Hercio puede usar; desde ahí baja a 60 Hz en las apps que elijas.",
                    hecho = null,
                    boton = "Abrir Ajustes de pantalla",
                ) { Sistema.abrir(c, Sistema.intentsPantalla()) }
                Paso(
                    2,
                    "Activa el servicio de accesibilidad",
                    "Toca el botón, entra en «Hercio» y actívalo. Si el interruptor sale gris o dice " +
                        "«Ajuste restringido», mira el paso 2b.",
                    hecho = accesibilidad && activo,
                    boton = "Abrir Accesibilidad",
                ) { Sistema.abrir(c, Sistema.intentsAccesibilidad(c)) }
                if (!(accesibilidad && activo)) {
                    Paso(
                        null,
                        "2b. Si sale «Ajuste restringido»",
                        "Toca el botón › arriba a la derecha toca ⋮ › «Permitir ajustes restringidos» › " +
                            "confirma. Después vuelve al paso 2.",
                        hecho = null,
                        boton = "Abrir info de Hercio",
                    ) { Sistema.abrir(c, Sistema.intentsInfoApp(c)) }
                }
                Paso(
                    3,
                    "Permite las notificaciones",
                    "Hercio muestra un aviso fijo y discreto para que HyperOS no lo cierre.",
                    hecho = notificaciones,
                    boton = "Permitir",
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Sistema.abrir(c, Sistema.intentsNotificaciones(c))
                    }
                }
                Paso(
                    4,
                    "Batería sin restricciones",
                    if (Sistema.esXiaomi) {
                        "Toca el botón y elige «Sin restricciones». Si no aparece, ve a Info de la app › Ahorro de batería."
                    } else {
                        "Para que el sistema no pare Hercio."
                    },
                    hecho = bateria,
                    boton = "Abrir",
                ) {
                    if (!Sistema.esXiaomi || !Sistema.abrir(c, Sistema.intentsAhorroXiaomi(c))) {
                        Sistema.abrir(c, Sistema.intentsBateria(c))
                    }
                }
                if (Sistema.esXiaomi) {
                    Paso(
                        5,
                        "Inicio automático (Xiaomi)",
                        "Activa Hercio en la lista para que arranque solo al encender el móvil.",
                        hecho = null,
                        boton = "Abrir",
                    ) { Sistema.abrir(c, Sistema.intentsInicioAutomatico(c)) }
                }
            }
        }

        // ----- Prueba -----
        item {
            Tarjeta {
                Text("Probar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Fuerza una tasa mientras estás en esta pantalla y mira si cambia el número de arriba.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tasas.forEach { hz ->
                        FilterChip(
                            selected = probando == hz,
                            enabled = activo,
                            onClick = {
                                probando = hz
                                ServicioRefresco.instancia?.probar(hz)
                            },
                            label = { Text("$hz Hz") },
                        )
                    }
                    FilterChip(
                        selected = probando == null,
                        enabled = activo,
                        onClick = {
                            probando = null
                            ServicioRefresco.instancia?.probar(null)
                        },
                        label = { Text("Normal") },
                    )
                }
                if (!activo) {
                    Text(
                        "Activa primero el servicio (paso 2).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // ----- Por defecto -----
        item {
            Tarjeta {
                Text("Resto de apps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Tasa para las apps a las que no asignes ninguna. «Sistema» = no tocar nada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Selector(listOf(Ajustes.SISTEMA) + tasas, porDefecto, ::nombreTasa) { Ajustes.ponerPorDefecto(c, it) }
            }
        }

        // ----- Apps -----
        item {
            Column {
                Text("Tus apps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                appDetectada?.let {
                    Text(
                        "Última app detectada: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = busqueda,
                    onValueChange = { busqueda = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Buscar app") },
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !soloConfiguradas, onClick = { soloConfiguradas = false }, label = { Text("Todas") })
                    FilterChip(
                        selected = soloConfiguradas,
                        onClick = { soloConfiguradas = true },
                        label = { Text("Con tasa propia (${reglas.size})") },
                    )
                }
            }
        }

        if (apps == null) {
            item { Text("Cargando apps…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else if (visibles.isEmpty()) {
            item { Text("No hay apps que mostrar.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        items(visibles, key = { it.paquete }) { app ->
            FilaApp(app, reglas[app.paquete], tasas) { Ajustes.ponerRegla(c, app.paquete, it) }
        }

        // ----- Avanzado -----
        item {
            Tarjeta {
                Text("Avanzado", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Fila("Aviso fijo para que no se cierre", mantener) { Ajustes.ponerMantenerActivo(c, it) }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    if (adb) "Reactivación automática: activada ✓" else "Reactivación automática (opcional, con PC)",
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "Si HyperOS para Hercio, con este permiso se vuelve a encender solo. Se concede una vez " +
                        "desde un ordenador con este comando:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                SelectionContainer {
                    Text(Sistema.COMANDO_ADB, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                TextButton(onClick = {
                    c.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("Comando ADB", Sistema.COMANDO_ADB))
                    Toast.makeText(c, "Comando copiado", Toast.LENGTH_SHORT).show()
                }) { Text("Copiar comando") }
            }
        }
    }
}

@Composable
private fun Tarjeta(contenido: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) { contenido() }
    }
}

@Composable
private fun Fila(texto: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = valor, onCheckedChange = alCambiar)
    }
}

@Composable
private fun Paso(
    numero: Int?,
    titulo: String,
    detalle: String,
    hecho: Boolean?,
    boton: String,
    alPulsar: () -> Unit,
) {
    Column(Modifier.padding(vertical = 6.dp)) {
        val marca = when (hecho) {
            true -> "✓ "
            false -> "• "
            null -> ""
        }
        Text(
            marca + (numero?.let { "$it. " } ?: "") + titulo,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (hecho == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        if (hecho != true) {
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = alPulsar, modifier = Modifier.padding(top = 4.dp)) { Text(boton) }
        }
    }
}

@Composable
private fun Selector(opciones: List<Int>, elegida: Int, nombre: (Int) -> String, alElegir: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { hz ->
            FilterChip(selected = hz == elegida, onClick = { alElegir(hz) }, label = { Text(nombre(hz)) })
        }
    }
}

@Composable
private fun FilaApp(app: AppInstalada, regla: Int?, tasas: List<Int>, alElegir: (Int?) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (app.icono != null) {
                Image(app.icono, contentDescription = null, modifier = Modifier.size(36.dp))
            } else {
                Spacer(Modifier.size(36.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(app.nombre, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
        Row(
            Modifier.padding(start = 48.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = regla == null, onClick = { alElegir(null) }, label = { Text("Por defecto") })
            tasas.forEach { hz ->
                FilterChip(selected = regla == hz, onClick = { alElegir(hz) }, label = { Text("$hz Hz") })
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}
