package com.catapult.marquesina.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.catapult.marquesina.R
import com.catapult.marquesina.datos.euros
import com.catapult.marquesina.ui.MainActivity
import com.catapult.marquesina.ui.colorLinea
import com.catapult.marquesina.ui.hora
import com.catapult.marquesina.ui.textoEspera
import com.catapult.marquesina.ui.textoSobre
import org.json.JSONObject

/**
 * Widget con las paradas favoritas y los minutos que faltan para cada línea. Los datos los escribe [TrabajoWidget]
 * en el estado del widget; aquí solo se pintan.
 */
class WidgetFavoritos : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            Contenido(currentState(DATOS))
        }
    }

    companion object {
        val DATOS = stringPreferencesKey("datos")

        /** Pide datos nuevos ya (por ejemplo al cambiar los favoritos o pagar un billete). */
        fun actualizarAhora(context: Context) = TrabajoWidget.lanzar(context, inmediato = true)

        fun hayWidgets(context: Context): Boolean {
            val mgr = AppWidgetManager.getInstance(context)
            return mgr.getAppWidgetIds(android.content.ComponentName(context, ReceptorWidgetFavoritos::class.java)).isNotEmpty()
        }
    }
}

class ReceptorWidgetFavoritos : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetFavoritos()

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        TrabajoWidget.lanzar(context, inmediato = true)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        TrabajoWidget.parar(context)
    }
}

class AccionActualizar : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TrabajoWidget.lanzar(context, inmediato = true)
    }
}

/** Colores de `colores_widget.xml`: los resuelve el sistema al pintar, así que siguen a Material You solos. */
private object ColoresWidget {
    val fondo = ColorProvider(R.color.widget_fondo)
    val tarjeta = ColorProvider(R.color.widget_tarjeta)
    val texto = ColorProvider(R.color.widget_texto)
    val textoSuave = ColorProvider(R.color.widget_texto_suave)
    val acento = ColorProvider(R.color.widget_acento)
}

private data class LineaW(val linea: String, val destino: String, val t1: Long?, val t2: Long?)
private data class ParadaW(val numero: Int, val nombre: String, val lineas: List<LineaW>)

private fun leer(json: String?): Triple<JSONObject?, List<ParadaW>, Long> {
    if (json == null) return Triple(null, emptyList(), 0)
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return Triple(null, emptyList(), 0)
    val a = o.optJSONArray("paradas")
    val paradas = (0 until (a?.length() ?: 0)).map { i ->
        val p = a!!.getJSONObject(i)
        val l = p.optJSONArray("lineas")
        ParadaW(
            numero = p.getInt("n"),
            nombre = p.optString("nombre"),
            lineas = (0 until (l?.length() ?: 0)).map { j ->
                val x = l!!.getJSONObject(j)
                LineaW(x.optString("l"), x.optString("d"),
                    x.optLong("t1").takeIf { it > 0 }, x.optLong("t2").takeIf { it > 0 })
            },
        )
    }
    return Triple(o, paradas, o.optLong("t"))
}

@Composable
private fun Contenido(json: String?) {
    val (o, paradas, actualizado) = leer(json)
    val ahora = System.currentTimeMillis()
    val context = androidx.glance.LocalContext.current
    val colores = ColoresWidget
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(colores.fondo).padding(12.dp),
    ) {
        // Cabecera: nombre, saldo/transbordo, hora y botón de actualizar.
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.ic_bus), null, GlanceModifier.size(18.dp), colorFilter = ColorFilter.tint(colores.acento))
            Spacer(GlanceModifier.width(6.dp))
            val fin = o?.optLong("transbordo") ?: 0L
            val saldo = o?.optInt("saldo", Int.MIN_VALUE) ?: Int.MIN_VALUE
            val titulo = when {
                fin > ahora -> "Transbordo gratis · ${textoEspera(fin, ahora).replace("Llegando", "<1 min")}"
                saldo != Int.MIN_VALUE -> "Saldo ${euros(saldo)}"
                else -> context.getString(R.string.app_name)
            }
            Text(
                titulo,
                GlanceModifier.defaultWeight(),
                style = TextStyle(color = colores.texto, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            if (actualizado > 0) {
                Text(hora(actualizado), style = TextStyle(color = colores.textoSuave, fontSize = 12.sp))
                Spacer(GlanceModifier.width(6.dp))
            }
            Image(
                ImageProvider(R.drawable.ic_actualizar), "Actualizar",
                GlanceModifier.size(22.dp).clickable(actionRunCallback<AccionActualizar>()),
                colorFilter = ColorFilter.tint(colores.acento),
            )
        }
        Spacer(GlanceModifier.height(8.dp))

        val error = o?.optString("error").orEmpty()
        when {
            o == null -> Mensaje("Cargando…")
            paradas.isEmpty() -> Mensaje("Añade paradas favoritas en la app (estrella en cada parada).")
            else -> {
                if (error.isNotEmpty()) Mensaje(error)
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(paradas, itemId = { it.numero.toLong() }) { p -> TarjetaParada(p, ahora) }
                }
            }
        }
    }
}

@Composable
private fun Mensaje(texto: String) {
    Text(texto, style = TextStyle(color = ColoresWidget.textoSuave, fontSize = 13.sp))
}

@Composable
private fun TarjetaParada(p: ParadaW, ahora: Long) {
    val colores = ColoresWidget
    val abrir = Intent(androidx.glance.LocalContext.current, MainActivity::class.java)
        .setAction("parada_${p.numero}")
        .putExtra(MainActivity.EXTRA_PARADA, p.numero)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    Column(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Column(
            GlanceModifier.fillMaxWidth().cornerRadius(16.dp).background(colores.tarjeta)
                .padding(horizontal = 10.dp, vertical = 8.dp).clickable(actionStartActivity(abrir)),
        ) {
            Text(
                "${p.nombre}  ·  ${p.numero}",
                style = TextStyle(color = colores.texto, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            if (p.lineas.isEmpty()) {
                Text("Sin autobuses ahora", style = TextStyle(color = colores.texto, fontSize = 12.sp))
            }
            p.lineas.forEach { l ->
                Row(GlanceModifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val c = colorLinea(l.linea)
                    Box(
                        GlanceModifier.width(40.dp).cornerRadius(8.dp).background(c).padding(vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(l.linea, style = TextStyle(color = ColorProvider(textoSobre(c)), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        l.destino.lowercase().replaceFirstChar { it.uppercase() },
                        GlanceModifier.defaultWeight(),
                        style = TextStyle(color = colores.texto, fontSize = 12.sp),
                        maxLines = 1,
                    )
                    Text(
                        l.t1?.let { textoEspera(it, ahora) } ?: "—",
                        style = TextStyle(color = if (l.t1 != null && l.t1 - ahora < 120_000) ColorProvider(Color(0xFFE65100)) else colores.texto,
                            fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    )
                    l.t2?.let {
                        Text(" · ${textoEspera(it, ahora)}", style = TextStyle(color = colores.texto, fontSize = 12.sp))
                    }
                }
            }
        }
    }
}
