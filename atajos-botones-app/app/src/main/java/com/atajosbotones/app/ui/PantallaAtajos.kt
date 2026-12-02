package com.atajosbotones.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.atajosbotones.app.app
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.logica.Permisos
import com.atajosbotones.app.logica.Vigilante
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import com.atajosbotones.app.servicio.ServicioAtajos
import kotlinx.coroutines.launch

@Composable
fun PantallaAtajos(alEditar: (Long) -> Unit, alVerPermisos: () -> Unit) {
    val contexto = LocalContext.current
    val app = contexto.app
    val alcance = rememberCoroutineScope()
    val mapeos by app.repo.mapeos.collectAsStateWithLifecycle(initialValue = null)
    val ajustes by app.preferencias.ajustes.collectAsStateWithLifecycle(initialValue = null)
    val ultimo by ServicioAtajos.ultimoDisparo.collectAsStateWithLifecycle()
    val vuelta = rememberAlVolver()
    val servicioActivo = remember(vuelta) { Permisos.accesibilidad(contexto) }
    // Activado en Ajustes pero sin funcionar: el sistema lo ha parado (típico de HyperOS).
    var detenido by remember { mutableStateOf(false) }
    var compartiendo by remember { mutableStateOf(false) }
    if (compartiendo) DialogoCompartir(alCerrar = { compartiendo = false })
    LaunchedEffect(vuelta) {
        delay(1_500) // se da tiempo a que Android lo enlace al abrir la app
        detenido = Vigilante.estado(contexto) == Vigilante.Estado.DETENIDO
        if (detenido) Vigilante.reactivar(contexto)
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Clic Clac", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    BotonCompartir { compartiendo = true }
                }
            }

            if (servicioActivo && detenido) {
                item {
                    Tarjeta("El servicio de accesibilidad se ha parado", destacada = true) {
                        Text(
                            "Sale activado en Ajustes, pero el sistema lo ha detenido (HyperOS cierra las apps en " +
                                "segundo plano) y Android no lo vuelve a arrancar solo.",
                        )
                        TextoSecundario(
                            "Para reactivarlo: abre Accesibilidad, desactiva Clic Clac y vuelve a activarlo.\n" +
                                "Para que no se repita: pestaña Permisos › ajustes de Xiaomi (inicio automático, " +
                                "batería «Sin restricciones» y candado en recientes) y deja activado «Mantener " +
                                "Clic Clac activo» en Ajustes.",
                        )
                        Button(onClick = { Permisos.abrir(contexto, Permisos.intentsAccesibilidad(contexto)) }) {
                            Text("Abrir Accesibilidad")
                        }
                    }
                }
            }

            if (!servicioActivo) {
                item {
                    Tarjeta("El servicio de accesibilidad está desactivado", destacada = true) {
                        Text(
                            "Sin él, los botones de volumen no hacen nada. Los atajos sí funcionan " +
                                "desde Ajustes rápidos y el widget.",
                        )
                        Button(onClick = alVerPermisos) { Text("Ver la guía de permisos") }
                    }
                }
            }

            if (ajustes?.pausado == true) {
                item {
                    Tarjeta("Atajos en pausa", destacada = true) {
                        Text("Los botones de volumen funcionan como siempre.")
                        Button(onClick = { alcance.launch { app.preferencias.pausar(false) } }) {
                            Text("Reanudar")
                        }
                    }
                }
            }

            ultimo?.let { texto ->
                item { TextoSecundario("Último atajo reconocido: $texto") }
            }

            val lista = mapeos
            if (lista != null && lista.isEmpty()) {
                item {
                    Tarjeta("Aún no tienes atajos") {
                        Text("Pulsa «Nuevo atajo» y elige una combinación de botones y lo que debe hacer. Ideas:")
                        TextoSecundario(
                            "• Doble pulsación de Volumen − → abrir Google Wallet\n" +
                                "• Mantener Volumen + → linterna\n" +
                                "• Volumen + y − a la vez → No molestar + abrir la app de música\n" +
                                "• Secuencia ▲ ▼ ▲ → captura de pantalla",
                        )
                    }
                }
            }
            items(lista.orEmpty(), key = { it.id }) { m ->
                TarjetaMapeo(
                    mapeo = m,
                    alTocar = { alEditar(m.id) },
                    alActivar = { activo -> alcance.launch { app.repo.activar(m.id, activo) } },
                )
            }
        }

        ExtendedFloatingActionButton(
            onClick = { alEditar(0L) },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Nuevo atajo") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
private fun TarjetaMapeo(mapeo: Mapeo, alTocar: () -> Unit, alActivar: (Boolean) -> Unit) {
    Card(onClick = alTocar, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(mapeo.nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    mapeo.disparador?.descripcion ?: "Sin botón (Ajustes rápidos o widget)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(2.dp))
                TextoSecundario(
                    if (mapeo.pasos.isEmpty()) "Sin pasos" else mapeo.pasos.joinToString(" → ") { it.descripcion },
                )
            }
            Switch(checked = mapeo.activo, onCheckedChange = alActivar)
        }
    }
}
