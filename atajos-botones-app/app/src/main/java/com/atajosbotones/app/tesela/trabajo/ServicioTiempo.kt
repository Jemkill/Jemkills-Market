package com.atajosbotones.app.tesela.trabajo

import android.content.Context
import com.atajosbotones.app.tesela.datos.AlmacenTiempo
import com.atajosbotones.app.tesela.datos.Lugar
import com.atajosbotones.app.tesela.datos.ModoUbicacion
import com.atajosbotones.app.tesela.datos.OpenMeteo
import com.atajosbotones.app.tesela.datos.Ubicacion
import com.atajosbotones.app.tesela.widgets.Actualizador
import java.io.IOException

sealed class ResultadoTiempo(val mensaje: String) {
    data object Correcto : ResultadoTiempo("Tiempo actualizado")
    data object SinUbicacion : ResultadoTiempo("Aún no hay ubicación: usa tu ubicación o busca una ciudad")
    data object SinRed : ResultadoTiempo("No se pudo conectar con Open-Meteo. Se reintentará más tarde")
    class Error(detalle: String) : ResultadoTiempo("Error al leer el tiempo: $detalle")
}

object ServicioTiempo {

    /**
     * Refresca el tiempo y redibuja los widgets que lo muestran.
     * [buscarUbicacion] solo debe ser true con la app en primer plano (no hay permiso en segundo plano).
     */
    suspend fun actualizar(contexto: Context, buscarUbicacion: Boolean): ResultadoTiempo {
        if (buscarUbicacion) actualizarUbicacion(contexto)
        val lugar = AlmacenTiempo.lugar(contexto) ?: return ResultadoTiempo.SinUbicacion
        return try {
            val lectura = OpenMeteo.tiempoActual(lugar.latitud, lugar.longitud)
            AlmacenTiempo.guardarLectura(contexto, lectura)
            ResultadoTiempo.Correcto
        } catch (e: IOException) {
            ResultadoTiempo.SinRed
        } catch (e: Exception) {
            ResultadoTiempo.Error(e.message ?: e.javaClass.simpleName)
        } finally {
            Actualizador.actualizarTodos(contexto) { it.usaTiempo }
        }
    }

    /** En modo automático, toma la ubicación actual. Devuelve false si no se pudo. */
    suspend fun actualizarUbicacion(contexto: Context): Boolean {
        if (AlmacenTiempo.modo(contexto) != ModoUbicacion.AUTOMATICA) return true
        val loc = Ubicacion.obtener(contexto) ?: return false
        val nombre = Ubicacion.nombreDe(contexto, loc.latitude, loc.longitude)
        AlmacenTiempo.guardarLugar(contexto, Lugar(nombre, loc.latitude, loc.longitude))
        return true
    }

    /** Ciudad elegida a mano: pasa a modo manual y consulta ya. */
    suspend fun fijarLugar(contexto: Context, lugar: Lugar): ResultadoTiempo {
        AlmacenTiempo.guardarModo(contexto, ModoUbicacion.MANUAL)
        AlmacenTiempo.guardarLugar(contexto, lugar)
        return actualizar(contexto, buscarUbicacion = false)
    }
}
