package com.atajosbotones.app.tesela.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.atajosbotones.app.R
import com.atajosbotones.app.tesela.RegistroErrores
import com.atajosbotones.app.tesela.Tesela
import com.atajosbotones.app.tesela.datos.AlmacenTiempo
import com.atajosbotones.app.tesela.datos.ModoUbicacion
import com.atajosbotones.app.tesela.datos.Paleta
import com.atajosbotones.app.tesela.datos.Paletas
import com.atajosbotones.app.tesela.datos.Ubicacion
import com.atajosbotones.app.tesela.trabajo.ServicioTiempo
import com.atajosbotones.app.tesela.widgets.Actualizador
import com.atajosbotones.app.tesela.widgets.TipoWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var seccion by mutableStateOf(SECCION_WIDGETS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent?.getStringExtra(EXTRA_SECCION)?.let { seccion = it }
        val errorPrevio = runCatching { RegistroErrores.leer(this) }.getOrNull()
        setContent {
            TemaTesela {
                var error by remember { mutableStateOf(errorPrevio) }
                val e = error
                if (e != null) {
                    PantallaError(e) {
                        RegistroErrores.borrar(this@MainActivity)
                        error = null
                    }
                } else {
                    Principal(seccion = seccion, onSeccion = { seccion = it })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_SECCION)?.let { seccion = it }
    }

    override fun onResume() {
        super.onResume()
        val contexto = applicationContext
        runCatching { Actualizador.ponerAlDia(contexto) }
            .onFailure { android.util.Log.w("Tesela", "ponerAlDia", it) }
        com.atajosbotones.app.tesela.datos.Actividad.alVolver(contexto)
        Tesela.alcance.launch(Dispatchers.IO) {
            // Con la app en primer plano sí se puede leer la ubicación: se aprovecha para refrescar el tiempo.
            val ahora = System.currentTimeMillis()
            val automatica = AlmacenTiempo.modo(contexto) == ModoUbicacion.AUTOMATICA
            val ubicacionVieja = ahora - AlmacenTiempo.momentoLugar(contexto) > 15 * 60_000L
            val lectura = AlmacenTiempo.lectura(contexto)
            val lecturaVieja = lectura == null || lectura.horas.isEmpty() || ahora - lectura.momento > 30 * 60_000L
            when {
                automatica && Ubicacion.tienePermiso(contexto) && ubicacionVieja ->
                    ServicioTiempo.actualizar(contexto, buscarUbicacion = true)
                lecturaVieja && AlmacenTiempo.lugar(contexto) != null ->
                    ServicioTiempo.actualizar(contexto, buscarUbicacion = false)
                else -> Actualizador.actualizarTodos(contexto)
            }
        }
    }

    companion object {
        const val EXTRA_SECCION = "seccion"
        const val SECCION_WIDGETS = "widgets"
        const val SECCION_TIEMPO = "tiempo"
        const val SECCION_AJUSTES = "ajustes"
    }
}

/** Qué se está editando: un widget colocado (con id) o la paleta predeterminada (id nulo). */
private data class Edicion(val widgetId: Int?, val tipo: TipoWidget, val paleta: Paleta)

private data class Pestana(val clave: String, val titulo: String, val icono: @Composable () -> Unit)

private val PESTANAS = listOf(
    Pestana(MainActivity.SECCION_WIDGETS, "Widgets", { Icon(Icons.Filled.Home, contentDescription = null) }),
    Pestana(MainActivity.SECCION_TIEMPO, "Tiempo", {
        Icon(painterResource(R.drawable.tesela_ic_t_sol_nube), contentDescription = null)
    }),
    Pestana(MainActivity.SECCION_AJUSTES, "Ajustes", { Icon(Icons.Filled.Settings, contentDescription = null) }),
)

@Composable
private fun Principal(seccion: String, onSeccion: (String) -> Unit) {
    val contexto = androidx.compose.ui.platform.LocalContext.current
    var edicion by remember { mutableStateOf<Edicion?>(null) }
    var refresco by remember { mutableIntStateOf(0) }

    LifecycleResumeEffect(Unit) {
        refresco++
        onPauseOrDispose { }
    }

    val e = edicion
    if (e != null) {
        BackHandler { edicion = null }
        EditorWidget(
            titulo = if (e.widgetId == null) "Paleta predeterminada" else "Colores del widget",
            tipo = e.tipo,
            paletaInicial = e.paleta,
            permitirCambiarVista = e.widgetId == null,
            onCancelar = { edicion = null },
            onGuardar = { p ->
                if (e.widgetId != null) {
                    val id: Int = e.widgetId
                    Paletas.guardar(contexto, id, p)
                    Tesela.alcance.launch(Dispatchers.IO) { Actualizador.actualizar(contexto, id, e.tipo) }
                } else {
                    Paletas.guardarPredeterminada(contexto, p)
                    Actualizador.actualizarTodosEnSegundoPlano(contexto)
                }
                edicion = null
                refresco++
            },
        )
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    PESTANAS.forEach { p ->
                        NavigationBarItem(
                            selected = seccion == p.clave,
                            onClick = { onSeccion(p.clave) },
                            icon = p.icono,
                            label = { Text(p.titulo) },
                        )
                    }
                }
            },
        ) { relleno ->
            when (seccion) {
                MainActivity.SECCION_TIEMPO -> PantallaTiempo(relleno)
                MainActivity.SECCION_AJUSTES -> PantallaAjustes(refresco, relleno) {
                    edicion = Edicion(null, TipoWidget.RELOJ_TIEMPO_ANCHO, Paletas.predeterminada(contexto))
                }
                else -> PantallaWidgets(refresco, relleno) { w ->
                    edicion = Edicion(w.id, w.tipo, Paletas.de(contexto, w.id, w.tipo))
                }
            }
        }
    }
}
