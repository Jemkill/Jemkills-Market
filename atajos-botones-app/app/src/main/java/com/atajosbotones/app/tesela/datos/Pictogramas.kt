package com.atajosbotones.app.tesela.datos

import com.atajosbotones.app.R
import java.text.Normalizer

/**
 * El pictograma de un evento según de qué va, por palabras de su título: una tarta para los cumpleaños, un maletín
 * para el trabajo, un balón para el deporte… Lo que no encaja en nada lleva un calendario.
 */
object Pictogramas {
    private val reglas: List<Pair<Int, List<String>>> = listOf(
        R.drawable.tesela_ev_tarta to listOf("cumple", "birthday", "aniversario", "santo de"),
        R.drawable.tesela_ev_medico to listOf(
            "medico", "dentista", "doctor", "hospital", "analisis", "vacuna", "farmacia", "fisio", "centro de salud",
            "consulta", "oculista", "ginecolog", "pediatra", "urgencias", "veterinari",
        ),
        R.drawable.tesela_ev_avion to listOf(
            "vuelo", "viaje", "avion", "aeropuerto", "hotel", "vacaciones", "flight", "ryanair", "vueling", "iberia",
            "tren", "renfe", "ave ", "autobus", "alsa", "escapada",
        ),
        R.drawable.tesela_ev_pesa to listOf("gym", "gimnasio", "crossfit", "pesas", "yoga", "pilates", "spinning"),
        R.drawable.tesela_ev_balon to listOf(
            "futbol", "partido", "liga", "gol ", "racing", "real madrid", "barca", "atletico", "padel", "tenis",
            "baloncesto", "basket", "carrera", "maraton", "entreno", "entrenamiento", "correr", "running", "bici",
            "ciclismo", "natacion", "piscina", "deporte", "surf", "formula 1", "f1 ", "motogp", "champions league",
            "mundial", "eurocopa", "golf", "rugby", "balonmano", "voley",
        ),
        R.drawable.tesela_ev_llamada to listOf("llamada", "llamar", "videollamada", "zoom", "teams", "google meet", "skype"),
        R.drawable.tesela_ev_maletin to listOf(
            "reunion", "meeting", "trabajo", "oficina", "cliente", "entrega", "proyecto", "presentacion", "curro",
            "turno", "jornada", "comite", "demo", "sprint", "daily", "standup", "seguimiento", "kick", "auditoria",
            "formacion", "entrevista", "obra", "visita tecnica", "informe", "deadline", "plazo",
        ),
        R.drawable.tesela_ev_libro to listOf(
            "examen", "clase", "curso", "estudiar", "universidad", "uni ", "colegio", "instituto", "tutoria",
            "academia", "deberes", "matricula", "oposicion", "taller de",
        ),
        R.drawable.tesela_ev_comida to listOf(
            "comida", "cena", "almuerzo", "desayuno", "restaurante", "brunch", "aperitivo", "vermut", "cafe",
            "pintxo", "pincho", "tapas", "barbacoa",
        ),
        R.drawable.tesela_ev_musica to listOf("concierto", "musica", "festival", "ensayo", "dj ", "opera"),
        R.drawable.tesela_ev_cine to listOf("cine", "pelicula", "estreno", "teatro", "musical", "monologo"),
        R.drawable.tesela_ev_fiesta to listOf(
            "fiesta", "boda", "bautizo", "comunion", "quedada", "celebracion", "navidad", "nochebuena", "nochevieja",
            "fin de ano", "reyes", "san juan", "carnaval", "despedida",
        ),
        R.drawable.tesela_ev_compras to listOf("compra", "super", "mercado", "tienda", "rebajas", "black friday", "recoger", "pedido", "paquete"),
        R.drawable.tesela_ev_coche to listOf("itv", "taller", "coche", "gasolina", "neumatico", "cambio de aceite", "seguro del coche", "autoescuela"),
    )

    private fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /**
     * Cada clave tiene que empezar una palabra («tren» no salta en «entreno», «cumple» sí en «cumpleaños»); las que
     * acaban en espacio («ave », «uni ») tienen que ser la palabra entera.
     */
    private fun casa(t: String, clave: String): Boolean {
        val k = Regex.escape(clave.trim())
        return Regex(if (clave.endsWith(" ")) "\\b$k\\b" else "\\b$k").containsMatchIn(t)
    }

    fun de(titulo: String): Int {
        val t = normalizar(titulo)
        for ((icono, claves) in reglas) if (claves.any { casa(t, it) }) return icono
        return R.drawable.tesela_ev_calendario
    }
}
