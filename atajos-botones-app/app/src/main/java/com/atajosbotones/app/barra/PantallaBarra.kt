package com.atajosbotones.app.barra

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.led.Led
import com.atajosbotones.app.servicio.ServicioAtajos
import com.atajosbotones.app.ui.DialogoOpciones
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val COLORES_FONDO = listOf(
    0xFF000000, 0xFFFFFFFF, 0xFF1C1C1E, 0xFFF2F2F7, 0xFFF57C00, 0xFF0A84FF,
    0xFF34C759, 0xFFAF52DE, 0xFFFF375F, 0xFF95531A, 0xFF0B2545,
).map { it.toInt() }

private val COLORES_ICONO = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF8E8E93, 0xFFF57C00, 0xFF0A84FF, 0xFF34C759,
    0xFFFFD60A, 0xFFAF52DE, 0xFFFF375F, 0xFF95531A,
).map { it.toInt() }

@Composable
private fun Muestra(a: AjustesBarra, modifier: Modifier = Modifier) {
    val bmp = remember(a) { Pictogramas.muestra(720, 96, a) }
    Box(
        modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            // Fondo gris para que se note la transparencia.
            .background(Color(0xFF7F7F7F), RoundedCornerShape(8.dp))
            .padding(1.dp),
    ) {
        Image(bmp.asImageBitmap(), contentDescription = "Vista previa de la barra", modifier = Modifier.fillMaxWidth().aspectRatio(720f / 96f))
    }
}

