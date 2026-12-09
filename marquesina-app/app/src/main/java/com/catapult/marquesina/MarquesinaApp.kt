package com.catapult.marquesina

import android.app.Application
import org.maplibre.android.MapLibre

class MarquesinaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Motor del mapa vectorial (OpenFreeMap no necesita clave).
        MapLibre.getInstance(this)
        Transbordo.crearCanal(this)
    }
}
