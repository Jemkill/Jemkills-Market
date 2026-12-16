package com.atajosbotones.app.tesela.datos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Ubicación aproximada con el LocationManager del sistema (sin Google Play Services).
 * Solo se usa con la app en primer plano: no hace falta el permiso «Permitir todo el tiempo».
 */
object Ubicacion {
    fun tienePermiso(contexto: Context): Boolean =
        contexto.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun obtener(contexto: Context): Location? {
        if (!tienePermiso(contexto)) return null
        val gestor = contexto.getSystemService(LocationManager::class.java) ?: return null

        val proveedores = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }.filter { runCatching { gestor.isProviderEnabled(it) }.getOrDefault(false) }

        val ultima = (proveedores + LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { gestor.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

        // Si la última conocida es reciente (menos de 15 min), basta.
        if (ultima != null && System.currentTimeMillis() - ultima.time < 15 * 60_000L) return ultima

        if (Build.VERSION.SDK_INT >= 30) {
            for (proveedor in proveedores) {
                val nueva = withTimeoutOrNull(12_000L) { pedirActual(contexto, gestor, proveedor) }
                if (nueva != null) return nueva
            }
        }
        return ultima
    }

    @SuppressLint("MissingPermission")
    private suspend fun pedirActual(contexto: Context, gestor: LocationManager, proveedor: String): Location? =
        suspendCancellableCoroutine { cont ->
            val cancelar = CancellationSignal()
            cont.invokeOnCancellation { cancelar.cancel() }
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    gestor.getCurrentLocation(proveedor, cancelar, contexto.mainExecutor) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } else {
                    cont.resume(null)
                }
            } catch (e: Exception) {
                // Proveedor no permitido con ubicación aproximada, desactivado, etc.
                if (cont.isActive) cont.resume(null)
            }
        }

    /** Nombre legible del sitio (Geocoder del sistema). Si no hay, «Mi ubicación». */
    suspend fun nombreDe(contexto: Context, latitud: Double, longitud: Double): String = withContext(Dispatchers.IO) {
        val nombre = runCatching {
            if (!Geocoder.isPresent()) return@runCatching null
            @Suppress("DEPRECATION")
            val dir = Geocoder(contexto, Locale.getDefault()).getFromLocation(latitud, longitud, 1)?.firstOrNull()
            dir?.locality ?: dir?.subAdminArea ?: dir?.adminArea
        }.getOrNull()
        nombre ?: "Mi ubicación"
    }
}
