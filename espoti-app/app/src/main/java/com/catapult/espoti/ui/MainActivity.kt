package com.catapult.espoti.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import com.catapult.espoti.datos.Album
import com.catapult.espoti.datos.Artista
import com.catapult.espoti.datos.Biblioteca
import com.catapult.espoti.datos.Listas
import com.catapult.espoti.reproductor.Mando
import com.catapult.espoti.spotify.Spotify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class Pestana(val titulo: String, val icono: ImageVector) {
    Canciones("Canciones", Icons.Rounded.MusicNote),
    Albumes("Álbumes", Icons.Rounded.Album),
    Artistas("Artistas", Icons.Rounded.Person),
    Listas("Listas", Icons.Rounded.QueueMusic),
    Ajustes("Ajustes", Icons.Rounded.Settings),
}

/** Pantallas que se abren encima de una pestaña. */
sealed interface Detalle {
    data class DeAlbum(val album: Album) : Detalle
    data class DeArtista(val artista: Artista) : Detalle
    data class DeLista(val id: String) : Detalle
    data object Importar : Detalle
}

class MainActivity : ComponentActivity() {

    private lateinit var mando: Mando

    /** Mensajes que llegan de fuera de Compose (p. ej., la vuelta del inicio de sesión de Spotify). */
    private val avisos = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        mando = Mando(this)
        tratarIntent(intent)
        setContent {
            TemaEspoti {
                AppEspoti(mando, avisos)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        mando.conectar()
    }

    override fun onStop() {
        // Soltar la conexión al salir no para la música: el servicio sigue solo.
        mando.desconectar()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tratarIntent(intent)
    }

    private fun tratarIntent(intent: Intent?) {
        if (intent == null) return
        val datos = intent.data ?: return
        if (datos.scheme == "espoti" && datos.host == "callback") {
            intent.data = null // que no se procese dos veces al girar la pantalla
            lifecycleScope.launch {
                val error = Spotify.completarInicioSesion(this@MainActivity, datos)
                avisos.value = error ?: "Cuenta de Spotify conectada."
            }
        }
    }
}

private fun permisoMusica(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
private fun AppEspoti(mando: Mando, avisos: MutableStateFlow<String?>) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var conPermiso by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(contexto, permisoMusica()) == PackageManager.PERMISSION_GRANTED)
    }
    val pedirPermisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        conPermiso = r[permisoMusica()] == true
    }

    LaunchedEffect(Unit) {
        Listas.cargar(contexto)
        if (!conPermiso) {
            val permisos = buildList {
                add(permisoMusica())
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            pedirPermisos.launch(permisos.toTypedArray())
        }
    }
    LaunchedEffect(conPermiso) { if (conPermiso) Biblioteca.cargar(contexto) }
    // Al volver a la app (p. ej., tras dar el permiso en Ajustes o copiar música nueva) se revisa todo.
    LifecycleResumeEffect(Unit) {
        val ahora = ContextCompat.checkSelfPermission(contexto, permisoMusica()) == PackageManager.PERMISSION_GRANTED
        if (ahora && conPermiso) ambito.launch { Biblioteca.cargar(contexto) }
        conPermiso = ahora
        onPauseOrDispose { }
    }

    val aviso by avisos.collectAsState()
    LaunchedEffect(aviso) {
        aviso?.let {
            snackbar.showSnackbar(it)
            avisos.value = null
        }
    }

    var pestana by rememberSaveable { mutableStateOf(Pestana.Canciones) }
    var detalle by remember { mutableStateOf<Detalle?>(null) }
    var reproductorAbierto by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = reproductorAbierto || detalle != null) {
        if (reproductorAbierto) reproductorAbierto = false else detalle = null
    }

    val avisar: (String) -> Unit = { texto -> ambito.launch { snackbar.showSnackbar(texto) } }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    MiniReproductor(mando, onAbrir = { reproductorAbierto = true })
                    NavigationBar {
                        Pestana.entries.forEach { p ->
                            NavigationBarItem(
                                selected = pestana == p && detalle == null,
                                onClick = { pestana = p; detalle = null },
                                icon = { Icon(p.icono, contentDescription = null) },
                                label = { Text(p.titulo) },
                            )
                        }
                    }
                }
            },
        ) { relleno ->
            Box(Modifier.fillMaxSize().padding(relleno)) {
                if (!conPermiso && pestana != Pestana.Ajustes && detalle == null) {
                    SinPermiso { pedirPermisos.launch(arrayOf(permisoMusica())) }
                } else {
                    when (val d = detalle) {
                        is Detalle.DeAlbum -> DetalleCanciones(d.album.nombre, d.album.artista, d.album.canciones, mando, avisar, onVolver = { detalle = null })
                        is Detalle.DeArtista -> DetalleCanciones(d.artista.nombre, "${d.artista.canciones.size} canciones", d.artista.canciones, mando, avisar, onVolver = { detalle = null })
                        is Detalle.DeLista -> DetalleLista(d.id, mando, avisar, onVolver = { detalle = null })
                        Detalle.Importar -> PantallaImportar(avisar, onHecho = { id -> detalle = if (id != null) Detalle.DeLista(id) else null }, onVolver = { detalle = null })
                        null -> when (pestana) {
                            Pestana.Canciones -> PantallaCanciones(mando, avisar)
                            Pestana.Albumes -> PantallaAlbumes { detalle = Detalle.DeAlbum(it) }
                            Pestana.Artistas -> PantallaArtistas { detalle = Detalle.DeArtista(it) }
                            Pestana.Listas -> PantallaListas(
                                onAbrir = { detalle = Detalle.DeLista(it) },
                                onImportar = { detalle = Detalle.Importar },
                            )
                            Pestana.Ajustes -> PantallaAjustes(avisar)
                        }
                    }
                }
            }
        }
        if (reproductorAbierto) {
            ReproductorCompleto(mando, onCerrar = { reproductorAbierto = false })
        }
    }
}

@Composable
private fun SinPermiso(onPedir: () -> Unit) {
    val contexto = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(
            "Espoti necesita permiso para ver la música del móvil.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
        Button(onClick = onPedir) { Text("Dar permiso") }
        Button(onClick = {
            // Si ya se denegó dos veces, Android no vuelve a preguntar: se abre la ficha de la app.
            contexto.startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))
            )
        }) { Text("Abrir ajustes de la app") }
    }
}
