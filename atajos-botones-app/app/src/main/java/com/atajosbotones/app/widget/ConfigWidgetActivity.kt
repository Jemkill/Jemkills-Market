package com.atajosbotones.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.atajosbotones.app.app
import com.atajosbotones.app.ui.TemaAtajos
import kotlinx.coroutines.launch

/** Se abre al colocar el widget: elige qué atajo ejecutará. */
class ConfigWidgetActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()

        setContent {
            TemaAtajos {
                val mapeos by app.repo.mapeos.collectAsStateWithLifecycle(emptyList())
                Scaffold(topBar = { TopAppBar(title = { Text("¿Qué atajo ejecuta el widget?") }) }) { relleno ->
                    LazyColumn(Modifier.fillMaxSize().padding(relleno)) {
                        if (mapeos.isEmpty()) {
                            item {
                                Text(
                                    "Todavía no tienes atajos. Abre «Atajos de botones», crea uno y vuelve a colocar el widget.",
                                    Modifier.padding(16.dp),
                                )
                            }
                        }
                        items(mapeos, key = { it.id }) { m ->
                            ListItem(
                                headlineContent = { Text(m.nombre) },
                                supportingContent = { Text(m.pasos.joinToString(" · ") { it.descripcion }, maxLines = 2) },
                                modifier = Modifier.clickable { elegir(widgetId, m.id) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    private fun elegir(widgetId: Int, mapeoId: Long) {
        lifecycleScope.launch {
            app.preferencias.asignarWidget(widgetId, mapeoId)
            WidgetAtajo.actualizar(this@ConfigWidgetActivity, AppWidgetManager.getInstance(this@ConfigWidgetActivity), widgetId)
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
