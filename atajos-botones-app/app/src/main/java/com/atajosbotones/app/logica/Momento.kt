package com.atajosbotones.app.logica

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.TimePicker
import android.widget.Toast
import com.atajosbotones.app.app
import com.atajosbotones.app.shh.repo
import java.util.Calendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Cuándo toca algo: siempre, en un horario o mientras Shh está encendido (como los modos de concentración de iOS).
 * Lo usan las páginas de la pantalla de inicio y las pantallas de bloqueo. Se guarda como texto ([texto]).
 */
sealed class Momento {
    abstract val texto: String

    /** Si toca ahora mismo. */
    abstract fun activo(ahora: Calendar = Calendar.getInstance()): Boolean

    object Siempre : Momento() {
        override val texto = ""
        override fun activo(ahora: Calendar) = true
    }

    /** [dias]: bit 0 = lunes … bit 6 = domingo. Horas en minutos desde medianoche; puede pasar de medianoche. */
    class Horario(val dias: Int, val inicio: Int, val fin: Int) : Momento() {
        override val texto = "h,$dias,$inicio,$fin"

        override fun activo(ahora: Calendar): Boolean {
            val hoy = (ahora.get(Calendar.DAY_OF_WEEK) + 5) % 7 // lunes = 0
            val ayer = (hoy + 6) % 7
            val m = ahora.get(Calendar.HOUR_OF_DAY) * 60 + ahora.get(Calendar.MINUTE)
            fun vale(dia: Int) = dias and (1 shl dia) != 0
            return if (inicio < fin) vale(hoy) && m in inicio until fin
            // Pasa de medianoche (o dura el día entero): cuenta el día en que empieza.
            else (vale(hoy) && m >= inicio) || (vale(ayer) && m < fin)
        }
    }

    /** Con Shh encendido; [perfil] 0 = cualquiera. */
    class ConShh(val perfil: Long) : Momento() {
        override val texto = "s,$perfil"
        override fun activo(ahora: Calendar) = Momentos.shhActivo && (perfil == 0L || perfil == Momentos.shhPerfil)
    }

    companion object {
        fun de(s: String?): Momento {
            val p = (s ?: "").split(',')
            return when {
                p[0] == "h" && p.size == 4 -> {
                    val n = p.drop(1).mapNotNull { it.toIntOrNull() }
                    if (n.size == 3) Horario(n[0], n[1], n[2]) else Siempre
                }
                p[0] == "s" && p.size == 2 -> ConShh(p[1].toLongOrNull() ?: 0L)
                else -> Siempre
            }
        }
    }
}

/** El estado de Shh a mano (sin leer nada del disco) y el diálogo para elegir un [Momento]. */
object Momentos {
    @Volatile
    var shhActivo = false
        private set

    @Volatile
    var shhPerfil = 0L
        private set
    private var nombres: Map<Long, String> = emptyMap()

    /** Avisa (en el hilo principal) al encender, apagar o cambiar de perfil Shh. */
    val oyentes = mutableListOf<() -> Unit>()

    private val DIAS = listOf("L", "M", "X", "J", "V", "S", "D")
    private val DIAS_LARGOS = arrayOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

    /** Solo escucha: no gasta nada mientras Shh no cambia. */
    fun iniciar(c: Context) {
        val principal = Handler(Looper.getMainLooper())
        c.app.alcance.launch {
            c.repo.estado.collect { e ->
                if (e.activo == shhActivo && e.perfilId == shhPerfil) return@collect
                shhActivo = e.activo
                shhPerfil = e.perfilId
                principal.post { oyentes.toList().forEach { it() } }
            }
        }
        c.app.alcance.launch {
            c.repo.perfiles.collect { l -> nombres = l.associate { it.id to it.nombre } }
        }
    }

    private fun hora(m: Int) = "%d:%02d".format(m / 60, m % 60)

    fun describir(m: Momento, siempre: String): String = when (m) {
        is Momento.Siempre -> siempre
        is Momento.Horario -> {
            val dias = when (m.dias) {
                127 -> "Todos los días"
                31 -> "De lunes a viernes"
                96 -> "Fines de semana"
                else -> DIAS.filterIndexed { i, _ -> m.dias and (1 shl i) != 0 }.joinToString(" ")
            }
            "$dias, de ${hora(m.inicio)} a ${hora(m.fin)}"
        }
        is Momento.ConShh -> if (m.perfil == 0L) "Con Shh encendido" else "Con Shh en «${nombres[m.perfil] ?: "un perfil borrado"}»"
    }

    /** Pregunta cuándo; [siempre] es el nombre de la opción sin condiciones. */
    fun elegir(a: Activity, titulo: String, actual: Momento, siempre: String, listo: (Momento) -> Unit) {
        val opciones = arrayOf(siempre, "En un horario…", "Con Shh encendido…")
        val marcado = when (actual) {
            is Momento.Siempre -> 0
            is Momento.Horario -> 1
            is Momento.ConShh -> 2
        }
        AlertDialog.Builder(a)
            .setTitle(titulo)
            .setSingleChoiceItems(opciones, marcado) { d, i ->
                d.dismiss()
                when (i) {
                    0 -> listo(Momento.Siempre)
                    1 -> elegirDias(a, actual as? Momento.Horario ?: Momento.Horario(31, 9 * 60, 18 * 60), listo)
                    else -> elegirPerfil(a, listo)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun elegirDias(a: Activity, h: Momento.Horario, listo: (Momento) -> Unit) {
        val marcas = BooleanArray(7) { h.dias and (1 shl it) != 0 }
        AlertDialog.Builder(a)
            .setTitle("¿Qué días?")
            .setMultiChoiceItems(DIAS_LARGOS, marcas) { _, i, si -> marcas[i] = si }
            .setPositiveButton("Siguiente") { _, _ ->
                val dias = marcas.foldIndexed(0) { i, s, si -> if (si) s or (1 shl i) else s }
                if (dias == 0) {
                    Toast.makeText(a, "Elige al menos un día", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                elegirHora(a, "Desde las", h.inicio) { ini ->
                    elegirHora(a, "Hasta las", h.fin) { fin -> listo(Momento.Horario(dias, ini, fin)) }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun elegirHora(a: Activity, titulo: String, m: Int, listo: (Int) -> Unit) {
        // No con TimePickerDialog: en el tema del sistema no enseña el título y no se sabe qué hora se elige.
        val reloj = TimePicker(a).apply {
            setIs24HourView(true)
            hour = m / 60
            minute = m % 60
        }
        AlertDialog.Builder(a)
            .setTitle(titulo)
            .setView(reloj)
            .setPositiveButton("Aceptar") { _, _ -> listo(reloj.hour * 60 + reloj.minute) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun elegirPerfil(a: Activity, listo: (Momento) -> Unit) {
        val ctx: Context = a
        ctx.app.alcance.launch {
            val perfiles = ctx.repo.perfiles.first()
            if (a.isFinishing || a.isDestroyed) return@launch
            if (perfiles.size < 2) {
                listo(Momento.ConShh(0))
                return@launch
            }
            AlertDialog.Builder(a)
                .setTitle("¿Con qué perfil de Shh?")
                .setItems((listOf("Cualquiera") + perfiles.map { it.nombre }).toTypedArray()) { _, i ->
                    listo(Momento.ConShh(if (i == 0) 0L else perfiles[i - 1].id))
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }
}
