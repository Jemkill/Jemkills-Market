package com.catapult.radar.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.catapult.radar.datos.Ajustes
import com.catapult.radar.datos.Api
import com.catapult.radar.datos.Avion
import com.catapult.radar.datos.Favorito
import com.catapult.radar.datos.Foto
import com.catapult.radar.datos.InfoAeronave
import com.catapult.radar.datos.Preferencias
import com.catapult.radar.datos.Ruta
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos

/** Un punto de la estela: posición y altitud (para colorear cada tramo). */
data class PuntoEstela(val lat: Double, val lon: Double, val alt: Int?, val enTierra: Boolean)

data class Seleccion(
    val hex: String,
    val ruta: Ruta? = null,
    val info: InfoAeronave? = null,
    val foto: Foto? = null,
    val imagen: Bitmap? = null,
    val cargandoRuta: Boolean = true,
)

data class EstadoRadar(
    val aviones: List<Avion> = emptyList(),
    val recibido: Long = 0L,                 // cuándo llegaron (para predecir dónde están ahora)
    val seleccion: Seleccion? = null,
    val siguiendo: Boolean = false,
    val cargando: Boolean = true,
    val error: String? = null,
    val prefs: Preferencias = Preferencias(),
    val favoritos: List<Favorito> = emptyList(),
)

class RadarModelo(app: Application) : AndroidViewModel(app) {
    val ajustes = Ajustes(app)

    private val _estado = MutableStateFlow(
        EstadoRadar(prefs = ajustes.leer(), favoritos = ajustes.favoritos())
    )
    val estado: StateFlow<EstadoRadar> = _estado.asStateFlow()

    /** Estelas de todos los aviones vistos desde que se abrió la app. */
    private val estelas = HashMap<String, ArrayDeque<PuntoEstela>>()
    fun estela(hex: String): List<PuntoEstela> = estelas[hex]?.toList() ?: emptyList()

    // Zona visible del mapa (la pone el mapa al quedarse quieto).
    @Volatile private var centroLat = 40.2
    @Volatile private var centroLon = -3.7
    @Volatile private var radioNm = 250

    private var bucle: Job? = null
    private var despertar: Job? = null

    fun zonaVisible(lat: Double, lon: Double, radio: Int, zoom: Double) {
        val cambioGrande = kotlin.math.abs(lat - centroLat) + kotlin.math.abs(lon - centroLon) > radioNm / 120.0
        centroLat = lat; centroLon = lon; radioNm = radio.coerceIn(10, 250)
        ajustes.guardarCamara(lat, lon, zoom)
        // Si el mapa se ha movido mucho, no esperar al siguiente turno.
        if (cambioGrande && bucle?.isActive == true) actualizarYa()
    }

    fun reanudar() {
        if (bucle?.isActive == true) return
        bucle = viewModelScope.launch {
            while (isActive) {
                val espera = actualizar()
                delay(espera)
            }
        }
    }

    fun pausar() {
        bucle?.cancel(); bucle = null
    }

    private fun actualizarYa() {
        despertar?.cancel()
        despertar = viewModelScope.launch {
            delay(400) // agrupa varios movimientos seguidos
            pausar(); reanudar()
        }
    }

    /** Pide los aviones de la zona; devuelve cuánto esperar hasta la siguiente vez. */
    private suspend fun actualizar(): Long {
        val prefs = _estado.value.prefs
        return try {
            val lista = Api.cercanos(centroLat, centroLon, radioNm).toMutableList()
            // El avión elegido se sigue aunque salga de la zona.
            _estado.value.seleccion?.hex?.let { hex ->
                if (lista.none { it.hex == hex }) runCatching { Api.porHex(hex) }.getOrNull()?.let { lista += it }
            }
            val ahora = System.currentTimeMillis()
            guardarEstelas(lista)
            _estado.update { it.copy(aviones = lista, recibido = ahora, cargando = false, error = null) }
            prefs.intervalo * 1000L
        } catch (e: Api.Limite) {
            _estado.update { it.copy(cargando = false, error = "El servidor pide calma: espero 30 s") }
            30_000L
        } catch (e: Exception) {
            _estado.update { it.copy(cargando = false, error = "Sin conexión con adsb.lol") }
            10_000L
        }
    }

