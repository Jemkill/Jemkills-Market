package com.catapult.radar.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import android.view.Gravity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.catapult.radar.R
import com.catapult.radar.datos.Avion
import com.catapult.radar.datos.Formato
import com.catapult.radar.datos.Preferencias
import com.catapult.radar.datos.Ruta
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Todo lo que se pinta encima del mapa. Los datos se guardan para volver a pintarlos si cambia el estilo.
 */
class ControladorMapa(private val contexto: Context, val vista: MapView) {
    var mapa: MapLibreMap? = null
        private set
    private var estilo: Style? = null
    private var urlEstilo: String? = null

    var alPulsarAvion: (String?) -> Unit = {}
    var alMoverse: (lat: Double, lon: Double, radioNm: Int, zoom: Double) -> Unit = { _, _, _, _ -> }
    var alMoverConDedo: () -> Unit = {}

    private var ultimosAviones: List<Pair<Avion, Pair<Double, Double>>> = emptyList()
    private var ultimaSeleccion: String? = null
    private var ultimasPrefs = Preferencias()
    private var ultimaEstela: List<PuntoEstela> = emptyList()
    private var ultimaRuta: Ruta? = null
    private var miPosicion: LatLng? = null
    private var pulso: ValueAnimator? = null

    fun iniciar(lat: Double, lon: Double, zoom: Double, prefs: Preferencias) {
        ultimasPrefs = prefs
        val url = prefs.estilo.url
        vista.getMapAsync { m ->
            mapa = m
            m.cameraPosition = CameraPosition.Builder().target(LatLng(lat, lon)).zoom(zoom).build()
            val dp = contexto.resources.displayMetrics.density
            m.uiSettings.apply {
                isLogoEnabled = false
                isRotateGesturesEnabled = true
                isTiltGesturesEnabled = false
                attributionGravity = Gravity.BOTTOM or Gravity.START
                setAttributionMargins((10 * dp).toInt(), 0, 0, (10 * dp).toInt())
                compassGravity = Gravity.TOP or Gravity.END
                setCompassMargins(0, (130 * dp).toInt(), (18 * dp).toInt(), 0)
            }
            m.addOnMapClickListener { punto ->
                val p = m.projection.toScreenLocation(punto)
                val r = 22 * dp
                val f = m.queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), "aviones", "sel")
                // El más cercano al dedo.
                val hex = f.minByOrNull {
                    val g = it.geometry() as? Point ?: return@minByOrNull Float.MAX_VALUE
                    val q = m.projection.toScreenLocation(LatLng(g.latitude(), g.longitude()))
                    PointF.length(q.x - p.x, q.y - p.y)
                }?.getStringProperty("hex")
                alPulsarAvion(hex)
                true
            }
            m.addOnCameraIdleListener { avisarZona() }
            m.addOnCameraMoveStartedListener { razon ->
                if (razon == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) alMoverConDedo()
            }
            cambiarEstilo(url)
        }
    }

    private fun avisarZona() {
        val m = mapa ?: return
        val c = m.cameraPosition.target ?: return
        val b = m.projection.visibleRegion.latLngBounds
        val km = Formato.km(c.latitude, c.longitude, b.northEast.latitude, b.northEast.longitude)
        alMoverse(c.latitude, c.longitude, (km / 1.852).roundToInt() + 10, m.cameraPosition.zoom)
    }

    fun cambiarEstilo(url: String) {
        val m = mapa ?: run { urlEstilo = url; return }
        if (url == urlEstilo && estilo != null) return
        urlEstilo = url
        estilo = null
        m.setStyle(Style.Builder().fromUri(url)) { s ->
            estilo = s
            nombresEnEspanol(s)
            prepararCapas(s)
            repintarTodo()
            avisarZona()
        }
    }

    /** Los nombres de lugares del mapa, en español cuando el mapa lo tiene (name:es). */
    private fun nombresEnEspanol(s: Style) {
        val nombre = Expression.coalesce(
            Expression.get("name:es"), Expression.get("name:latin"), Expression.get("name"),
        )
        for (capa in s.layers) {
            if (capa !is SymbolLayer) continue
            val tf = capa.textField
            val texto = (tf.expression ?: tf.value)?.toString() ?: continue
            if ("name" in texto) capa.setProperties(PropertyFactory.textField(nombre))
        }
    }

    private fun prepararCapas(s: Style) {
        val dp = contexto.resources.displayMetrics.density
        fun icono(id: Int, tam: Int) =
            ContextCompat.getDrawable(contexto, id)!!.toBitmap((tam * dp).toInt(), (tam * dp).toInt())
        s.addImage("avion", icono(R.drawable.mapa_avion, 32), true)
        s.addImage("helicoptero", icono(R.drawable.mapa_helicoptero, 32), true)
        s.addImage("punto", icono(R.drawable.mapa_punto, 16), true)

        val vacio = FeatureCollection.fromFeatures(emptyList())
        listOf("ruta", "estela", "aviones", "sel", "yo").forEach { s.addSource(GeoJsonSource(it, vacio)) }

        val claro = ultimasPrefs.estilo != com.catapult.radar.datos.EstiloMapa.OSCURO

        // Ruta prevista: arco discontinuo del origen al destino.
        s.addLayer(LineLayer("capa_ruta", "ruta").withProperties(
            PropertyFactory.lineColor(if (claro) "#475569" else "#E2E8F0"),
            PropertyFactory.lineOpacity(0.55f),
            PropertyFactory.lineWidth(1.6f),
            PropertyFactory.lineDasharray(arrayOf(2f, 2.5f)),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        ))
        // Estela recorrida, cada tramo del color de su altitud.
        s.addLayer(LineLayer("capa_estela", "estela").withProperties(
            PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.lineWidth(3.2f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ))
        // Aeropuertos de la ruta.
        s.addLayer(CircleLayer("capa_aeropuertos", "ruta").withFilter(
            Expression.eq(Expression.geometryType(), Expression.literal("Point"))
        ).withProperties(
            PropertyFactory.circleRadius(5f),
            PropertyFactory.circleColor(if (claro) "#0F172A" else "#FFFFFF"),
            PropertyFactory.circleStrokeColor("#22D3EE"),
            PropertyFactory.circleStrokeWidth(2f),
        ))

        val tamZoom = Expression.interpolate(
            Expression.linear(), Expression.zoom(),
            Expression.stop(3, Expression.product(Expression.get("tam"), Expression.literal(0.55f))),
            Expression.stop(9, Expression.get("tam")),
        )
        s.addLayer(SymbolLayer("aviones", "aviones").withProperties(
            PropertyFactory.iconImage(Expression.get("icono")),
            PropertyFactory.iconRotate(Expression.get("rumbo")),
            PropertyFactory.iconSize(tamZoom),
            PropertyFactory.iconColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.iconHaloColor(if (claro) "#FFFFFF" else "#0B1020"),
            PropertyFactory.iconHaloWidth(1.2f),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.symbolSortKey(Expression.get("orden")),
            PropertyFactory.textField(Expression.get("etiqueta")),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
            PropertyFactory.textSize(10.5f),
            PropertyFactory.textOffset(arrayOf(0f, 1.5f)),
            PropertyFactory.textAnchor(Property.TEXT_ANCHOR_TOP),
            PropertyFactory.textColor(if (claro) "#0F172A" else "#E2E8F0"),
            PropertyFactory.textHaloColor(if (claro) "#FFFFFF" else "#0B1020"),
            PropertyFactory.textHaloWidth(1.4f),
            PropertyFactory.textOptional(true),
            PropertyFactory.textOpacity(Expression.step(Expression.zoom(), Expression.literal(0f), Expression.stop(7, 1f))),
        ))

        // Elegido: halo que late y el avión en grande, encima de todo.
        s.addLayer(CircleLayer("capa_halo", "sel").withProperties(
            PropertyFactory.circleRadius(20f),
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleOpacity(0.18f),
            PropertyFactory.circleStrokeColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleStrokeWidth(1.5f),
            PropertyFactory.circleStrokeOpacity(0.7f),
        ))
        s.addLayer(SymbolLayer("sel", "sel").withProperties(
            PropertyFactory.iconImage(Expression.get("icono")),
            PropertyFactory.iconRotate(Expression.get("rumbo")),
            PropertyFactory.iconSize(Expression.product(Expression.get("tam"), Expression.literal(1.35f))),
            PropertyFactory.iconColor(if (claro) "#0F172A" else "#FFFFFF"),
            PropertyFactory.iconHaloColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.iconHaloWidth(2f),
            PropertyFactory.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
        ))
        // Mi ubicación.
        s.addLayer(CircleLayer("capa_yo", "yo").withProperties(
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleColor("#3B82F6"),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2.5f),
        ))

        pulso?.cancel()
        pulso = ValueAnimator.ofFloat(16f, 30f).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { va ->
                val v = va.animatedValue as Float
                (estilo?.getLayer("capa_halo") as? CircleLayer)?.setProperties(
                    PropertyFactory.circleRadius(v),
                    PropertyFactory.circleOpacity(0.28f * (1 - (v - 16f) / 14f)),
                    PropertyFactory.circleStrokeOpacity(0.8f * (1 - (v - 16f) / 14f)),
                )
            }
            start()
        }
    }

    // ---------- Pintar ----------

    fun pintarAviones(lista: List<Pair<Avion, Pair<Double, Double>>>, seleccion: String?, prefs: Preferencias) {
        val cambioEstilo = prefs.estilo != ultimasPrefs.estilo
        ultimosAviones = lista; ultimaSeleccion = seleccion; ultimasPrefs = prefs
        if (cambioEstilo) { cambiarEstilo(prefs.estilo.url); return }
        val s = estilo ?: return
        val normales = ArrayList<Feature>(lista.size)
        var elegido: Feature? = null
        for ((a, pos) in lista) {
            val f = Feature.fromGeometry(Point.fromLngLat(pos.second, pos.first))
            f.addStringProperty("hex", a.hex)
            f.addStringProperty("icono", when {
                a.esHelicoptero -> "helicoptero"
                a.esTierra || a.rumbo == null -> "punto"
                else -> "avion"
            })
            f.addNumberProperty("rumbo", a.rumbo ?: 0.0)
            f.addNumberProperty("tam", when {
                a.esGrande -> 1.05f
                a.categoria == "A1" -> 0.72f
                a.esHelicoptero -> 0.8f
                else -> 0.88f
            })
            f.addStringProperty("color", if (a.enEmergencia) "#F43F5E" else Formato.hexColor(Formato.colorAltitud(a)))
            f.addNumberProperty("orden", a.altitudPies ?: 0)
            f.addStringProperty("etiqueta", if (prefs.etiquetas) a.nombre else "")
            if (a.hex == seleccion) elegido = f else normales += f
        }
        (s.getSource("aviones") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(normales))
        (s.getSource("sel") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(elegido)))
    }

    fun pintarEstela(puntos: List<PuntoEstela>, actual: Pair<Double, Double>?) {
        ultimaEstela = puntos
        val s = estilo ?: return
        val todos = puntos.map { Triple(it.lat, it.lon, it) }.toMutableList()
        if (actual != null && todos.isNotEmpty()) todos += Triple(actual.first, actual.second, puntos.last())
        val tramos = todos.zipWithNext().map { (p1, p2) ->
            Feature.fromGeometry(LineString.fromLngLats(listOf(
                Point.fromLngLat(p1.second, p1.first), Point.fromLngLat(p2.second, p2.first),
            ))).apply {
                addStringProperty("color", Formato.hexColor(Formato.colorAltitud(p2.third.alt, p2.third.enTierra)))
            }
        }
        (s.getSource("estela") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(tramos))
    }

    fun pintarRuta(ruta: Ruta?) {
        ultimaRuta = ruta
        val s = estilo ?: return
        val f = if (ruta == null) emptyList() else listOf(
            Feature.fromGeometry(LineString.fromLngLats(arco(
                ruta.origen.lat, ruta.origen.lon, ruta.destino.lat, ruta.destino.lon,
            ))),
            Feature.fromGeometry(Point.fromLngLat(ruta.origen.lon, ruta.origen.lat)),
            Feature.fromGeometry(Point.fromLngLat(ruta.destino.lon, ruta.destino.lat)),
        )
        (s.getSource("ruta") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(f))
    }

    fun pintarMiPosicion(p: LatLng?) {
        miPosicion = p
        val s = estilo ?: return
        val f = p?.let { listOf(Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude))) } ?: emptyList()
        (s.getSource("yo") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(f))
    }

    private fun repintarTodo() {
        pintarAviones(ultimosAviones, ultimaSeleccion, ultimasPrefs)
        pintarEstela(ultimaEstela, null)
        pintarRuta(ultimaRuta)
        pintarMiPosicion(miPosicion)
    }

    // ---------- Cámara ----------

    fun irA(lat: Double, lon: Double, zoom: Double? = null, ms: Int = 900) {
        val m = mapa ?: return
        val z = zoom ?: m.cameraPosition.zoom
        m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), z), ms)
    }

    fun centrarSinAnimar(lat: Double, lon: Double) {
        mapa?.moveCamera(CameraUpdateFactory.newLatLng(LatLng(lat, lon)))
    }

    fun parar() {
        pulso?.cancel(); pulso = null
    }

    /** Puntos de la ortodrómica entre dos lugares (para que la ruta se vea curva como en la realidad). */
    private fun arco(lat1: Double, lon1: Double, lat2: Double, lon2: Double, n: Int = 64): List<Point> {
        val f1 = Math.toRadians(lat1); val l1 = Math.toRadians(lon1)
        val f2 = Math.toRadians(lat2); val l2 = Math.toRadians(lon2)
        val d = 2 * asin(sqrt(
            sin((f2 - f1) / 2).let { it * it } + cos(f1) * cos(f2) * sin((l2 - l1) / 2).let { it * it }
        ))
        if (d < 1e-9) return listOf(Point.fromLngLat(lon1, lat1), Point.fromLngLat(lon2, lat2))
        return (0..n).map { i ->
            val t = i.toDouble() / n
            val a = sin((1 - t) * d) / sin(d)
            val b = sin(t * d) / sin(d)
            val x = a * cos(f1) * cos(l1) + b * cos(f2) * cos(l2)
            val y = a * cos(f1) * sin(l1) + b * cos(f2) * sin(l2)
            val z = a * sin(f1) + b * sin(f2)
            Point.fromLngLat(Math.toDegrees(atan2(y, x)), Math.toDegrees(atan2(z, sqrt(x * x + y * y))))
        }
    }
}
