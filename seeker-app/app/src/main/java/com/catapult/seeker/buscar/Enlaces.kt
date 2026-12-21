package com.catapult.seeker.buscar

import com.catapult.seeker.datos.Alojamiento
import java.net.URLEncoder

/** Búsquedas para abrir en el navegador desde la ficha (alojamientos y entradas). */
object Enlaces {
    private fun cod(s: String) = URLEncoder.encode(s, "UTF-8")

    fun booking(h: Alojamiento) = "https://www.booking.com/searchresults.es.html?ss=${cod(h.destino)}" +
        "&checkin=${h.entrada}&checkout=${h.salida}&group_adults=${h.adultos}&no_rooms=${h.habitaciones}&group_children=0" +
        (if (h.estrellasMin > 0) "&nflt=" + cod((h.estrellasMin..5).joinToString(";") { "class=$it" }) else "")

    fun googleHoteles(h: Alojamiento) = "https://www.google.com/travel/search?q=" +
        cod("${h.destino} ${h.clase.nombre.lowercase()} ${h.entrada} a ${h.salida} ${h.adultos} adultos")

    fun google(q: String) = "https://www.google.com/search?q=" + cod(q)
}
