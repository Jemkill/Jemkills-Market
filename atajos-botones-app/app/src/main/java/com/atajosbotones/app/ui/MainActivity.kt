package com.atajosbotones.app.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.atajosbotones.app.buscador.AjustesActivity
import com.atajosbotones.app.escudo.EscudoActivity
import com.atajosbotones.app.auriculares.Auriculares
import com.atajosbotones.app.auriculares.PantallaAuriculares
import com.atajosbotones.app.diablo.IconoDiablo
import com.atajosbotones.app.diablo.ModoDiablo
import com.atajosbotones.app.diablo.PantallaDiablo
import com.atajosbotones.app.reposo.PantallaReposo
import com.atajosbotones.app.reposo.Reposo
import androidx.compose.material.icons.filled.DateRange
import com.atajosbotones.app.iconos.PantallaIconos
import com.atajosbotones.app.led.PantallaLed
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.logica.MotorRutinas
import com.atajosbotones.app.shh.ui.LocalAbrirMenu
import com.atajosbotones.app.shh.ui.ShhDestinos
import com.atajosbotones.app.shh.ui.ShhRaiz
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val destino = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) destino.value = intent?.getStringExtra(EXTRA_ABRIR)
        setContent { TemaAtajos { AppRaiz(destino) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        destino.value = intent.getStringExtra(EXTRA_ABRIR)
    }

    companion object {
        const val EXTRA_ABRIR = "abrir"
        const val DESTINO_AJUSTES = "ajustes"
    }
}

/**
 * Apartados del menú lateral. Escudo y el Buscador tienen sus propias pantallas (sin Compose), así que
 * al elegirlos se abren a pantalla completa por encima y al volver atrás se regresa aquí.
 */
enum class Seccion(
    val titulo: String,
    val icono: ImageVector,
    val externa: Boolean = false,
    /** No va en la build del POCO (ver [Funciones]). */
    val extra: Boolean = false,
) {
    INICIO("Pantalla de inicio", Icons.Filled.Home, externa = true),
    ATAJOS("Atajos", Icons.Filled.PlayArrow),
    RUTINAS("Rutinas", Icons.Filled.Refresh),
    ICONOS("Iconos", Icons.Filled.Face),
    WIDGETS("Widgets", Icons.Filled.List, externa = true, extra = true),
    SHH("Shh", Icons.Filled.Notifications, extra = true),
    LED("LED", Icons.Filled.Star, extra = true),
    AURICULARES("Ecualizador", Icons.Filled.Favorite, extra = true),
    DIABLO("#ModoDiablo", IconoDiablo, extra = true),
    BLOQUEO("Pantalla de bloqueo", Icons.Filled.AccountBox, externa = true, extra = true),
    REPOSO("Reposo", Icons.Filled.DateRange, extra = true),
    POR_APP("Ajustes por app", Icons.Filled.Build, extra = true),
    NOTICIAS("Noticias", Icons.Filled.Email),
    ESCUDO("Escudo", Icons.Filled.Lock, externa = true),
    BUSCADOR("Buscador", Icons.Filled.Search, externa = true, extra = true),
    PERMISOS("Permisos", Icons.Filled.CheckCircle),
    AJUSTES("Ajustes", Icons.Filled.Settings);

    companion object {
        /** Las que salen en el menú de esta compilación. */
        val visibles: List<Seccion> get() = entries.filter { !it.extra || Funciones.extras }
    }
}

private fun abrirExterna(contexto: Context, s: Seccion) {
    val clase = when (s) {
        Seccion.INICIO -> com.atajosbotones.app.lanzadera.PreferenciasActivity::class.java
        Seccion.ESCUDO -> EscudoActivity::class.java
        Seccion.BLOQUEO -> com.atajosbotones.app.profundidad.EditorProfundidadActivity::class.java
        Seccion.WIDGETS -> com.atajosbotones.app.tesela.ui.MainActivity::class.java
        Seccion.BUSCADOR -> AjustesActivity::class.java
        else -> return
    }
    contexto.startActivity(Intent(contexto, clase))
}

