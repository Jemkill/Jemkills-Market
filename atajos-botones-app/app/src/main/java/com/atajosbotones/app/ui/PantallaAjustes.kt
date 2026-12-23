package com.atajosbotones.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.atajosbotones.app.tema.AjustesTema
import com.atajosbotones.app.tema.TarjetaApariencia
import com.atajosbotones.app.tema.TemaApp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.BuildConfig
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Ajustes
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.servicio.TileAtajo
import com.atajosbotones.app.logica.RegistroErrores
import com.atajosbotones.app.logica.Vigilante
import com.atajosbotones.app.logica.Movimiento
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.font.FontFamily
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PantallaAjustes() {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    val ajustes by app.preferencias.ajustes.collectAsStateWithLifecycle(initialValue = null)
    val mapeos by app.repo.mapeos.collectAsStateWithLifecycle(initialValue = emptyList())
    var eligiendoTile by remember { mutableStateOf<Int?>(null) }
    var compartiendo by remember { mutableStateOf(false) }
    val elegirArchivo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) contexto.startActivity(Intent(Intent.ACTION_VIEW, uri, contexto, ImportarActivity::class.java))
    }
    val a = ajustes ?: return

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val tema by remember { TemaApp.ajustes(contexto) }.collectAsState()
        TarjetaApariencia(contexto, tema ?: AjustesTema())

        FilaInterruptor(
            "Pausar todos los atajos",
            "Los botones de volumen vuelven a funcionar como siempre.",
            a.pausado,
        ) { valor -> alcance.launch { app.preferencias.pausar(valor) } }

        FilaInterruptor(
            "Mantener Catapult activo",
            "Muestra una notificación fija para que HyperOS no cierre la app y no se pare el servicio de " +
                "accesibilidad. Puedes ocultarla (mantenla pulsada › desactivar «Catapult activo») y sigue funcionando.",
            a.mantenerActivo,
        ) { valor -> alcance.launch { app.preferencias.mantenerActivo(valor) } }

        TituloSeccion("Tiempos")
        DeslizadorMs(
            titulo = "Tiempo entre pulsaciones",
            detalle = "Cuánto espera a la siguiente pulsación de una doble, triple o secuencia. Más corto = el " +
                "volumen normal responde antes; más largo = más fácil hacer la secuencia.",
            valor = a.ventanaMs,
            rango = 200f..800f,
        ) { ms -> alcance.launch { app.preferencias.fijarVentana(ms) } }
        DeslizadorMs(
            titulo = "Duración de «mantener»",
            detalle = "Cuánto hay que mantener un botón para que cuente como pulsación larga.",
            valor = a.largaMs,
            rango = 400f..1500f,
        ) { ms -> alcance.launch { app.preferencias.fijarLarga(ms) } }
        TextButton(onClick = {
            alcance.launch {
                app.preferencias.fijarVentana(Ajustes.VENTANA_DEFECTO)
                app.preferencias.fijarLarga(Ajustes.LARGA_DEFECTO)
            }
        }) { Text("Restablecer tiempos") }

        TituloSeccion("Vibración")
        var golpeMs by remember { mutableFloatStateOf(com.atajosbotones.app.logica.Haptica.base(contexto).toFloat()) }
        Text(if (golpeMs < 1f) "Golpe: sin vibración" else "Golpe: ${golpeMs.roundToInt()} ms")
        TextoSecundario(
            "Un golpe corto y seco, como en iOS, en los atajos, los gestos y la pantalla de inicio. Más corto = más " +
                "fino; si no lo notas, súbelo. Al soltar, vibra para que lo pruebes. El teclado va aparte: en Gboard, " +
                "Preferencias › Intensidad de la vibración; pon los mismos milisegundos.",
        )
        Slider(
            value = golpeMs,
            onValueChange = { golpeMs = it },
            onValueChangeFinished = {
                val h = com.atajosbotones.app.logica.Haptica
                h.fijarBase(contexto, golpeMs.roundToInt())
                h.golpe(contexto, com.atajosbotones.app.logica.Haptica.Golpe.MEDIO)
            },
            valueRange = 0f..com.atajosbotones.app.logica.Haptica.MAX.toFloat(),
        )

        TituloSeccion("Agitar y toques atrás")
        TextoSecundario(
            "Para los atajos que se activan agitando el móvil o dando toques en la parte de atrás. Solo funcionan " +
                "con la pantalla encendida. Más sensibilidad = lo reconoce con menos fuerza, pero salta más sin querer.",
        )
        DeslizadorNivel("Sensibilidad al agitar", a.sensibilidadAgitar) { n ->
            alcance.launch { app.preferencias.fijarSensibilidadAgitar(n) }
        }
        DeslizadorNivel("Sensibilidad de los toques atrás", a.sensibilidadToque) { n ->
            alcance.launch { app.preferencias.fijarSensibilidadToque(n) }
        }
        PruebaMovimiento(a.sensibilidadAgitar, a.sensibilidadToque)

        TituloSeccion("Ajustes rápidos")
        TextoSecundario(
            "Despliega el panel de Ajustes rápidos, toca el lápiz (editar) y arrastra «Atajo 1», «Atajo 2» o " +
                "«Atajo 3» al panel. Aquí eliges qué atajo ejecuta cada uno.",
        )
        repeat(Ajustes.NUM_TILES) { i ->
            val asignado = a.tiles[i]?.let { id -> mapeos.firstOrNull { it.id == id } }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Atajo ${i + 1}")
                    TextoSecundario(asignado?.nombre ?: "Sin asignar")
                }
                OutlinedButton(onClick = { eligiendoTile = i }) { Text("Cambiar") }
            }
        }

        TituloSeccion("Widget")
        TextoSecundario(
            "Mantén pulsado un hueco de la pantalla de inicio › Widgets › «Catapult». Al colocarlo, " +
                "eliges qué atajo ejecuta. Puedes poner varios, uno por atajo.",
        )

        TituloSeccion("Compartir e importar")
        TextoSecundario(
            "Envía tus atajos y rutinas como un archivo (por WhatsApp, Telegram, correo…) a alguien que tenga " +
                "Catapult. No se envían tus ubicaciones, tu Wi-Fi ni tus dispositivos Bluetooth. Para importar, " +
                "basta con tocar el archivo recibido o elegirlo aquí.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { compartiendo = true }) { Text("Compartir…") }
            OutlinedButton(onClick = { elegirArchivo.launch(arrayOf("*/*")) }) { Text("Importar archivo") }
        }

        TituloSeccion("Si el servicio se para solo")
        TextoSecundario(
            "Catapult comprueba cada 10 minutos (también con la pantalla apagada) que el servicio sigue " +
                "funcionando y, si no, te avisa con una " +
                "notificación. Opcional y avanzado: si concedes una vez por ADB el permiso de ajustes seguros, se " +
                "reactiva sola sin avisarte:",
        )
        Text(
            "adb shell pm grant ${contexto.packageName} android.permission.WRITE_SECURE_SETTINGS",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        TextoSecundario(
            if (Vigilante.puedeReactivarSola(contexto)) "✔ Concedido: se reactiva sola." else "No concedido (no es obligatorio). Con Shizuku en marcha, Catapult se lo da solo.",
        )
        var error by remember { mutableStateOf(RegistroErrores.ultimo(contexto)) }
        error?.let { (cuando, fatal, traza) ->
            TituloSeccion("Último error registrado")
            TextoSecundario(
                (if (fatal) "Cerró la app el " else "Error controlado el ") +
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(cuando)) +
                    ". Si se repite, copia este texto y envíaselo a quien te ayude con la app.",
            )
            Text(traza.lineSequence().take(8).joinToString("\n"), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            TextButton(onClick = {
                RegistroErrores.borrar(contexto)
                error = null
            }) { Text("Borrar") }
        }

        TituloSeccion("Privacidad")
        TextoSecundario(
            "La app no tiene permiso de Internet. Los atajos se guardan solo en este móvil y no se " +
                "incluyen en copias de seguridad.",
        )
        TextoSecundario("Versión ${BuildConfig.VERSION_NAME}")
    }

    if (compartiendo) DialogoCompartir(alCerrar = { compartiendo = false })

    eligiendoTile?.let { indice ->
        val opciones: List<Mapeo?> = listOf<Mapeo?>(null) + mapeos
        DialogoOpciones(
            titulo = "Atajo ${indice + 1} de Ajustes rápidos",
            opciones = opciones,
            texto = { it?.nombre ?: "Sin asignar" },
            alElegir = { m ->
                eligiendoTile = null
                alcance.launch {
                    app.preferencias.asignarTile(indice, m?.id)
                    TileAtajo.refrescar(contexto)
                }
            },
            alCerrar = { eligiendoTile = null },
        )
    }
}

