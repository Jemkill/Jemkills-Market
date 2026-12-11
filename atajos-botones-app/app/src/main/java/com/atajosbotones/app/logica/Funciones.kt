package com.atajosbotones.app.logica

import com.atajosbotones.app.BuildConfig

/**
 * Qué funciones lleva esta compilación.
 *
 * La versión «completa» (Catapult) lo lleva todo. La versión «poco» (build personalizada del POCO C95 Pro)
 * solo lleva Atajos, Rutinas, Iconos y Escudo: el resto no sale en el menú, no se inicia al arrancar y sus
 * servicios no están en el manifiesto (`src/poco/AndroidManifest.xml`).
 */
object Funciones {
    /** true en la build del POCO. */
    val soloPoco: Boolean = BuildConfig.FLAVOR == "poco"

    /** Shh, LED, Ecualizador, #ModoDiablo, Reposo y Buscador. */
    val extras: Boolean = !soloPoco

    /** Dónde se explica cómo poner Shizuku en marcha (en la build del POCO no hay sección #ModoDiablo). */
    val ayudaShizuku: String =
        if (soloPoco) "abre Shizuku e inícialo" else "mira la sección #ModoDiablo"
}
