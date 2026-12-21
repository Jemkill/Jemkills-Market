package com.catapult.radar.datos

/** Una aeronave tal como llega de adsb.lol (formato «readsb»). Las unidades son las de aviación. */
data class Avion(
    val hex: String,
    val vuelo: String?,          // indicativo, p. ej. «IBE0151»
    val matricula: String?,      // p. ej. «EC-NCX»
    val tipo: String?,           // código ICAO del modelo, p. ej. «A359»
    val descripcion: String?,    // nombre largo del modelo si la base de datos lo trae
    val operador: String?,
    val lat: Double,
    val lon: Double,
    val altitudPies: Int?,       // null si no se sabe
    val enTierra: Boolean,
    val velocidadNudos: Double?,
    val rumbo: Double?,          // grados, 0 = norte
    val verticalPiesMin: Int?,
    val squawk: String?,
    val categoria: String?,      // A1…A7, B…, C…
    val emergencia: String?,
    val visto: Double,           // segundos desde el último mensaje
) {
    /** Lo que se enseña como nombre: el vuelo, si no la matrícula, si no el código hex. */
    val nombre: String get() = vuelo ?: matricula ?: hex.uppercase()

    val esHelicoptero: Boolean get() = categoria == "A7" || tipo in HELICOPTEROS
    val esGrande: Boolean get() = categoria == "A5" || categoria == "A4"
    val esTierra: Boolean get() = categoria?.startsWith("C") == true

    val enEmergencia: Boolean
        get() = (emergencia != null && emergencia != "none") || squawk in setOf("7500", "7600", "7700")

    companion object {
        private val HELICOPTEROS = setOf(
            "EC35", "EC45", "EC30", "EC25", "EC55", "EC75", "AS50", "AS55", "AS65", "AS32", "A109", "A139",
            "A169", "A189", "B06", "B407", "B412", "B429", "H125", "H130", "H135", "H145", "H160", "H175",
            "R22", "R44", "R66", "S76", "S92", "NH90", "UH60", "BK17", "EH10", "MI8", "AW09",
        )
    }
}

data class Aeropuerto(
    val iata: String?,
    val icao: String?,
    val nombre: String,
    val ciudad: String?,
    val pais: String?,
    val lat: Double,
    val lon: Double,
) {
    val codigo: String get() = iata ?: icao ?: "—"
}

data class Ruta(
    val aerolinea: String?,
    val vueloIata: String?,
    val origen: Aeropuerto,
    val destino: Aeropuerto,
)

data class InfoAeronave(
    val modelo: String?,
    val fabricante: String?,
    val propietario: String?,
    val pais: String?,
)

data class Foto(val miniatura: String, val fotografo: String?, val enlace: String?)