@Composable
private fun DeslizadorMs(titulo: String, detalle: String, valor: Int, rango: ClosedFloatingPointRange<Float>, alFijar: (Int) -> Unit) {
    var local by remember(valor) { mutableFloatStateOf(valor.toFloat()) }
    Column {
        Text("$titulo: ${local.roundToInt()} ms")
        TextoSecundario(detalle)
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { alFijar((local / 50f).roundToInt() * 50) },
            valueRange = rango,
        )
    }
}

@Composable
private fun DeslizadorNivel(titulo: String, valor: Int, alFijar: (Int) -> Unit) {
    var local by remember(valor) { mutableFloatStateOf(valor.toFloat()) }
    val texto = listOf("muy baja", "baja", "normal", "alta", "muy alta")[local.roundToInt().coerceIn(1, 5) - 1]
    Column {
        Text("$titulo: $texto")
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { alFijar(local.roundToInt()) },
            valueRange = 1f..5f,
            steps = 3,
        )
    }
}

/** Mientras está activa, enseña los gestos que reconoce sin ejecutar ningún atajo. */
@Composable
private fun PruebaMovimiento(sensibilidadAgitar: Int, sensibilidadToque: Int) {
    val contexto = LocalContext.current
    var probando by remember { mutableStateOf(false) }
    var detectados by remember { mutableStateOf(listOf<String>()) }
    val detector = remember {
        Movimiento(contexto.applicationContext) { d ->
            detectados = (listOf(d.descripcion) + detectados).take(5)
        }
    }
    if (!detector.disponible) {
        TextoSecundario("Este móvil no tiene acelerómetro.")
        return
    }
    DisposableEffect(probando, sensibilidadAgitar, sensibilidadToque) {
        detector.agitar = true
        detector.toques = setOf(2, 3)
        detector.sensibilidadAgitar = sensibilidadAgitar
        detector.sensibilidadToque = sensibilidadToque
        Movimiento.enPrueba = probando
        if (probando) detector.actualizar(true)
        onDispose {
            detector.detener()
            Movimiento.enPrueba = false
        }
    }
    OutlinedButton(onClick = {
        probando = !probando
        detectados = emptyList()
    }) { Text(if (probando) "Terminar la prueba" else "Probar gestos") }
    if (probando) {
        TextoSecundario(
            "Agita el móvil o da dos o tres toques secos con el dedo en la parte de atrás. Mientras pruebas no se " +
                "ejecuta ningún atajo.",
        )
        Text(
            if (detectados.isEmpty()) "Esperando un gesto…" else detectados.joinToString("\n") { "✔ $it" },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
