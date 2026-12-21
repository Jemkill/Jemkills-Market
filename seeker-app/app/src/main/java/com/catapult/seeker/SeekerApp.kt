package com.catapult.seeker

import android.app.Application
import com.catapult.seeker.datos.Ajustes
import com.catapult.seeker.datos.Almacen
import com.catapult.seeker.trabajo.Avisos
import com.catapult.seeker.trabajo.Programador

class SeekerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Ajustes.iniciar(this)
        com.catapult.seeker.buscar.Cupo.iniciar(this)
        Almacen.iniciar(this)
        Avisos.crearCanal(this)
        Programador.programar(this)
    }
}
