package com.atajosbotones.app.ui

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.logica.Permisos
import com.atajosbotones.app.logica.Requisito

@Composable
fun PantallaPermisos() {
    val contexto = LocalContext.current
    val vuelta = rememberAlVolver()
    val accesibilidad = remember(vuelta) { Permisos.accesibilidad(contexto) }
    val dnd = remember(vuelta) { Permisos.noMolestar(contexto) }
    val bateria = remember(vuelta) { Permisos.sinOptimizacionBateria(contexto) }
    val xiaomi = Permisos.esXiaomi
    fun abrir(intents: List<Intent>) = Permisos.abrir(contexto, intents)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Guía de permisos", style = MaterialTheme.typography.headlineSmall)
                TextoSecundario(
                    "La app no usa Internet: tus atajos no salen del móvil. Estos permisos son los que necesita " +
                        "para leer los botones y hacer las acciones.",
                )
            }
        }

        item {
            ItemPermiso(
                "1. Servicio de accesibilidad (imprescindible)",
                accesibilidad,
                "Es lo que permite leer los botones de volumen. Busca «Clic Clac» en Accesibilidad " +
                    (if (xiaomi) "(en HyperOS: Ajustes › Ajustes adicionales › Accesibilidad › Apps descargadas) " else "") +
                    "y actívalo.",
            ) {
                Button(onClick = { abrir(Permisos.intentsAccesibilidad(contexto)) }) { Text("Abrir Accesibilidad") }
            }
        }

        if (!accesibilidad && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Tarjeta("¿Sale «Ajuste restringido» o el interruptor está gris?") {
                    Text(
                        "Android bloquea la accesibilidad a las apps instaladas desde un APK (fuera de Play). Para desbloquearlo:",
                    )
                    TextoSecundario(
                        "1. Intenta activar el servicio una vez (verás el aviso de ajuste restringido).\n" +
                            "2. Abre la información de la app (botón de abajo).\n" +
                            "3. Toca el menú ⋮ de arriba a la derecha › «Permitir ajustes restringidos» y confirma con tu PIN o huella.\n" +
                            "4. Vuelve a Accesibilidad y actívalo.\n" +
                            (if (xiaomi) "En HyperOS el menú ⋮ está en Ajustes › Apps › Administrar apps › Clic Clac. " +
                                "En algunas versiones tienes que esperar unos segundos en el aviso antes de poder aceptar." else ""),
                    )
                    OutlinedButton(onClick = { abrir(listOf(Permisos.intentInfoApp(contexto))) }) {
                        Text("Abrir información de la app")
                    }
                }
            }
        }

        item {
            ItemPermiso(
                "2. Acceso a «No molestar» (opcional)",
                dnd,
                "Solo hace falta si un atajo activa No molestar o pone el móvil en silencio.",
            ) {
                OutlinedButton(onClick = { abrir(Permisos.intentsNoMolestar()) }) { Text("Conceder") }
            }
        }

        item {
            ItemPermiso(
                "3. Sin optimización de batería",
                bateria,
                "Evita que el sistema duerma la app y el servicio deje de responder.",
            ) {
                OutlinedButton(onClick = { abrir(Permisos.intentsOptimizacionBateria(contexto)) }) { Text("Permitir") }
            }
        }

        item {
            TarjetaRequisitos(
                requisitos = listOf(
                    Requisito.NOTIFICACIONES,
                    Requisito.UBICACION,
                    Requisito.UBICACION_SIEMPRE,
                    Requisito.BLUETOOTH,
                    Requisito.ALARMAS,
                    Requisito.AJUSTES_SISTEMA,
                ),
                titulo = "4. Rutinas automáticas (según las que uses)",
                mostrarConcedidos = true,
            )
        }

        item {
            Tarjeta(if (xiaomi) "Xiaomi / HyperOS: ajustes extra" else "Si tu móvil es Xiaomi, Redmi o POCO") {
                TextoSecundario(
                    "HyperOS cierra los servicios en segundo plano con mucha facilidad. Si los atajos dejan de " +
                        "funcionar al rato, revisa estos cuatro puntos:",
                )
                PasoXiaomi(
                    "Inicio automático",
                    "Actívalo para «Clic Clac», así el servicio vuelve tras reiniciar el móvil.",
                    "Abrir inicio automático",
                ) { abrir(Permisos.intentsInicioAutomatico(contexto)) }
                PasoXiaomi(
                    "Ahorro de batería: «Sin restricciones»",
                    "En la información de la app › Ahorro de batería, elige «Sin restricciones».",
                    "Abrir ahorro de batería",
                ) { abrir(Permisos.intentsAhorroBateriaXiaomi(contexto)) }
                PasoXiaomi(
                    "Otros permisos",
                    "Activa «Mostrar ventanas emergentes mientras se ejecuta en segundo plano» (sin esto no se " +
                        "abren apps desde los botones) y «Mostrar en la pantalla de bloqueo».",
                    "Abrir otros permisos",
                ) { abrir(Permisos.intentsOtrosPermisosXiaomi(contexto)) }
                PasoXiaomi(
                    "Bloquear en recientes",
                    "Abre las apps recientes, mantén pulsada la tarjeta de «Clic Clac» y toca el candado.",
                    null,
                ) {}
            }
        }

        item {
            Tarjeta("Para pagar con Google Wallet") {
                Text(
                    "HyperOS ya trae un atajo propio que funciona incluso con la pantalla apagada: pulsar dos " +
                        "veces el botón de encendido. Búscalo en Ajustes escribiendo «botón de encendido» o " +
                        "«Wallet» (suele estar en Ajustes adicionales › Atajos de gestos).",
                )
                TextoSecundario(
                    "También puedes crear aquí un atajo «Abrir Google Wallet» con los botones de volumen: " +
                        "funciona con la pantalla encendida y, si el móvil está bloqueado, te pide la huella antes.",
                )
                OutlinedButton(onClick = { abrir(Permisos.intentsGestosXiaomi()) }) { Text("Abrir Ajustes") }
            }
        }

        item {
            Tarjeta("Lo que Android no permite") {
                TextoSecundario(
                    "• Con la pantalla apagada, Android no entrega los botones a las apps: los atajos funcionan " +
                        "con la pantalla encendida (también en la pantalla de bloqueo).\n" +
                        "• El botón de encendido no se puede usar en atajos.\n" +
                        "• Durante una llamada o mientras suena el teléfono, los botones hacen lo de siempre.\n" +
                        "• Los accesos directos que salen al mantener pulsado un icono solo los puede abrir el launcher.",
                )
            }
        }
    }
}

@Composable
private fun ItemPermiso(titulo: String, concedido: Boolean, detalle: String, boton: @Composable () -> Unit) {
    Tarjeta(titulo) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (concedido) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (concedido) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.width(8.dp))
            Text(if (concedido) "Concedido" else "Pendiente")
        }
        TextoSecundario(detalle)
        if (!concedido) boton()
    }
}

@Composable
private fun PasoXiaomi(titulo: String, detalle: String, boton: String?, alPulsar: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleSmall)
        TextoSecundario(detalle)
        if (boton != null) OutlinedButton(onClick = alPulsar) { Text(boton) }
    }
}
