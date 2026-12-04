package com.catapult.marquesina.datos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Posición del móvil con el LocationManager de Android (sin Google Play Services). */
object Ubicacion {

    fun tienePermiso(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun ultimaConocida(context: Context): Location? {
        if (!tienePermiso(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return lm.getProviders(true)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    /** Pide una posición nueva; si en [esperaMs] no llega, devuelve la última conocida. */
    @SuppressLint("MissingPermission")
    suspend fun actual(context: Context, esperaMs: Long = 8_000): Location? {
        if (!tienePermiso(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val reciente = ultimaConocida(context)
        if (reciente != null && System.currentTimeMillis() - reciente.time < 60_000) return reciente
        val proveedores = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        if (proveedores.isEmpty()) return reciente
        val nueva = withTimeoutOrNull(esperaMs) {
            suspendCancellableCoroutine { cont ->
                // Se implementan todos los métodos: en Android 10 aún no tenían cuerpo por defecto.
                val oyente = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        lm.removeUpdates(this)
                        if (cont.isActive) cont.resume(location)
                    }
                    @Deprecated("Obsoleto en Android")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                proveedores.forEach { p ->
                    runCatching { lm.requestLocationUpdates(p, 0L, 0f, oyente, Looper.getMainLooper()) }
                }
                cont.invokeOnCancellation { lm.removeUpdates(oyente) }
            }
        }
        return nueva ?: reciente
    }
}
