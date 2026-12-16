package com.atajosbotones.app.tesela.ui

import android.util.Log
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.atajosbotones.app.tesela.datos.Paleta
import com.atajosbotones.app.tesela.widgets.Renderizador
import com.atajosbotones.app.tesela.widgets.TipoWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fondo de pantalla de ejemplo, para que se note la transparencia. */
private val FONDO_EJEMPLO = Brush.linearGradient(
    listOf(Color(0xFF5C6BC0), Color(0xFFEC407A), Color(0xFFFFB74D), Color(0xFF26A69A)),
)

/**
 * Vista previa real: los mismos RemoteViews que recibe la pantalla de inicio, inflados aquí.
 * Si el widget no cabe a lo ancho, se reduce proporcionalmente.
 */
@Composable
fun VistaPreviaWidget(tipo: TipoWidget, paleta: Paleta, modifier: Modifier = Modifier) {
    val contexto = LocalContext.current
    val vistas by produceState<RemoteViews?>(null, tipo, paleta) {
        value = withContext(Dispatchers.IO) {
            runCatching { Renderizador.construir(contexto, tipo, paleta, 0, vistaPrevia = true) }
                .onFailure { Log.w("Tesela", "Vista previa de $tipo", it) }
                .getOrNull()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(FONDO_EJEMPLO)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ancho = tipo.anchoVistaPrevia.dp
        val alto = tipo.altoVistaPrevia.dp
        val escala = (maxWidth / ancho).coerceAtMost(1f)
        Box(Modifier.size(ancho * escala, alto * escala), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { FrameLayout(it) },
                update = { marco ->
                    val rv = vistas ?: return@AndroidView
                    marco.removeAllViews()
                    try {
                        marco.addView(rv.apply(marco.context, marco))
                    } catch (e: Exception) {
                        Log.w("Tesela", "Vista previa", e)
                    }
                },
                modifier = Modifier
                    .requiredSize(ancho, alto)
                    .graphicsLayer {
                        scaleX = escala
                        scaleY = escala
                    },
            )
        }
    }
}
