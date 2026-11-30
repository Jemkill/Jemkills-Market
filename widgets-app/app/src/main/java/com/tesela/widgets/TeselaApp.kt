package com.tesela.widgets

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class TeselaApp : Application() {
    /** Ámbito que sobrevive a pantallas y receptores (actualizar widgets tras cerrar una actividad, etc.). */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

val Context.app: TeselaApp get() = applicationContext as TeselaApp
