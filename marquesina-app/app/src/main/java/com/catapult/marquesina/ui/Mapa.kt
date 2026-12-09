package com.catapult.marquesina.ui

import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.EstiloMapa
import com.catapult.marquesina.datos.Preferencias
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

data class MarcadorMapa(
    val id: String,
    val lat: Double,
    val lon: Double,
    val titulo: String,
    val color: Color,
    val tamDp: Int = 14,
)

data class TrazoMapa(val puntos: List<Pair<Double, Double>>, val color: Color, val anchoDp: Float = 5f)

/** Centro de Santander. */
val CENTRO_SANTANDER = 43.4623 to -3.8100

/**
 * Estilos de OpenFreeMap: mapas vectoriales gratis y sin clave. El móvil dibuja las calles y los textos él mismo,
 * así que se ven nítidos a cualquier zoom y en cualquier pantalla.
 */
fun urlEstilo(estilo: EstiloMapa, oscuro: Boolean): String = "https://tiles.openfreemap.org/styles/" + when (estilo) {
    EstiloMapa.MODERNO -> "liberty"
    EstiloMapa.COLORIDO -> "bright"
    EstiloMapa.CLARO -> "positron"
    EstiloMapa.OSCURO -> "dark"
    EstiloMapa.AUTOMATICO -> if (oscuro) "dark" else "liberty"
}

/**
 * Mapa vectorial (MapLibre). Se recoloca la primera vez y cada vez que cambia [claveEncuadre]: si hay [encuadre] lo
 * ajusta a esos puntos; si no, centra en [centro]. [zoom] va en la escala de siempre (17 = calle).
 */
@Composable
fun Mapa(
    modifier: Modifier,
    marcadores: List<MarcadorMapa>,
    /** Solo cuenta con el estilo «Según el tema». */
    oscuro: Boolean,
    trazos: List<TrazoMapa> = emptyList(),
    centro: Pair<Double, Double> = CENTRO_SANTANDER,
    zoom: Double = 15.0,
    encuadre: List<Pair<Double, Double>> = emptyList(),
    claveEncuadre: Any? = null,
    miPosicion: Pair<Double, Double>? = null,
    alPulsarMarcador: (String) -> Unit = {},
    /** Toque en el mapa fuera de un marcador (latitud, longitud). null = el mapa no reacciona. */
    alPulsarMapa: ((Double, Double) -> Unit)? = null,
) {
    val context = LocalContext.current
    val flujoAjustes = remember { Preferencias.ajustes(context) }
    val ajustes by flujoAjustes.collectAsStateWithLifecycle(initialValue = null)
    val control = remember { ControlMapa(context.resources.displayMetrics.density) }
    val vista = remember {
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply {
            onCreate(null)
            getMapAsync { m -> control.listo(this, m) }
        }
    }

    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        var arrancado = false
        var activo = false
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> { vista.onStart(); arrancado = true }
                Lifecycle.Event.ON_RESUME -> { vista.onResume(); activo = true }
                Lifecycle.Event.ON_PAUSE -> { vista.onPause(); activo = false }
                Lifecycle.Event.ON_STOP -> { vista.onStop(); arrancado = false }
                else -> {}
            }
        }
        ciclo.addObserver(obs)
        onDispose {
            ciclo.removeObserver(obs)
            if (activo) vista.onPause()
            if (arrancado) vista.onStop()
            vista.onDestroy()
        }
    }

    AndroidView(factory = { vista }, modifier = modifier) {
        control.alPulsarMarcador = alPulsarMarcador
        control.alPulsarMapa = alPulsarMapa
        control.aplicar(
            DatosMapa(
                url = ajustes?.let { a -> urlEstilo(a.estiloMapa, oscuro) },
                marcadores = marcadores,
                trazos = trazos,
                miPosicion = miPosicion,
                centro = centro,
                zoom = zoom,
                encuadre = encuadre,
                clave = claveEncuadre,
            )
        )
    }
}

private class DatosMapa(
    val url: String?,
    val marcadores: List<MarcadorMapa>,
    val trazos: List<TrazoMapa>,
    val miPosicion: Pair<Double, Double>?,
    val centro: Pair<Double, Double>,
    val zoom: Double,
    val encuadre: List<Pair<Double, Double>>,
    val clave: Any?,
)

private const val FUENTE_PUNTOS = "marquesina-puntos"
private const val FUENTE_TRAZOS = "marquesina-trazos"
private const val CAPA_PUNTOS = "marquesina-capa-puntos"
private const val CAPA_TRAZOS = "marquesina-capa-trazos"

/** Une el mapa (que se prepara en segundo plano) con lo último que ha pedido Compose. */
private class ControlMapa(private val densidad: Float) {
    private var vista: MapView? = null
    private var mapa: MapLibreMap? = null
    private var estilo: Style? = null
    private var urlPedida: String? = null
    private var datos: DatosMapa? = null
    private var clave: Any? = Unit
    var alPulsarMarcador: (String) -> Unit = {}
    var alPulsarMapa: ((Double, Double) -> Unit)? = null

