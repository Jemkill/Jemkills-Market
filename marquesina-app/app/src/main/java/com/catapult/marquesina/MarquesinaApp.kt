package com.catapult.marquesina

import android.app.Application
import org.osmdroid.config.Configuration

class MarquesinaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // OpenStreetMap pide que cada app se identifique; la caché de mosaicos va a la carpeta privada de la app.
        Configuration.getInstance().apply {
            load(this@MarquesinaApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            userAgentValue = BuildConfig.APPLICATION_ID
            osmdroidBasePath = cacheDir.resolve("osmdroid")
            osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
        }
        Transbordo.crearCanal(this)
    }
}
