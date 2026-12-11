package com.atajosbotones.app.escudomas

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.diablo.Consola
import com.atajosbotones.app.diablo.ModoDiablo
import com.atajosbotones.app.escudo.EscudoVpn
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.ui.DialogoOpciones
import com.atajosbotones.app.ui.Tarjeta
import com.atajosbotones.app.ui.TemaAtajos
import com.atajosbotones.app.ui.TextoSecundario
import com.atajosbotones.app.ui.rememberAlVolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Herramientas avanzadas» de Escudo (solo en Catapult): cortafuegos, DNS privado y servicios de Xiaomi. */
class HerramientasEscudoActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemaAtajos {
                Scaffold(topBar = { TopAppBar(title = { Text("Escudo · herramientas avanzadas") }) }) { r ->
                    Column(Modifier.padding(r)) { PantallaHerramientas() }
                }
            }
        }
    }
}

private data class AppInstalada(val nombre: String, val paquete: String)

@Composable
private fun PantallaHerramientas() {
    val c = LocalContext.current
    val alVolver = rememberAlVolver()
    val ambito = rememberCoroutineScope()
    var refresco by remember { mutableIntStateOf(0) }
    val shizuku = remember(alVolver, refresco) { Consola.estado(c) }
    var trabajando by remember { mutableStateOf(false) }

    /** Ejecuta [accion] fuera del hilo principal y enseña el error, si lo hay. */
    fun hacer(accion: () -> String?) {
        if (trabajando) return
        trabajando = true
        ambito.launch {
            val error = withContext(Dispatchers.IO) {
                try {
                    accion()
                } catch (e: Throwable) {
                    e.message ?: e.javaClass.simpleName
                }
            }
            trabajando = false
            refresco++
            if (error != null) Toast.makeText(c, error, Toast.LENGTH_LONG).show()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (shizuku != Consola.Estado.LISTO) {
            Tarjeta("Shizuku", destacada = true) {
                TextoSecundario(
                    "El cortafuegos y los servicios de Xiaomi necesitan Shizuku en marcha " +
                        (if (Funciones.extras) "(el mismo del #ModoDiablo). " else "(si no lo está, abre Shizuku e inícialo). ") +
                        "El DNS privado funciona también sin él.",
                )
                when (shizuku) {
                    Consola.Estado.SIN_PERMISO -> Button(onClick = { Consola.pedirPermiso() }) { Text("Dar permiso a Catapult") }
                    else -> Button(onClick = { Consola.abrirShizuku(c) }) { Text("Abrir Shizuku") }
                }
            }
        }
        TarjetaCortafuegos(refresco, ::hacer)
        TarjetaDns(refresco, ::hacer)
        TarjetaXiaomi(refresco, ::hacer)
    }
}

@Composable
private fun TarjetaCortafuegos(refresco: Int, hacer: (() -> String?) -> Unit) {
    val c = LocalContext.current
    val lista = remember(refresco) { EscudoMas.sinInternet(c) }
    var elegir by remember { mutableStateOf(false) }
    Tarjeta("Cortafuegos por app") {
        if (!EscudoMas.cortafuegosDisponible) {
            TextoSecundario("Necesita Android 13 o superior.")
            return@Tarjeta
        }
        TextoSecundario(
            "Estas apps se quedan sin internet, sin VPN. Útil para juegos sin conexión con anuncios o apps que " +
                "mandan datos. Android lo olvida al reiniciar: Catapult lo vuelve a poner al arrancar Shizuku.",
        )
        lista.sortedBy { ModoDiablo.nombreDe(c, it).lowercase() }.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ModoDiablo.nombreDe(c, p), Modifier.weight(1f))
                IconButton(onClick = { hacer { EscudoMas.cortar(c, p, cortar = false) } }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Devolver internet")
                }
            }
        }
        OutlinedButton(onClick = { elegir = true }) { Text("Quitar internet a una app") }
    }
    if (elegir) {
        var apps by remember { mutableStateOf<List<AppInstalada>>(emptyList()) }
        LaunchedEffect(Unit) {
            apps = withContext(Dispatchers.IO) {
                val pm = c.packageManager
                val lanzables = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .map { AppInstalada(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
                val sistema = pm.getInstalledApplications(0)
                    .filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 && (it.packageName.startsWith("com.miui.") || it.packageName.startsWith("com.xiaomi.")) }
                    .map { AppInstalada(pm.getApplicationLabel(it).toString() + " (sistema)", it.packageName) }
                (lanzables + sistema)
                    .filter { it.paquete != c.packageName && it.paquete !in lista && it.paquete != "com.google.android.gms" }
                    .distinctBy { it.paquete }
                    .sortedBy { it.nombre.lowercase() }
            }
        }
        DialogoOpciones(
            titulo = "Sin internet",
            opciones = apps,
            texto = { it.nombre },
            alElegir = { a ->
                elegir = false
                hacer { EscudoMas.cortar(c, a.paquete, cortar = true) }
            },
            alCerrar = { elegir = false },
        )
    }
}

