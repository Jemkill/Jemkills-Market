package com.atajosbotones.app.datos

/**
 * «Crear rutina contraria»: a partir de una rutina, la que deshace lo que hace (p. ej. «al conectarse al
 * wifi del trabajo → silencio» da «al desconectarse del wifi del trabajo → sonido»).
 * Los pasos se invierten en orden inverso; los que no tienen contrario claro (abrir una app, poner el
 * volumen a un valor…) se dejan fuera y se listan en [Resultado.avisos] para que el usuario los revise.
 */
object Contraria {
    data class Resultado(val rutina: Rutina, val avisos: List<String>)

    fun de(r: Rutina): Resultado {
        val avisos = mutableListOf<String>()
        val disparador = r.disparador?.let { d ->
            when (d) {
                is DisparadorRutina.Zona -> d.copy(entrar = !d.entrar)
                is DisparadorRutina.Wifi -> d.copy(conectar = !d.conectar)
                is DisparadorRutina.Bluetooth -> d.copy(conectar = !d.conectar)
                is DisparadorRutina.Cargador -> d.copy(conectar = !d.conectar)
                is DisparadorRutina.App -> d.copy(abrir = !d.abrir)
                is DisparadorRutina.Auriculares -> d.copy(conectar = !d.conectar)
                is DisparadorRutina.Notificacion -> {
                    avisos += "«Cuándo»: una notificación no tiene contraria; elige otro disparador para deshacerlo."
                    d
                }
                is DisparadorRutina.Horario -> {
                    avisos += "«Cuándo»: una hora no tiene contraria; cámbiala por la hora a la que quieras deshacerlo."
                    d
                }
                is DisparadorRutina.BateriaBaja -> {
                    avisos += "«Cuándo»: la batería baja no tiene contrario; elige otro (por ejemplo, al enchufar el cargador)."
                    d
                }
            }
        }
        val pasos = invertir(r.pasos, avisos)
        val nombre = r.nombre.ifBlank { r.disparador?.descripcion ?: "Rutina" }
        return Resultado(
            Rutina(
                nombre = "$nombre (contraria)",
                activa = r.activa,
                disparador = disparador,
                pasos = pasos,
                preguntar = r.preguntar,
                notificar = r.notificar,
            ),
            avisos,
        )
    }

    private fun Modo.contrario() = when (this) {
        Modo.ENCENDER -> Modo.APAGAR
        Modo.APAGAR -> Modo.ENCENDER
        Modo.ALTERNAR -> Modo.ALTERNAR
    }

    private fun invertir(pasos: List<Paso>, avisos: MutableList<String>): List<Paso> =
        pasos.reversed().mapNotNull { p ->
            when (p) {
                is Paso.Linterna -> p.copy(modo = p.modo.contrario())
                is Paso.NoMolestar -> p.copy(modo = p.modo.contrario())
                is Paso.Conexion -> p.copy(modo = p.modo.contrario())
                is Paso.Rotacion -> p.copy(modo = p.modo.contrario())
                is Paso.Concentracion ->
                    if (p.perfilId != 0L) p.copy(modo = p.modo.contrario())
                    else null.also { avisos += "«${p.descripcion}»: no se sabe qué modo había; añade tú el que quieras encender." }
                is Paso.Sonido -> when (p.modo) {
                    ModoSonido.SILENCIO, ModoSonido.VIBRACION -> Paso.Sonido(ModoSonido.NORMAL)
                    ModoSonido.NORMAL -> Paso.Sonido(ModoSonido.SILENCIO).also {
                        avisos += "«${p.descripcion}» se ha cambiado por silencio: si preferías vibración, cámbialo."
                    }
                    ModoSonido.CICLO -> null.also { avisos += "«${p.descripcion}» no tiene contrario." }
                }
                is Paso.ControlApp -> when (p.accion) {
                    AccionApp.CONGELAR -> p.copy(accion = AccionApp.DESCONGELAR)
                    AccionApp.DESCONGELAR -> p.copy(accion = AccionApp.CONGELAR)
                    AccionApp.ALTERNAR -> p
                    AccionApp.CERRAR -> null.also { avisos += "«${p.descripcion}» no tiene contrario." }
                }
                is Paso.Volumen, is Paso.Brillo ->
                    null.also { avisos += "«${p.descripcion}»: no se sabe qué valor había antes; añade tú el que quieras." }
                is Paso.Si -> {
                    val entonces = invertir(p.entonces, avisos)
                    val siNo = invertir(p.siNo, avisos)
                    if (entonces.isEmpty() && siNo.isEmpty()) null else p.copy(entonces = entonces, siNo = siNo)
                }
                // Abrir apps o enlaces, avisos, preguntas, esperas, multimedia…: no se deshacen.
                is Paso.Esperar, is Paso.Detener -> null
                else -> null.also { avisos += "«${p.descripcion}» no tiene contrario." }
            }
        }
}
