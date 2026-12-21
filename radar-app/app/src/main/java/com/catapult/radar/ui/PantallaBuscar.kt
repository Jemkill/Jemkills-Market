package com.catapult.radar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.radar.datos.Api
import com.catapult.radar.datos.Avion
import com.catapult.radar.datos.Formato
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PantallaBuscar(modelo: RadarModelo, alCerrar: () -> Unit, alElegir: (Avion) -> Unit) {
    val estado by modelo.estado.collectAsStateWithLifecycle()
    var texto by remember { mutableStateOf("") }
    var remotos by remember { mutableStateOf<List<Avion>>(emptyList()) }
    var buscando by remember { mutableStateOf(false) }
    var buscado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    var tarea by remember { mutableStateOf<Job?>(null) }
    val foco = remember { FocusRequester() }
    // Favoritos que están volando ahora (se consultan al abrir).
    val enElAire = remember { mutableStateMapOf<String, Avion?>() }

    LaunchedEffect(Unit) {
        foco.requestFocus()
        for (f in estado.favoritos.take(20)) {
            enElAire[f.hex] = runCatching { Api.porHex(f.hex) }.getOrNull()
            delay(250)
        }
    }

    fun buscarFuera() {
        val t = texto.trim()
        if (t.length < 3) return
        tarea?.cancel()
        tarea = alcance.launch {
            buscando = true
            remotos = runCatching { Api.buscar(t) }.getOrDefault(emptyList())
            buscando = false
            buscado = true
        }
    }

    // Búsqueda en lo que ya se ve en el mapa, al vuelo.
    val q = texto.trim().uppercase().replace(" ", "")
    val locales = if (q.length < 2) emptyList() else estado.aviones.filter { a ->
        listOfNotNull(a.vuelo, a.matricula, a.hex.uppercase(), a.tipo).any { it.replace("-", "").contains(q.replace("-", "")) }
    }.take(30)
    val extra = remotos.filter { r -> locales.none { it.hex == r.hex } }

    Column(
        Modifier.fillMaxSize().background(Paleta.noche.copy(alpha = 0.97f)).statusBarsPadding().imePadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth().height(54.dp)
                .cristal(RoundedCornerShape(27.dp)).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).clickable(onClick = alCerrar),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = Paleta.texto) }
            Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                if (texto.isEmpty()) Text("Vuelo, matrícula o código", color = Paleta.textoSuave, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(
                    value = texto,
                    onValueChange = { texto = it; buscado = false; remotos = emptyList() },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Paleta.texto),
                    cursorBrush = SolidColor(Paleta.acento),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = { buscarFuera() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(foco),
                )
            }
            if (texto.isNotEmpty()) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).clickable { texto = ""; remotos = emptyList(); buscado = false },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, "Borrar", tint = Paleta.textoSuave) }
            }
        }

        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
            if (q.isEmpty()) {
                item { Titulo("Favoritos") }
                if (estado.favoritos.isEmpty()) {
                    item {
                        Text(
                            "Marca un avión con la estrella para tenerlo aquí y ver si está volando.",
                            color = Paleta.textoSuave, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    }
                }
                items(estado.favoritos, key = { "f" + it.hex }) { f ->
                    val vivo = enElAire[f.hex]
                    val consultado = enElAire.containsKey(f.hex)
                    FilaResultado(
                        titulo = vivo?.nombre ?: f.nombre,
                        subtitulo = when {
                            vivo != null -> "En el aire · ${Formato.altitud(vivo, estado.prefs.unidades)}"
                            consultado -> "${f.nombre} · sin señal ahora"
                            else -> "${f.nombre} · comprobando…"
                        },
                        color = vivo?.let { Color(Formato.colorAltitud(it)) },
                        rumbo = vivo?.rumbo,
                        icono = { Icon(Icons.Rounded.Star, null, tint = Paleta.oro, modifier = Modifier.size(18.dp)) },
                        alPulsar = vivo?.let { { alElegir(it) } },
                        alQuitar = { modelo.quitarFavorito(f.hex) },
                    )
                }
                item {
                    Text(
                        "Consejo: escribe IB3456, IBE3456, EC-NCX o el código hex de 6 letras y pulsa buscar en el teclado " +
                            "para encontrarlo en cualquier parte del mundo.",
                        color = Paleta.textoSuave, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(6.dp, 20.dp),
                    )
                }
            } else {
                if (locales.isNotEmpty()) {
                    item { Titulo("En el mapa") }
                    items(locales, key = { "l" + it.hex }) { a -> FilaAvion(a, estado.prefs) { alElegir(a) } }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(18.dp))
                            .background(Paleta.cristalClaro).clickable { buscarFuera() }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Public, null, tint = Paleta.acento)
                        Spacer(Modifier.width(12.dp))
                        Text("Buscar «${texto.trim()}» en todo el mundo", color = Paleta.texto, modifier = Modifier.weight(1f))
                        if (buscando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Paleta.acento)
                    }
                }
                if (extra.isNotEmpty()) {
                    item { Titulo("En todo el mundo") }
                    items(extra, key = { "r" + it.hex }) { a -> FilaAvion(a, estado.prefs) { alElegir(a) } }
                } else if (buscado && !buscando && locales.isEmpty()) {
                    item {
                        Text(
                            "Ahora mismo no vuela ningún avión con ese vuelo o matrícula.",
                            color = Paleta.textoSuave, modifier = Modifier.padding(8.dp, 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Titulo(t: String) = Text(
    t.uppercase(), style = MaterialTheme.typography.labelMedium, color = Paleta.textoSuave,
    modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 8.dp),
)

@Composable
private fun FilaAvion(a: Avion, prefs: com.catapult.radar.datos.Preferencias, alPulsar: () -> Unit) = FilaResultado(
    titulo = a.nombre,
    subtitulo = listOfNotNull(a.matricula, a.tipo, Formato.altitud(a, prefs.unidades)).joinToString(" · "),
    color = Color(Formato.colorAltitud(a)),
    rumbo = a.rumbo,
    alPulsar = alPulsar,
)

@Composable
private fun FilaResultado(
    titulo: String,
    subtitulo: String,
    color: Color?,
    rumbo: Double?,
    icono: (@Composable () -> Unit)? = null,
    alPulsar: (() -> Unit)?,
    alQuitar: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(18.dp))
            .background(Paleta.cristalClaro)
            .clickable(enabled = alPulsar != null) { alPulsar?.invoke() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background((color ?: Paleta.textoSuave).copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Flight, null, tint = color ?: Paleta.textoSuave,
                modifier = Modifier.size(22.dp).rotate((rumbo ?: 0.0).toFloat()),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(titulo, style = MaterialTheme.typography.titleMedium, color = Paleta.texto)
                if (icono != null) { Spacer(Modifier.width(6.dp)); icono() }
            }
            Text(subtitulo, style = MaterialTheme.typography.bodyMedium, color = Paleta.textoSuave)
        }
        if (alQuitar != null) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = alQuitar),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Close, "Quitar de favoritos", tint = Paleta.textoSuave, modifier = Modifier.size(18.dp)) }
        }
    }
}