@Composable
private fun TarjetaDns(refresco: Int, hacer: (() -> String?) -> Unit) {
    val c = LocalContext.current
    val actual = remember(refresco) { EscudoMas.dnsActual(c) }
    val conocido = EscudoMas.PROVEEDORES.firstOrNull { !it.servidor.isNullOrEmpty() && it.servidor == actual }
    var propio by remember(refresco) { mutableStateOf(if (actual != null && conocido == null) actual else "") }
    Tarjeta("DNS privado del sistema") {
        TextoSecundario(
            "Bloquea anuncios con un DNS de fuera, sin VPN y con menos batería que Escudo, pero con las listas del " +
                "proveedor (sin tu registro ni tus dominios). Usa uno u otro: con el DNS privado puesto, Escudo deja " +
                "de ver las consultas.",
        )
        if (actual != null && EscudoVpn.activo) {
            TextoSecundario("⚠ Escudo y el DNS privado están encendidos a la vez: manda el DNS privado.")
        }
        EscudoMas.PROVEEDORES.forEach { prov ->
            val elegido = when {
                prov.servidor == null -> actual == null
                prov.servidor.isEmpty() -> actual != null && conocido == null
                else -> prov.servidor == actual
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = elegido, onClick = {
                    when {
                        prov.servidor == null -> hacer { EscudoMas.ponerDns(c, null) }
                        prov.servidor.isNotEmpty() -> hacer { EscudoMas.ponerDns(c, prov.servidor) }
                        propio.isNotBlank() -> hacer { EscudoMas.ponerDns(c, propio) }
                    }
                })
                Column(Modifier.weight(1f)) {
                    Text(prov.nombre)
                    TextoSecundario(prov.explicacion)
                }
            }
        }
        OutlinedTextField(
            value = propio,
            onValueChange = { propio = it },
            label = { Text("Servidor propio (opción «Otro»)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { if (propio.isNotBlank()) hacer { EscudoMas.ponerDns(c, propio) } }) { Text("Usar este servidor") }
    }
}

@Composable
private fun TarjetaXiaomi(refresco: Int, hacer: (() -> String?) -> Unit) {
    val c = LocalContext.current
    Tarjeta("Servicios de anuncios de Xiaomi") {
        TextoSecundario(
            "Desactivar no es desinstalar: la app se queda dormida y se puede volver a activar aquí al momento. " +
                "La tienda de Temas sigue funcionando; si algo falla, vuelve a activar el último que hayas tocado.",
        )
        EscudoMas.SERVICIOS_XIAOMI.forEach { s ->
            val estado = remember(refresco) { EscudoMas.estado(c, s.paquete) }
            if (estado == EscudoMas.EstadoServicio.NO_EXISTE) return@forEach
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.nombre)
                    TextoSecundario("${estado.texto} · ${s.explicacion}")
                }
                Switch(
                    checked = estado == EscudoMas.EstadoServicio.ACTIVO,
                    onCheckedChange = { activar -> hacer { EscudoMas.activarServicio(c, s.paquete, activar) } },
                )
            }
        }
        if (EscudoMas.SERVICIOS_XIAOMI.all { EscudoMas.estado(c, it.paquete) == EscudoMas.EstadoServicio.NO_EXISTE }) {
            TextoSecundario("Ninguno está en este móvil.")
        }
    }
}
