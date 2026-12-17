package com.catapult.cucharon

import android.app.Application
import com.catapult.cucharon.datos.Ajustes
import com.catapult.cucharon.datos.Almacen
import com.catapult.cucharon.datos.Categorias
import com.catapult.cucharon.importar.IA
import com.catapult.cucharon.importar.ServicioImportacion
import com.catapult.cucharon.importar.Video

class CucharonApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Almacen.iniciar(this)
        Ajustes.iniciar(this)
        Categorias.iniciar(this)
        IA.iniciar(this)
        // yt-dlp tarda unos segundos en prepararse la primera vez: mejor empezar ya.
        Video.iniciar(this)
        ServicioImportacion.vigilar(this)
    }
}
