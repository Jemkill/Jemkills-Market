package com.atajosbotones.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.atajosbotones.app.logica.MotorRutinas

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

enum class Pestana(val titulo: String, val icono: ImageVector) {
    ATAJOS("Atajos", Icons.Filled.Home),
    RUTINAS("Rutinas", Icons.Filled.Refresh),
    MAS("Más", Icons.Filled.Menu),
    PERMISOS("Permisos", Icons.Filled.CheckCircle),
    AJUSTES("Ajustes", Icons.Filled.Settings),
}

/** Sin editor abierto. */
private const val SIN_EDITOR = -1L

@Composable
fun AppRaiz(destino: MutableState<String?>) {
    var pestana by rememberSaveable { mutableStateOf(Pestana.ATAJOS) }
    // Id del atajo en edición: 0 = nuevo, SIN_EDITOR = ninguno.
    var editando by rememberSaveable { mutableStateOf(SIN_EDITOR) }
    // Rutina en edición (0 = nueva) y plantilla de la que parte (-1 = ninguna).
    var editandoRutina by rememberSaveable { mutableStateOf(SIN_EDITOR) }
    var plantilla by rememberSaveable { mutableStateOf(-1) }
    val contexto = LocalContext.current

    // Al abrir la app se revisan alarmas y geovallas por si el sistema las ha borrado.
    LaunchedEffect(Unit) { MotorRutinas.sincronizar(contexto.applicationContext) }

    LaunchedEffect(destino.value) {
        if (destino.value == MainActivity.DESTINO_AJUSTES) {
            editando = SIN_EDITOR
            editandoRutina = SIN_EDITOR
            pestana = Pestana.AJUSTES
        }
        destino.value = null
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

    BackHandler(enabled = pestana != Pestana.ATAJOS) { pestana = Pestana.ATAJOS }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Pestana.entries.forEach { p ->
                    NavigationBarItem(
                        selected = p == pestana,
                        onClick = { pestana = p },
                        icon = { Icon(p.icono, contentDescription = null) },
                        label = { Text(p.titulo) },
                    )
                }
            }
        },
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) {
            when (pestana) {
                Pestana.ATAJOS -> PantallaAtajos(
                    alEditar = { editando = it },
                    alVerPermisos = { pestana = Pestana.PERMISOS },
                )
                Pestana.RUTINAS -> PantallaRutinas(
                    alEditar = { id, indice ->
                        plantilla = indice
                        editandoRutina = id
                    },
                )
                Pestana.MAS -> PantallaMas()
                Pestana.PERMISOS -> PantallaPermisos()
                Pestana.AJUSTES -> PantallaAjustes()
            }
        }
    }
}