    private fun guardarEstelas(lista: List<Avion>) {
        val vivos = lista.mapTo(HashSet()) { it.hex }
        estelas.keys.retainAll(vivos + setOfNotNull(_estado.value.seleccion?.hex))
        for (a in lista) {
            val cola = estelas.getOrPut(a.hex) { ArrayDeque() }
            val ultimo = cola.lastOrNull()
            if (ultimo == null || ultimo.lat != a.lat || ultimo.lon != a.lon) {
                cola.addLast(PuntoEstela(a.lat, a.lon, a.altitudPies, a.enTierra))
                if (cola.size > 400) cola.removeFirst()
            }
        }
    }

    // ---------- Selección ----------

    fun seleccionar(hex: String?) {
        if (hex == null) {
            _estado.update { it.copy(seleccion = null, siguiendo = false) }
            return
        }
        if (_estado.value.seleccion?.hex == hex) return
        _estado.update { it.copy(seleccion = Seleccion(hex)) }
        val avion = _estado.value.aviones.firstOrNull { it.hex == hex }
        viewModelScope.launch {
            val ruta = avion?.vuelo?.let { runCatching { Api.ruta(it) }.getOrNull() }
            cambiarSeleccion(hex) { it.copy(ruta = ruta, cargandoRuta = false) }
        }
        viewModelScope.launch {
            val info = runCatching { Api.info(hex) }.getOrNull()
            cambiarSeleccion(hex) { it.copy(info = info) }
        }
        viewModelScope.launch {
            val foto = runCatching { Api.foto(hex) }.getOrNull() ?: return@launch
            cambiarSeleccion(hex) { it.copy(foto = foto) }
            val img = Api.imagen(foto.miniatura)
            cambiarSeleccion(hex) { it.copy(imagen = img) }
        }
    }

    /** Elegir un avión que viene de la búsqueda (quizá fuera de la zona visible). */
    fun seleccionarDeFuera(a: Avion) {
        _estado.update { e ->
            if (e.aviones.any { it.hex == a.hex }) e else e.copy(aviones = e.aviones + a)
        }
        seleccionar(a.hex)
    }

    private fun cambiarSeleccion(hex: String, f: (Seleccion) -> Seleccion) = _estado.update { e ->
        if (e.seleccion?.hex == hex) e.copy(seleccion = f(e.seleccion)) else e
    }

    fun seguir(si: Boolean) = _estado.update { it.copy(siguiendo = si) }

    // ---------- Ajustes y favoritos ----------

    fun cambiarPrefs(p: Preferencias) {
        ajustes.guardar(p)
        _estado.update { it.copy(prefs = p) }
    }

    fun esFavorito(hex: String) = _estado.value.favoritos.any { it.hex == hex }

    fun alternarFavorito(a: Avion) {
        val l = _estado.value.favoritos.toMutableList()
        if (!l.removeAll { it.hex == a.hex }) {
            l += Favorito(a.hex, listOfNotNull(a.matricula, a.tipo).joinToString(" · ").ifEmpty { a.nombre })
        }
        ajustes.guardarFavoritos(l)
        _estado.update { it.copy(favoritos = ajustes.favoritos()) }
    }

    fun quitarFavorito(hex: String) {
        ajustes.guardarFavoritos(_estado.value.favoritos.filter { it.hex != hex })
        _estado.update { it.copy(favoritos = ajustes.favoritos()) }
    }

    companion object {
        /**
         * Dónde estará ahora el avión: posición recibida más lo que ha avanzado a su velocidad y rumbo
         * (como mucho 20 s, para no inventar si deja de llegar señal).
         */
        fun predecir(a: Avion, recibido: Long, ahora: Long): Pair<Double, Double> {
            val v = a.velocidadNudos ?: return a.lat to a.lon
            val r = a.rumbo ?: return a.lat to a.lon
            if (a.enTierra && v < 3) return a.lat to a.lon
            val segundos = ((ahora - recibido) / 1000.0 + a.visto).coerceIn(0.0, 20.0)
            val nm = v * segundos / 3600.0
            val grados = nm / 60.0
            val rad = Math.toRadians(r)
            val lat = a.lat + grados * kotlin.math.cos(rad)
            val lon = a.lon + grados * kotlin.math.sin(rad) / cos(Math.toRadians(a.lat)).coerceAtLeast(0.01)
            return lat to lon
        }
    }
}
