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

    LaunchedEffect(destino.value) {
        if (destino.value == MainActivity.DESTINO_AJUSTES) {
            editando = SIN_EDITOR
            pestana = Pestana.AJUSTES
        }
        destino.value = null
    }

    if (editando != SIN_EDITOR) {
        BackHandler { editando = SIN_EDITOR }
        PantallaEditor(id = editando, alCerrar = { editando = SIN_EDITOR })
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
                Pestana.PERMISOS -> PantallaPermisos()
                Pestana.AJUSTES -> PantallaAjustes()
            }
        }
    }
}
