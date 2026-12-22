package com.atajosbotones.app.tesela.ui

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.BuildConfig
import com.atajosbotones.app.tesela.datos.Paletas
import com.atajosbotones.app.tesela.widgets.Actualizador
import com.atajosbotones.app.tesela.widgets.Familia
import com.atajosbotones.app.tesela.widgets.TipoWidget
import com.atajosbotones.app.tesela.widgets.WidgetColocado

// ---------------------------------------------------------------- Widgets

@Composable
fun PantallaWidgets(
    refresco: Int,
    relleno: PaddingValues,
    onEditar: (WidgetColocado) -> Unit,
) {
    val contexto = LocalContext.current
    val colocados = remember(refresco) { Actualizador.colocados(contexto) }
    val predeterminada = remember(refresco) { Paletas.predeterminada(contexto) }
    val gestor = remember { AppWidgetManager.getInstance(contexto) }
    val puedeAnclar = remember { gestor?.isRequestPinAppWidgetSupported == true }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = relleno.calculateTopPadding() + 16.dp,
            bottom = relleno.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Widgets", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Widgets de calendario, reloj y actividad con tus colores.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item { Seccion("En tu pantalla de inicio (${colocados.size})") }
        if (colocados.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "Aún no has colocado ningún widget. Mantén pulsado un hueco libre del escritorio → " +
                            "«Widgets» → «Catapult», o usa «Añadir» en el catálogo de abajo.",
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
        items(colocados, key = { "w${it.id}" }) { w ->
            TarjetaWidget(
                tipo = w.tipo,
                paletaDe = { Paletas.de(contexto, w.id, w.tipo) },
                refresco = refresco,
            ) {
                Button(onClick = { onEditar(w) }) {
                    Icon(Icons.Filled.Edit, contentDescription = null)
                    Text("  Editar colores")
                }
            }
        }

        Familia.entries.forEach { familia ->
            item { Seccion("Catálogo · ${familia.titulo}") }
            items(TipoWidget.entries.filter { it.familia == familia }, key = { "t${it.name}" }) { tipo ->
                TarjetaWidget(tipo = tipo, paletaDe = { if (tipo.usaActividad) Paletas.deTipo(contexto, tipo) else predeterminada }, refresco = refresco) {
                    if (puedeAnclar) {
                        OutlinedButton(onClick = {
                            val ok = runCatching {
                                gestor.requestPinAppWidget(ComponentName(contexto, tipo.clase), null, null)
                            }.getOrDefault(false)
                            if (!ok) {
                                Toast.makeText(
                                    contexto,
                                    "Tu launcher no permite añadirlo desde aquí: hazlo desde el menú de widgets",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("  Añadir")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Seccion(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun TarjetaWidget(
    tipo: TipoWidget,
    paletaDe: () -> com.atajosbotones.app.tesela.datos.Paleta,
    refresco: Int,
    acciones: @Composable () -> Unit,
) {
    val contexto = LocalContext.current
    val paleta = remember(tipo, refresco) { paletaDe() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            VistaPreviaWidget(tipo, paleta)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tipo.nombre(contexto), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${tipo.descripcion(contexto)} · ${tipo.celdasAncho}×${tipo.celdasAlto}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                acciones()
            }
        }
    }
}

// ---------------------------------------------------------------- Tiempo

@Composable
fun PantallaTiempo(relleno: PaddingValues) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(relleno)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Tiempo", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        SeccionUbicacion()
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Titulo("Cómo funciona")
                Text(
                    "• Cada 30 minutos (con conexión) se consulta Open-Meteo, gratis y sin cuenta.\n" +
                        "• En modo automático, la ubicación aproximada se toma al abrir Widgets; " +
                        "no se usa el permiso de ubicación en segundo plano.\n" +
                        "• Al tocar el tiempo en un widget se abre el tiempo de Google.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Ajustes

@Composable
fun PantallaAjustes(refresco: Int, relleno: PaddingValues, onEditarPredeterminada: () -> Unit) {
    val contexto = LocalContext.current
    val predeterminada = remember(refresco) { Paletas.predeterminada(contexto) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(relleno)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Titulo("Paleta predeterminada")
                Text(
                    "La usan los widgets nuevos y los que no tienen colores propios.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                VistaPreviaWidget(TipoWidget.RELOJ_TIEMPO_ANCHO, predeterminada)
                Button(onClick = onEditarPredeterminada) { Text("Editar paleta predeterminada") }
            }
        }

        SeccionPermisoCalendario()
        SeccionActividad()

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Titulo("Xiaomi / HyperOS")
                Text(
                    "Para que el tiempo se actualice solo, activa «Inicio automático» y pon el ahorro de " +
                        "batería de Catapult en «Sin restricciones». El reloj y la fecha funcionan siempre.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = {
                    contexto.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${contexto.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }) { Text("Abrir ajustes de la app") }
            }
        }

        OutlinedButton(onClick = {
            Actualizador.ponerAlDia(contexto)
            Actualizador.actualizarTodosEnSegundoPlano(contexto)
            Toast.makeText(contexto, "Widgets actualizados", Toast.LENGTH_SHORT).show()
        }) { Text("Redibujar todos los widgets") }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Titulo("Acerca de")
                Text("Catapult ${BuildConfig.VERSION_NAME}")
                Text(
                    "Datos meteorológicos: Open-Meteo.com, licencia CC BY 4.0. Solo se envían coordenadas " +
                        "redondeadas (unos 1–2 km) o el nombre de la ciudad que busques. Sin cuentas ni analítica. " +
                        "Los eventos del calendario y los datos de actividad nunca salen del móvil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Error previo

/** Se muestra al abrir la app si la vez anterior se cerró por un error, para poder copiarlo. */
@Composable
fun PantallaError(detalle: String, onContinuar: () -> Unit) {
    val contexto = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Los widgets se cerraron la última vez", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Copia el error y pégaselo a quien te ayuda con la app. No contiene datos personales, " +
                "solo información técnica.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                val portapapeles = contexto.getSystemService(ClipboardManager::class.java)
                portapapeles?.setPrimaryClip(ClipData.newPlainText("Error de Tesela", detalle))
                Toast.makeText(contexto, "Error copiado", Toast.LENGTH_SHORT).show()
            }) { Text("Copiar error") }
            OutlinedButton(onClick = onContinuar) { Text("Continuar") }
        }
        Card(Modifier.fillMaxWidth()) {
            Text(
                detalle,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}
