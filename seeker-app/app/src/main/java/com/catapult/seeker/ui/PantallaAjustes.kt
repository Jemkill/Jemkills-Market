package com.catapult.seeker.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.catapult.seeker.buscar.Cupo
import com.catapult.seeker.buscar.IA
import com.catapult.seeker.buscar.ServicioIA
import com.catapult.seeker.buscar.Tiendas
import com.catapult.seeker.datos.Categoria
import com.catapult.seeker.datos.Ajustes
import com.catapult.seeker.trabajo.Programador
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantallaAjustes(atras: () -> Unit) {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    val a = remember { Ajustes.actual }

    var intervalo by remember { mutableStateOf(a.intervaloHoras) }
    var bajada by remember { mutableStateOf(a.bajadaMinima.toFloat()) }
    var wifi by remember { mutableStateOf(a.soloConWifi) }
    var apagadas by remember { mutableStateOf(a.tiendasApagadas) }
    var extra by remember { mutableStateOf(a.tiendasExtra.joinToString("\n")) }
    var excluir by remember { mutableStateOf(a.excluir.joinToString(", ")) }
    var claves by remember { mutableStateOf(ServicioIA.entries.associateWith { IA.clave(a, it) }) }
    var tavily by remember { mutableStateOf(a.claveTavily) }
    var pruebas by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var travelpayouts by remember { mutableStateOf(a.tokenTravelpayouts) }
    var ryanair by remember { mutableStateOf(a.usarRyanair) }

    fun guardar() {
        val nuevos = Ajustes.Valores(
            intervaloHoras = intervalo,
            bajadaMinima = bajada.toInt(),
            tiendasApagadas = apagadas,
            tiendasExtra = extra.split('\n', ',', ' ').map { it.trim().lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/') }.filter { '.' in it },
            excluir = excluir.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() },
            claveGemini = claves[ServicioIA.GEMINI].orEmpty(),
            clavesIA = claves.filterKeys { it != ServicioIA.GEMINI }.mapKeys { it.key.name }.filterValues { it.isNotBlank() },
            claveTavily = tavily,
            tokenTravelpayouts = travelpayouts,
            usarRyanair = ryanair,
            soloConWifi = wifi,
        )
        val reprogramar = nuevos.intervaloHoras != a.intervaloHoras || nuevos.soloConWifi != a.soloConWifi
        Ajustes.guardar(nuevos)
        if (reprogramar) Programador.programar(contexto, reiniciar = true)
        atras()
    }

    fun abrir(url: String) = runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = { IconButton(onClick = atras) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") } },
                actions = { TextButton(onClick = ::guardar) { Text("Guardar") } },
            )
        },
    ) { margen ->
        Column(
            Modifier.fillMaxSize().padding(margen).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Titulo("Cada cuánto buscar")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ajustes.INTERVALOS.forEach { h ->
                    FilterChip(selected = intervalo == h, onClick = { intervalo = h }, label = { Text(if (h < 24) "$h h" else "${h / 24} día${if (h > 24) "s" else ""}") })
                }
            }
            Interruptor("Solo con wifi", wifi) { wifi = it }
            Text(
                "Android puede retrasar un poco las revisiones para ahorrar batería. HyperOS: activa «Inicio automático» " +
                    "y batería «Sin restricciones» para Seeker, o no revisará con la app cerrada.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = {
                runCatching {
                    contexto.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${contexto.packageName}")))
                }
            }) { Text("Abrir ajustes de la app") }

            HorizontalDivider()
            Titulo("Cuándo avisar")
            Text("Bajada mínima para avisar: ${bajada.toInt()} %", style = MaterialTheme.typography.bodyLarge)
            Slider(bajada, { bajada = it }, valueRange = 1f..20f, steps = 18)
            Text(
                "Avisa al bajar de tu precio objetivo, al marcar un mínimo histórico o al bajar este porcentaje desde la revisión anterior.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()
            Titulo("Tiendas fiables")
            Text(
                "Cada producto se busca en las tiendas de su tipo. Solo se cuentan precios de estas webs; toca una para no usarla. " +
                    "Las marcadas con * bloquean a las apps: se llega a ellas por Bing y, con una IA (abajo), mucho mejor.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Para todo", style = MaterialTheme.typography.labelLarge)
            ChipsTiendas(Tiendas.TODAS.filter { it.categorias.isEmpty() }, apagadas) { apagadas = it }
            Categoria.entries.filter { it != Categoria.OTROS }.forEach { c ->
                Text("${c.emoji} ${c.nombre}", style = MaterialTheme.typography.labelLarge)
                ChipsTiendas(Tiendas.TODAS.filter { c in it.categorias }, apagadas) { apagadas = it }
            }
            OutlinedTextField(
                extra, { extra = it }, Modifier.fillMaxWidth(), minLines = 2,
                label = { Text("Otras tiendas de confianza (opcional)") },
                supportingText = { Text("Una web por línea (tienda.es). Se buscan por Bing para todos los tipos") },
            )
            OutlinedTextField(
                excluir, { excluir = it }, Modifier.fillMaxWidth(), minLines = 2,
                label = { Text("Descartar resultados que lleven") },
                supportingText = { Text("Separadas por comas: accesorios, segunda mano…") },
            )

            HorizontalDivider()
            Titulo("IA para buscar (opcional, gratis)")
            Text(
                "Llegan a las tiendas que bloquean a la app y a vuelos de todas las aerolíneas. Solo se usan cuando las " +
                    "tiendas dan poco, y en orden: primero las que buscan en internet (Gemini, Mistral); si no encuentran " +
                    "nada, Tavily busca en las tiendas fiables y la primera IA con clave lee los resultados. " +
                    "Los precios de productos se comprueban en la propia página. Basta con una; cuantas más, mejor.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var importado by remember { mutableStateOf<String?>(null) }
            OutlinedButton(onClick = {
                val de = IA.clavesDeChupChup(contexto)
                importado = if (de.isEmpty()) {
                    "No se han encontrado claves. Hace falta Chup Chup actualizada (build con «claves compartidas») y alguna clave puesta en ella."
                } else {
                    claves = claves + de
                    pruebas = emptyMap()
                    "✔ Importadas: ${de.keys.joinToString { it.nombre }}. Pulsa «Guardar» arriba."
                }
            }) { Text("Importar claves de Chup Chup") }
            importado?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            ServicioIA.entries.forEach { srv ->
                TarjetaClave(
                    titulo = srv.nombre + if (srv.buscaEnInternet) " · busca en internet" else "",
                    detalle = srv.detalle,
                    clave = claves[srv].orEmpty(),
                    cambiar = { claves = claves + (srv to it.trim()); pruebas = pruebas - srv.name },
                    prueba = pruebas[srv.name],
                    cupo = Cupo.deServicio(srv),
                    conseguir = { abrir(srv.webClave) },
                    probar = {
                        pruebas = pruebas + (srv.name to "Probando…")
                        alcance.launch {
                            val r = runCatching { IA.probar(srv, claves[srv].orEmpty()) }.getOrElse { "✖ ${it.message}" }
                            pruebas = pruebas + (srv.name to r)
                        }
                    },
                )
            }
            TarjetaClave(
                titulo = "Tavily · buscador para las IAs",
                detalle = "1.000 búsquedas gratis al mes, sin tarjeta. Busca dentro de las tiendas fiables (también las que " +
                    "bloquean a la app) y se lo pasa a la primera IA con clave para que saque el precio.",
                clave = tavily,
                cambiar = { tavily = it.trim(); pruebas = pruebas - "tavily" },
                prueba = pruebas["tavily"],
                cupo = Cupo.Clave.TAVILY,
                conseguir = { abrir("https://app.tavily.com/") },
                probar = {
                    pruebas = pruebas + ("tavily" to "Probando…")
                    alcance.launch {
                        pruebas = pruebas + ("tavily" to runCatching { IA.probarTavily(tavily) }.getOrElse { "✖ ${it.message}" })
                    }
                },
            )

            HorizontalDivider()
            Titulo("Vuelos")
            Interruptor("Ryanair (sin cuenta)", ryanair) { ryanair = it }
            Text(
                "Travelpayouts (Aviasales) da precios de todas las aerolíneas con un token gratis: regístrate en " +
                    "travelpayouts.com y cópialo de «Perfil › API token».",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                travelpayouts, { travelpayouts = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Token de Travelpayouts") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
            OutlinedButton(onClick = { abrir("https://www.travelpayouts.com/") }) { Text("Abrir Travelpayouts") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TarjetaClave(
    titulo: String, detalle: String, clave: String, cambiar: (String) -> Unit,
    prueba: String?, conseguir: () -> Unit, probar: () -> Unit, cupo: Cupo.Clave? = null,
) {
    androidx.compose.material3.Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall)
            Text(detalle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                clave, cambiar, Modifier.fillMaxWidth(), label = { Text("Clave") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = conseguir) { Text("Conseguir clave") }
                OutlinedButton(enabled = clave.isNotBlank(), onClick = probar) { Text("Probar") }
            }
            prueba?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (cupo != null && clave.isNotBlank()) Medidor(cupo, prueba)
        }
    }
}

/** Barra de lo que le queda a una IA hoy (o este mes, Tavily). */
@Composable
private fun Medidor(c: Cupo.Clave, refrescar: Any?) {
    // Se vuelve a leer al entrar, tras «Probar» y cada minuto (por si una revisión en segundo plano gasta).
    var tic by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tic++ } }
    val e = remember(refrescar, tic) { Cupo.estado(c) }
    val periodo = if (c.mensual) "este mes" else "hoy"
    val color = when {
        e.agotada -> MaterialTheme.colorScheme.error
        (e.fraccion ?: 1f) < 0.2f -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(c.nombre, style = MaterialTheme.typography.labelMedium)
        val f = e.fraccion
        if (f != null) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { f }, modifier = Modifier.fillMaxWidth().height(8.dp), color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {},
            )
        } else {
            // Límite aún desconocido: barra llena (hay cupo) hasta que se agote la primera vez.
            androidx.compose.material3.LinearProgressIndicator(
                progress = { 1f }, modifier = Modifier.fillMaxWidth().height(8.dp),
                color = color.copy(alpha = 0.45f), trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {},
            )
        }
        val hasta = java.time.Instant.ofEpochMilli(e.agotadaHasta).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM, H:mm", java.util.Locale("es", "ES")))
        Text(
            when {
                e.agotada -> "Agotado · vuelve el $hasta"
                e.quedan != null && e.limite != null ->
                    "Quedan ${e.quedan} de ${e.limite} $periodo" + if (e.exacto) "" else " (aprox.: cuenta de Seeker)"
                else -> "${e.usadas} usadas $periodo · el límite se sabrá cuando se agote la primera vez"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsTiendas(lista: List<Tiendas.Tienda>, apagadas: Set<String>, cambiar: (Set<String>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        lista.forEach { t ->
            val activa = t.dominio !in apagadas
            FilterChip(
                selected = activa,
                onClick = { cambiar(if (activa) apagadas + t.dominio else apagadas - t.dominio) },
                label = { Text(t.nombre + if (t.modo == Tiendas.Modo.BING) " *" else "") },
            )
        }
    }
}

@Composable
private fun Titulo(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