    fun listo(v: MapView, m: MapLibreMap) {
        vista = v
        mapa = m
        m.uiSettings.setRotateGesturesEnabled(false)
        m.uiSettings.setTiltGesturesEnabled(false)
        m.uiSettings.setCompassEnabled(false)
        m.uiSettings.setLogoEnabled(false)
        m.setMinZoomPreference(9.0)
        m.setMaxZoomPreference(19.5)
        m.addOnMapClickListener { p -> tocar(m, p) }
        m.addOnMapLongClickListener { p ->
            val f = alPulsarMapa ?: return@addOnMapLongClickListener false
            f(p.latitude, p.longitude)
            true
        }
        pintar()
    }

    fun aplicar(d: DatosMapa) {
        datos = d
        pintar()
    }

    private fun pintar() {
        val m = mapa ?: return
        val d = datos ?: return
        colocarCamara(m, d)
        val url = d.url ?: return
        if (url != urlPedida) {
            urlPedida = url
            estilo = null
            m.setStyle(Style.Builder().fromUri(url)) { st ->
                if (url != urlPedida) return@setStyle
                prepararCapas(st)
                estilo = st
                pintar()
            }
            return
        }
        val st = estilo ?: return
        st.getSourceAs<GeoJsonSource>(FUENTE_TRAZOS)?.setGeoJson(trazosGeo(d.trazos))
        st.getSourceAs<GeoJsonSource>(FUENTE_PUNTOS)?.setGeoJson(puntosGeo(d.marcadores, d.miPosicion))
    }

    private fun prepararCapas(st: Style) {
        st.addSource(GeoJsonSource(FUENTE_TRAZOS, FeatureCollection.fromFeatures(emptyList())))
        st.addSource(GeoJsonSource(FUENTE_PUNTOS, FeatureCollection.fromFeatures(emptyList())))
        st.addLayer(
            LineLayer(CAPA_TRAZOS, FUENTE_TRAZOS).withProperties(
                PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.lineWidth(Expression.get("ancho")),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
        st.addLayer(
            CircleLayer(CAPA_PUNTOS, FUENTE_PUNTOS).withProperties(
                PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                PropertyFactory.circleRadius(Expression.get("radio")),
                PropertyFactory.circleStrokeColor("#FFFFFF"),
                PropertyFactory.circleStrokeWidth(Expression.get("borde")),
            )
        )
    }

    private fun colocarCamara(m: MapLibreMap, d: DatosMapa) {
        if (clave == d.clave) return
        clave = d.clave
        // La escala de zoom de MapLibre va un nivel por debajo de la de los mapas de mosaicos de 256 px.
        val z = d.zoom - 1
        val distintos = d.encuadre.distinct()
        if (distintos.size >= 2) {
            val caja = LatLngBounds.Builder().includes(distintos.map { LatLng(it.first, it.second) }).build()
            val margen = (56 * densidad).toInt()
            val v = vista
            val mover = { runCatching { m.moveCamera(CameraUpdateFactory.newLatLngBounds(caja, margen)) } }
            // Hasta que la vista no tiene tamaño no se puede encuadrar.
            if (v != null && v.width > 0) mover() else v?.post { mover() }
        } else {
            val c = distintos.firstOrNull() ?: d.centro
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(c.first, c.second), z))
        }
    }

    /** Toque: si cae sobre un marcador, el más cercano; si no, el punto del mapa. */
    private fun tocar(m: MapLibreMap, p: LatLng): Boolean {
        val s = m.projection.toScreenLocation(p)
        val r = 16 * densidad
        val elegido = m.queryRenderedFeatures(RectF(s.x - r, s.y - r, s.x + r, s.y + r), CAPA_PUNTOS)
            .filter { it.hasProperty("id") && it.getStringProperty("id").isNotEmpty() }
            .minByOrNull { f ->
                val g = f.geometry() as? Point ?: return@minByOrNull Float.MAX_VALUE
                val q = m.projection.toScreenLocation(LatLng(g.latitude(), g.longitude()))
                (q.x - s.x) * (q.x - s.x) + (q.y - s.y) * (q.y - s.y)
            }
        if (elegido != null) {
            alPulsarMarcador(elegido.getStringProperty("id"))
            return true
        }
        val f = alPulsarMapa ?: return false
        f(p.latitude, p.longitude)
        return true
    }

    private fun puntosGeo(marcadores: List<MarcadorMapa>, yo: Pair<Double, Double>?): FeatureCollection {
        val lista = marcadores.map { mk ->
            Feature.fromGeometry(Point.fromLngLat(mk.lon, mk.lat)).apply {
                addStringProperty("id", mk.id)
                addStringProperty("color", hex(mk.color))
                addNumberProperty("radio", mk.tamDp / 2f)
                addNumberProperty("borde", 2f)
            }
        } + listOfNotNull(yo?.let { p ->
            Feature.fromGeometry(Point.fromLngLat(p.second, p.first)).apply {
                addStringProperty("id", "")
                addStringProperty("color", "#1A73E8")
                addNumberProperty("radio", 8f)
                addNumberProperty("borde", 3f)
            }
        })
        return FeatureCollection.fromFeatures(lista)
    }

    private fun trazosGeo(trazos: List<TrazoMapa>): FeatureCollection =
        FeatureCollection.fromFeatures(trazos.filter { it.puntos.size >= 2 }.map { t ->
            Feature.fromGeometry(LineString.fromLngLats(t.puntos.map { Point.fromLngLat(it.second, it.first) })).apply {
                addStringProperty("color", hex(t.color))
                addNumberProperty("ancho", t.anchoDp)
            }
        })

    private fun hex(c: Color) = String.format("#%06X", 0xFFFFFF and c.toArgb())
}