/** Sin editor abierto. */
private const val SIN_EDITOR = -1L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRaiz(destino: MutableState<String?>) {
    var seccion by rememberSaveable { mutableStateOf(Seccion.ATAJOS) }
    // Id del atajo en edición: 0 = nuevo, SIN_EDITOR = ninguno.
    var editando by rememberSaveable { mutableStateOf(SIN_EDITOR) }
    // Rutina en edición (0 = nueva) y plantilla de la que parte (-1 = ninguna).
    var editandoRutina by rememberSaveable { mutableStateOf(SIN_EDITOR) }
    var plantilla by rememberSaveable { mutableStateOf(-1) }
    val contexto = LocalContext.current
    val menu = rememberDrawerState(DrawerValue.Closed)
    val alcance = rememberCoroutineScope()

    // Al abrir la app se revisan alarmas y geovallas por si el sistema las ha borrado.
    LaunchedEffect(Unit) { MotorRutinas.sincronizar(contexto.applicationContext) }

    LaunchedEffect(destino.value) {
        when (destino.value) {
            MainActivity.DESTINO_AJUSTES -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.AJUSTES
                destino.value = null
            }
            com.atajosbotones.app.lanzadera.MenosUno.DESTINO_INTERESES -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.NOTICIAS
                destino.value = null
            }
            Reposo.DESTINO -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.REPOSO
                destino.value = null
            }
            ModoDiablo.DESTINO -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.DIABLO
                destino.value = null
            }
            Auriculares.DESTINO -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.AURICULARES
                destino.value = null
            }
            ShhDestinos.INICIO -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.SHH
                destino.value = null
            }
            // La bandeja la abre la propia pantalla de Shh, que es quien borra el destino.
            ShhDestinos.BANDEJA -> {
                editando = SIN_EDITOR
                editandoRutina = SIN_EDITOR
                seccion = Seccion.SHH
            }
            else -> destino.value = null
        }
    }

    if (editando != SIN_EDITOR) {
        BackHandler { editando = SIN_EDITOR }
        PantallaEditor(id = editando, alCerrar = { editando = SIN_EDITOR })
        return
    }

    if (editandoRutina != SIN_EDITOR) {
        BackHandler { editandoRutina = SIN_EDITOR }
        PantallaEditorRutina(id = editandoRutina, plantilla = plantilla, alCerrar = { editandoRutina = SIN_EDITOR })
        return
    }

    BackHandler(enabled = menu.isOpen) { alcance.launch { menu.close() } }
    BackHandler(enabled = !menu.isOpen && seccion != Seccion.ATAJOS) { seccion = Seccion.ATAJOS }

    ModalNavigationDrawer(
        drawerState = menu,
        drawerContent = {
            // Con desplazamiento: en un móvil pequeño las secciones no caben y Ajustes quedaba fuera.
            ModalDrawerSheet(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text(
                    "Catapult",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                )
                Seccion.visibles.forEach { s ->
                    if (s == Seccion.PERMISOS) {
                        HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
                    }
                    NavigationDrawerItem(
                        label = { Text(s.titulo) },
                        icon = { Icon(s.icono, contentDescription = null) },
                        selected = s == seccion,
                        onClick = {
                            alcance.launch { menu.close() }
                            if (s.externa) abrirExterna(contexto, s) else seccion = s
                        },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        },
    ) {
        Scaffold(
            topBar = {
                // Shh trae sus propias cabeceras (con el botón del menú), así no salen dos barras.
                if (seccion != Seccion.SHH) TopAppBar(
                    title = { Text(seccion.titulo) },
                    navigationIcon = {
                        IconButton(onClick = { alcance.launch { menu.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Menú")
                        }
                    },
                )
            },
        ) { relleno ->
            Box(Modifier.fillMaxSize().padding(relleno).consumeWindowInsets(relleno)) {
                when (seccion) {
                    Seccion.ATAJOS -> PantallaAtajos(
                        alEditar = { editando = it },
                        alVerPermisos = { seccion = Seccion.PERMISOS },
                    )
                    Seccion.RUTINAS -> PantallaRutinas(
                        alEditar = { id, indice ->
                            plantilla = indice
                            editandoRutina = id
                        },
                    )
                    Seccion.SHH -> CompositionLocalProvider(
                        LocalAbrirMenu provides { alcance.launch { menu.open() } },
                    ) { ShhRaiz(destino) }
                    Seccion.ICONOS -> PantallaIconos()
                    Seccion.LED -> PantallaLed()
                    Seccion.AURICULARES -> PantallaAuriculares()
                    Seccion.DIABLO -> PantallaDiablo()
                    Seccion.REPOSO -> PantallaReposo()
                    Seccion.POR_APP -> com.atajosbotones.app.porapp.PantallaPorApp()
                    Seccion.NOTICIAS -> PantallaIntereses()
                    Seccion.PERMISOS -> PantallaPermisos()
                    Seccion.AJUSTES -> PantallaAjustes()
                    // Se abren en su propia pantalla; aquí no se quedan nunca seleccionadas.
                    Seccion.INICIO, Seccion.ESCUDO, Seccion.BUSCADOR, Seccion.BLOQUEO, Seccion.WIDGETS -> PantallaAtajos(
                        alEditar = { editando = it },
                        alVerPermisos = { seccion = Seccion.PERMISOS },
                    )
                }
            }
        }
    }
}