@Composable
fun PantallaBarra() {
    val contexto = LocalContext.current
    val alVolver = rememberAlVolver()
    var a by remember { mutableStateOf(PrefsBarra.leer(contexto)) }
    val servicio = remember(alVolver) { ServicioAtajos.instancia != null }
    var eligiendo by remember { mutableIntStateOf(-1) }
    var eligiendoJuego by remember { mutableIntStateOf(-1) }

    fun guardar(nuevo: AjustesBarra) {
        a = nuevo
        PrefsBarra.guardar(contexto, nuevo)
    }

    if (eligiendo >= 0) {
        DialogoOpciones(
            titulo = "Botón ${eligiendo + 1}",
            opciones = AccionBarra.entries.toList(),
            texto = { it.nombre },
            alElegir = { acc ->
                val lista = a.botones.toMutableList()
                if (eligiendo < lista.size) lista[eligiendo] = lista[eligiendo].copy(accion = acc) else lista += BotonBarra(acc)
                guardar(a.copy(botones = lista))
                eligiendo = -1
            },
            alCerrar = { eligiendo = -1 },
        )
    }

    if (eligiendoJuego >= 0 && eligiendoJuego < a.botones.size) {
        DialogoOpciones(
            titulo = "Pictograma de «${a.botones[eligiendoJuego].accion.nombre}»",
            opciones = listOf<Juego?>(null) + Juego.entries,
            texto = { it?.nombre ?: "Como la barra (${a.juego.nombre})" },
            alElegir = { j ->
                val lista = a.botones.toMutableList()
                lista[eligiendoJuego] = lista[eligiendoJuego].copy(juego = j)
                guardar(a.copy(botones = lista))
                eligiendoJuego = -1
            },
            alCerrar = { eligiendoJuego = -1 },
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Tarjeta("Barra de navegación") {
            Muestra(a)
            Interruptor("Mostrar mi barra encima de la del sistema", a.activa) { guardar(a.copy(activa = it)) }
            if (!servicio) {
                Text(
                    "El servicio de accesibilidad de Catapult está parado: sin él la barra no aparece. Actívalo en Permisos.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = {
                    contexto.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Abrir accesibilidad") }
            }
            TextoSecundario(
                "Pon el móvil en navegación con botones (Ajustes › Pantalla de inicio › Navegación del sistema › " +
                    "Botones): así esta barra tapa justo la del sistema. Con gestos taparía la parte de abajo de las apps.",
            )
        }

        Tarjeta("Pictogramas") {
            TextoSecundario("El juego de toda la barra. Para mezclar, toca el pictograma de un botón en «Botones» y elige otro solo para él.")
            Juego.entries.forEach { j ->
                val elegido = j == a.juego
                Column(
                    Modifier
                        .fillMaxWidth()
                        .border(
                            BorderStroke(
                                if (elegido) 2.dp else 1.dp,
                                if (elegido) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { guardar(a.copy(juego = j)) }
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(j.nombre, style = MaterialTheme.typography.labelLarge)
                    Muestra(a.copy(juego = j, opacidad = 100))
                }
            }
        }

        Tarjeta("Botones") {
            TextoSecundario(
                "Toca el nombre para cambiar lo que hace y el pictograma para darle otro estilo. Pulsación larga: " +
                    "en Inicio abre el Buscador y en Recientes la pantalla dividida.",
            )
            a.botones.forEachIndexed { i, boton ->
                val juego = boton.juego ?: a.juego
                val icono = remember(juego, boton.accion, a.colorIcono, a.colorFondo) {
                    Pictogramas.icono(96, juego, boton.accion, a.colorIcono, a.colorFondo)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .background(Color(a.colorFondo or 0xFF000000.toInt()), RoundedCornerShape(8.dp))
                            .clickable { eligiendoJuego = i },
                        contentAlignment = Alignment.Center,
                    ) { Image(icono.asImageBitmap(), contentDescription = null, modifier = Modifier.size(32.dp)) }
                    Column(Modifier.weight(1f).clickable { eligiendo = i }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(boton.accion.nombre)
                        Text(
                            boton.juego?.nombre ?: "Como la barra",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(enabled = i > 0, onClick = {
                        guardar(a.copy(botones = a.botones.toMutableList().also { it.add(i - 1, it.removeAt(i)) }))
                    }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Subir") }
                    IconButton(enabled = i < a.botones.size - 1, onClick = {
                        guardar(a.copy(botones = a.botones.toMutableList().also { it.add(i + 1, it.removeAt(i)) }))
                    }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Bajar") }
                    IconButton(enabled = a.botones.size > 1, onClick = {
                        guardar(a.copy(botones = a.botones.toMutableList().also { it.removeAt(i) }))
                    }) { Icon(Icons.Filled.Delete, contentDescription = "Quitar") }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (a.botones.size < AjustesBarra.MAX_BOTONES) {
                    Button(onClick = { eligiendo = a.botones.size }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("Añadir")
                    }
                }
                OutlinedButton(onClick = { guardar(a.copy(botones = a.botones.reversed())) }) { Text("Invertir") }
                OutlinedButton(onClick = { guardar(a.copy(botones = AjustesBarra.PREDETERMINADOS)) }) { Text("Los de siempre") }
            }
        }

        Tarjeta("Colores") {
            Text("Fondo", style = MaterialTheme.typography.labelLarge)
            FilaColores(COLORES_FONDO, a.colorFondo) { guardar(a.copy(colorFondo = it)) }
            Text("Pictogramas", style = MaterialTheme.typography.labelLarge)
            FilaColores(COLORES_ICONO, a.colorIcono) { guardar(a.copy(colorIcono = it)) }
            Deslizador("Opacidad del fondo", a.opacidad, 0..100, "${a.opacidad} %") { a = a.copy(opacidad = it) }
            if (a.opacidad == 0) {
                TextoSecundario(
                    "Fondo invisible: solo los pictogramas reciben toques; entre ellos llegan a la app de debajo. Queda " +
                        "mejor con navegación por gestos y el indicador de gestos oculto (con botones se verían los del sistema).",
                )
            } else if (a.opacidad < 100) {
                TextoSecundario("Con transparencia se ve lo que haya debajo, también la barra del sistema. Al 0 % los toques entre botones pasan a la app.")
            }
        }

        Tarjeta("Tamaño") {
            Deslizador(
                "Alto", a.altoDp, 0..80,
                if (a.altoDp == 0) "Como el sistema" else "${a.altoDp} dp",
                paso = 4,
            ) { a = a.copy(altoDp = if (it in 1..23) 24 else it) }
            Deslizador("Pictogramas", a.tamano, 30..100, "${a.tamano} %") { a = a.copy(tamano = it) }
            Interruptor("Encima de los botones del sistema", a.alinearSistema) { guardar(a.copy(alinearSistema = it)) }
            val alineada = a.alinearSistema && a.centrosSistema.size == a.botones.size && a.centrosSistema.size >= 2
            if (a.alinearSistema) {
                TextoSecundario(
                    when {
                        alineada -> "✔ Cada botón va justo encima del del sistema, para que con el fondo transparente no asome."
                        a.centrosSistema.isEmpty() -> "Aún no se ha podido ver dónde están los botones del sistema (hace falta el servicio activo y la navegación con botones). Mientras, se usa la separación de abajo."
                        else -> "La barra del sistema tiene ${a.centrosSistema.size} botones y la tuya ${a.botones.size}: para colocarlos encima tiene que haber los mismos. Mientras, se usa la separación de abajo."
                    },
                )
            }
            if (!alineada) {
                Interruptor("Botones juntos en el centro", a.juntos) { guardar(a.copy(juntos = it)) }
                if (a.juntos) Deslizador("Separación", a.separacion, 30..100, "${a.separacion} %") { a = a.copy(separacion = it) }
            }
            Interruptor("Vibrar al tocar", a.vibrar) { guardar(a.copy(vibrar = it)) }
        }

        TarjetaIndicadorGestos(alVolver)

        Tarjeta("Cuándo se esconde") {
            Interruptor("Con el móvil en horizontal", a.ocultarHorizontal) { guardar(a.copy(ocultarHorizontal = it)) }
            Interruptor("En pantalla completa (vídeos, juegos)", a.ocultarPantallaCompleta) { guardar(a.copy(ocultarPantallaCompleta = it)) }
            Interruptor("Con el teclado abierto", a.ocultarTeclado) { guardar(a.copy(ocultarTeclado = it)) }
            if (!a.ocultarTeclado) {
                Interruptor("Con el teclado, Atrás apunta hacia abajo", a.atrasConTeclado) { guardar(a.copy(atrasConTeclado = it)) }
            }
            TextoSecundario("En la pantalla de bloqueo no sale nunca.")
        }
    }

    // Los deslizadores cambian `a` mientras se arrastran; se guarda al soltar.
    LaunchedEffect(a) {
        delay(400)
        if (a != PrefsBarra.leer(contexto)) PrefsBarra.guardar(contexto, a)
    }
}

@Composable
private fun FilaColores(colores: List<Int>, actual: Int, alElegir: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colores.forEach { c ->
            val elegido = (c and 0xFFFFFF) == (actual and 0xFFFFFF)
            Box(
                Modifier
                    .size(36.dp)
                    .border(
                        if (elegido) 3.dp else 1.dp,
                        if (elegido) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    )
                    .padding(4.dp)
                    .background(Color(c), CircleShape)
                    .clickable { alElegir(c) },
            )
        }
    }
}

@Composable
private fun Deslizador(texto: String, valor: Int, rango: IntRange, etiqueta: String, paso: Int = 1, alCambiar: (Int) -> Unit) {
    Column {
        Row {
            Text(texto, Modifier.weight(1f))
            Text(etiqueta, style = MaterialTheme.typography.bodySmall)
        }
        Slider(
            value = valor.toFloat(),
            onValueChange = { alCambiar(((it / paso).roundToInt() * paso).coerceIn(rango)) },
            valueRange = rango.first.toFloat()..rango.last.toFloat(),
        )
    }
}

@Composable
private fun Interruptor(texto: String, valor: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f))
        Switch(checked = valor, onCheckedChange = alCambiar)
    }
}

/** Ajuste oculto de HyperOS / MIUI que esconde la rayita de la navegación por gestos (1 = oculta). */
private const val OCULTAR_RAYITA = "hide_gesture_line"

private fun rayitaOculta(c: android.content.Context): Boolean? = try {
    Settings.Global.getString(c.contentResolver, OCULTAR_RAYITA)?.let { it == "1" }
} catch (_: Exception) {
    null
}

/**
 * Para usar la barra con la navegación por gestos (y conservar el deslizar desde el borde para volver):
 * HyperOS no siempre enseña la opción de ocultar el indicador de gestos, pero el ajuste existe.
 */
@Composable
private fun TarjetaIndicadorGestos(alVolver: Int) {
    val contexto = LocalContext.current
    val puede = remember(alVolver) { Led.puedeEscribirAjustes(contexto) }
    var oculta by remember(alVolver) { mutableStateOf(rayitaOculta(contexto)) }
    var aviso by remember { mutableStateOf<String?>(null) }

    Tarjeta("Con navegación por gestos") {
        TextoSecundario(
            "Si pones el móvil en navegación por gestos, mantienes el deslizar desde el borde para volver atrás " +
                "y esta barra te da los botones. Para que no se vea la rayita de abajo del sistema:",
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ocultar el indicador de gestos", Modifier.weight(1f))
            Switch(
                checked = oculta == true,
                enabled = puede,
                onCheckedChange = { si ->
                    aviso = try {
                        Settings.Global.putString(contexto.contentResolver, OCULTAR_RAYITA, if (si) "1" else "0")
                        oculta = rayitaOculta(contexto)
                        if (oculta == si) null else "El sistema no ha aceptado el cambio."
                    } catch (e: Exception) {
                        "No se ha podido cambiar: ${e.message}"
                    }
                },
            )
        }
        when {
            !puede -> TextoSecundario("Hace falta el permiso especial que se da por ADB (el mismo que en Ajustes › «Si el servicio se para solo»).")
            oculta == null -> TextoSecundario("Este móvil no tiene todavía el ajuste guardado; al activarlo se crea. Si la rayita sigue saliendo, prueba a reiniciar o a cambiar de botones a gestos y volver.")
            else -> TextoSecundario("Solo tiene efecto con la navegación por gestos. Puede hacer falta salir y volver a entrar en una app para que se note.")
        }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
