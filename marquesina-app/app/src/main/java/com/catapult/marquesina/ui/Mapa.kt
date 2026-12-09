package com.catapult.marquesina.ui

import android.graphics.drawable.GradientDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.events.MapEventsReceiver
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.catapult.marquesina.datos.Ajustes
import com.catapult.marquesina.datos.EstiloMapa
import com.catapult.marquesina.datos.Preferencias
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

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
 * Mapa de OpenStreetMap. Se recoloca la primera vez y cada vez que cambia [claveEncuadre]: si hay [encuadre] lo
 * ajusta a esos puntos; si no, centra en [centro].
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
    val densidad = context.resources.displayMetrics.density
    val pulsar = rememberUpdatedState(alPulsarMarcador)
    val pulsarMapa = rememberUpdatedState(alPulsarMapa)
    val estado = remember { object { var clave: Any? = Unit } }
    val ajustes by Preferencias.ajustes(context).collectAsStateWithLifecycle(initialValue = Ajustes())
    val fuente = fuenteTeselas(ajustes.estiloMapa, oscuro)

    val mapa = remember {
        MapView(context).apply {
            setTileSource(fuente)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 11.0
            maxZoomLevel = 20.0
            controller.setZoom(zoom)
            controller.setCenter(GeoPoint(centro.first, centro.second))
        }
    }

    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> mapa.onResume()
                Lifecycle.Event.ON_PAUSE -> mapa.onPause()
                else -> {}
            }
        }
        ciclo.addObserver(obs)
        onDispose {
            ciclo.removeObserver(obs)
            mapa.onDetach()
        }
    }

    AndroidView(factory = { mapa }, modifier = modifier) { m ->
        // El mapa se ve siempre con sus colores normales, también en modo oscuro (invertido no se leía bien).
        m.overlayManager.tilesOverlay.setColorFilter(null)
        if (m.tileProvider.tileSource.name() != fuente.name()) m.setTileSource(fuente)
        m.overlays.clear()
        // Va el primero: así los marcadores, que se dibujan encima, reciben antes los toques.
        m.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                val f = pulsarMapa.value ?: return false
                if (p == null) return false
                f(p.latitude, p.longitude)
                return true
            }
            override fun longPressHelper(p: GeoPoint?): Boolean = singleTapConfirmedHelper(p)
        }))
        trazos.forEach { t ->
            m.overlays.add(Polyline(m).apply {
                setPoints(t.puntos.map { GeoPoint(it.first, it.second) })
                outlinePaint.color = t.color.toArgb()
                outlinePaint.strokeWidth = t.anchoDp * densidad
                outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                setOnClickListener { _, _, _ -> false }
            })
        }
        marcadores.forEach { mk ->
            m.overlays.add(Marker(m).apply {
                position = GeoPoint(mk.lat, mk.lon)
                title = mk.titulo
                icon = circulo(mk.color, (mk.tamDp * densidad).toInt(), (2 * densidad).toInt())
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ ->
                    pulsar.value(mk.id)
                    true
                }
            })
        }
        miPosicion?.let { p ->
            m.overlays.add(Marker(m).apply {
                position = GeoPoint(p.first, p.second)
                icon = circulo(Color(0xFF1A73E8), (18 * densidad).toInt(), (3 * densidad).toInt())
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ -> true }
            })
        }
        m.overlays.add(CopyrightOverlay(context).apply { setTextSize(9) })
        if (estado.clave != claveEncuadre) {
            estado.clave = claveEncuadre
            if (encuadre.size >= 2) {
                val caja = BoundingBox.fromGeoPointsSafe(encuadre.map { GeoPoint(it.first, it.second) })
                m.post { m.zoomToBoundingBox(caja.increaseByScale(1.25f), false) }
            } else {
                val c = encuadre.firstOrNull() ?: centro
                m.controller.setZoom(zoom)
                m.controller.setCenter(GeoPoint(c.first, c.second))
            }
        }
        m.invalidate()
    }
}

private fun circulo(color: Color, tam: Int, borde: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color.toArgb())
    setStroke(borde, android.graphics.Color.WHITE)
    setSize(tam, tam)
}

/**
 * Teselas de CARTO a doble resolución (512 px). Se declaran de 256 px para que el mapa conserve el tamaño de
 * letra y de calles de siempre, pero cada una trae el doble de detalle: en vez de estirar una imagen pequeña
 * (lo que se veía borroso), se pinta una grande algo reducida.
 */
private class TeselasCarto(nombre: String, private val ruta: String) : OnlineTileSourceBase(
    nombre, 1, 20, 256, ".png",
    arrayOf("https://a.basemaps.cartocdn.com/", "https://b.basemaps.cartocdn.com/",
        "https://c.basemaps.cartocdn.com/", "https://d.basemaps.cartocdn.com/"),
    "© OpenStreetMap © CARTO",
) {
    override fun getTileURLString(indice: Long): String =
        baseUrl + ruta + "/" + MapTileIndex.getZoom(indice) + "/" + MapTileIndex.getX(indice) + "/" +
            MapTileIndex.getY(indice) + "@2x.png"
}

private val cartoVoyager = TeselasCarto("CartoVoyager2x", "rastertiles/voyager")
private val cartoClaro = TeselasCarto("CartoClaro2x", "light_all")
private val cartoOscuro = TeselasCarto("CartoOscuro2x", "dark_all")

private fun fuenteTeselas(estilo: EstiloMapa, oscuro: Boolean): ITileSource = when (estilo) {
    EstiloMapa.VOYAGER -> cartoVoyager
    EstiloMapa.CLARO -> cartoClaro
    EstiloMapa.OSCURO -> cartoOscuro
    EstiloMapa.AUTOMATICO -> if (oscuro) cartoOscuro else cartoVoyager
    EstiloMapa.OSM -> TileSourceFactory.MAPNIK
}
