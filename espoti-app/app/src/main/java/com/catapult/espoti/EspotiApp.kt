package com.catapult.espoti

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.imageLoader
import com.catapult.espoti.seguridad.RegistroErrores

class EspotiApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        // Lo primero: si algo falla, que quede escrito antes de que Android cierre la app.
        RegistroErrores.instalar(this)
    }

    /** Carátulas con la memoria acotada: un 15 % de la disponible como mucho. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.15).build() }
            .crossfade(true)
            .build()

    /** Si el sistema anda justo de memoria, soltamos las carátulas antes de que nos cierre. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) imageLoader.memoryCache?.clear()
    }
}
